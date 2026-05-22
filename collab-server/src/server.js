require('dotenv').config();

const http = require('http');
const express = require('express');
const cors = require('cors');
const axios = require('axios');
const ShareDB = require('sharedb');
const richText = require('rich-text');
const sharedbMongo = require('sharedb-mongo');
const WebSocket = require('ws');
const WebSocketJSONStream = require('websocket-json-stream');

ShareDB.types.register(richText.type);

const PORT = Number(process.env.PORT || 3001);
const MONGO_URL = process.env.MONGO_URL || 'mongodb://127.0.0.1:27017/collab_doc_sharedb';
const BACKEND_URL = process.env.BACKEND_URL || 'http://127.0.0.1:8080';

const backend = new ShareDB({ db: sharedbMongo(MONGO_URL) });
const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

backend.use('connect', (request, next) => {
  request.agent.custom = request.stream.user || {};
  next();
});

backend.use('submit', (request, next) => {
  if (request.collection === 'documents' && request.agent.custom.userId && !request.agent.custom.canWrite) {
    return next(new Error('当前角色不可编辑'));
  }
  next();
});

function connection() {
  return backend.connect();
}

function defaultDelta() {
  return { ops: [{ insert: '\n' }] };
}

function getDoc(collabDocId) {
  return connection().get('documents', collabDocId);
}

function fetchDoc(doc) {
  return new Promise((resolve, reject) => {
    doc.fetch((err) => (err ? reject(err) : resolve(doc)));
  });
}

function createDoc(doc, content) {
  return new Promise((resolve, reject) => {
    doc.create(content || defaultDelta(), 'rich-text', (err) => (err ? reject(err) : resolve(doc)));
  });
}

function submitReplace(doc, content) {
  return new Promise((resolve, reject) => {
    const oldLength = deltaLength(doc.data);
    const text = typeof content === 'string' ? { ops: [{ insert: content.endsWith('\n') ? content : `${content}\n` }] } : content;
    const op = [];
    if (oldLength > 0) op.push({ delete: oldLength });
    for (const item of text.ops || []) op.push(item);
    doc.submitOp(op, { source: 'rollback' }, (err) => (err ? reject(err) : resolve(doc)));
  });
}

function deltaLength(delta) {
  return (delta.ops || []).reduce((sum, item) => {
    if (typeof item.insert === 'string') return sum + item.insert.length;
    if (item.insert) return sum + 1;
    if (item.retain) return sum + item.retain;
    return sum;
  }, 0);
}

async function ensureDoc(collabDocId, content) {
  const doc = getDoc(collabDocId);
  await fetchDoc(doc);
  if (!doc.type) {
    await createDoc(doc, content);
  }
  return doc;
}

async function authorize(token, collabDocId) {
  if (!token || !collabDocId) throw new Error('缺少 token 或文档 ID');
  const { data } = await axios.post(`${BACKEND_URL}/api/collab/authorize`, { token, collabDocId });
  if (data.code !== 0 || !data.data.canRead) throw new Error(data.message || '无权限访问文档');
  return data.data;
}

app.get('/api/health', (req, res) => {
  res.json({ status: 'UP', mongodb: MONGO_URL, backend: BACKEND_URL });
});

app.post('/api/docs/:id/init', async (req, res) => {
  try {
    const doc = await ensureDoc(req.params.id, req.body.content || defaultDelta());
    res.json({ code: 0, data: { id: req.params.id, data: doc.data } });
  } catch (err) {
    res.status(500).json({ code: 1, message: err.message });
  }
});

app.get('/api/docs/:id/snapshot', async (req, res) => {
  try {
    const doc = await ensureDoc(req.params.id, defaultDelta());
    res.json({ code: 0, data: doc.data, type: doc.type && doc.type.name });
  } catch (err) {
    res.status(500).json({ code: 1, message: err.message });
  }
});

app.post('/api/docs/:id/replace', async (req, res) => {
  try {
    const doc = await ensureDoc(req.params.id, defaultDelta());
    await submitReplace(doc, req.body.content || defaultDelta());
    res.json({ code: 0, data: doc.data });
  } catch (err) {
    res.status(500).json({ code: 1, message: err.message });
  }
});

const server = http.createServer(app);
const sharedbWss = new WebSocket.Server({ noServer: true });
const presenceWss = new WebSocket.Server({ noServer: true });
const rooms = new Map();

server.on('upgrade', async (req, socket, head) => {
  const url = new URL(req.url, `http://${req.headers.host}`);
  if (url.pathname === '/sharedb') {
    sharedbWss.handleUpgrade(req, socket, head, async (ws) => {
      try {
        const auth = await authorize(url.searchParams.get('token'), url.searchParams.get('doc'));
        auth.collabDocId = url.searchParams.get('doc');
        ws.user = auth;
        sharedbWss.emit('connection', ws, req);
      } catch (err) {
        console.error('ShareDB websocket auth failed', err.message);
        ws.close(1008, err.message);
      }
    });
    return;
  }
  if (url.pathname === '/presence') {
    presenceWss.handleUpgrade(req, socket, head, async (ws) => {
      try {
        ws.docId = url.searchParams.get('doc');
        ws.user = await authorize(url.searchParams.get('token'), ws.docId);
        ws.user.collabDocId = ws.docId;
        presenceWss.emit('connection', ws, req);
      } catch (err) {
        console.error('Presence websocket auth failed', err.message);
        ws.close(1008, err.message);
      }
    });
    return;
  }
  socket.destroy();
});

sharedbWss.on('connection', async (ws) => {
  await ensureDoc(ws.user.collabDocId, defaultDelta()).catch((err) => console.error('ensureDoc failed', ws.user.collabDocId, err.message));
  console.log('ShareDB websocket connected', ws.user.username, ws.user.collabDocId, ws.user.role);
  const stream = new WebSocketJSONStream(ws);
  stream.user = ws.user;
  backend.listen(stream);
});

presenceWss.on('connection', (ws) => {
  const roomId = ws.docId;
  if (!rooms.has(roomId)) rooms.set(roomId, new Set());
  const room = rooms.get(roomId);
  room.add(ws);
  broadcastPresence(roomId);

  ws.on('message', (raw) => {
    try {
      const message = JSON.parse(raw.toString());
      if (message.type === 'cursor') {
        broadcast(roomId, {
          type: 'cursor',
          user: publicUser(ws.user),
          range: message.range,
          color: message.color,
          version: message.version
        }, ws);
      }
    } catch (err) {
      // Ignore malformed presence messages.
    }
  });

  ws.on('close', () => {
    room.delete(ws);
    if (room.size === 0) rooms.delete(roomId);
    broadcastPresence(roomId);
  });
});

function publicUser(user) {
  return {
    id: user.userId,
    username: user.username,
    nickname: user.nickname,
    role: user.role,
    canWrite: user.canWrite
  };
}

function broadcastPresence(roomId) {
  const room = rooms.get(roomId);
  if (!room) return;
  broadcast(roomId, {
    type: 'presence',
    users: Array.from(room).map((client) => publicUser(client.user))
  });
}

function broadcast(roomId, payload, except) {
  const room = rooms.get(roomId);
  if (!room) return;
  const data = JSON.stringify(payload);
  for (const client of room) {
    if (client !== except && client.readyState === WebSocket.OPEN) {
      client.send(data);
    }
  }
}

server.listen(PORT, () => {
  console.log(`ShareDB collab server listening on http://127.0.0.1:${PORT}`);
});
