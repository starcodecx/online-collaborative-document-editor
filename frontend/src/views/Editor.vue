<template>
  <AppShell>
    <div class="editor-layout">
      <section class="editor-panel">
        <div class="editor-header">
          <div>
            <div class="editor-title">{{ document?.title || '文档编辑' }}</div>
            <p class="meta">我的角色：{{ roleLabel(role) }} · 在线：{{ onlineUsers.map(u => u.nickname || u.username).join('、') || '仅自己' }}</p>
          </div>
          <div class="actions">
            <button class="ghost" @click="$router.push('/documents')">返回</button>
            <button class="secondary" @click="saveVersion">保存版本</button>
            <button @click="exportDoc('txt')">导出 TXT</button>
            <button @click="exportDoc('docx')">导出 DOCX</button>
          </div>
        </div>
        <div class="quill-wrap">
          <div v-if="document" ref="editorContainer"></div>
        </div>
      </section>

      <aside class="panel">
        <div class="side-tabs">
          <button :class="{ active: tab === 'comments' }" @click="tab = 'comments'">评论</button>
          <button :class="{ active: tab === 'versions' }" @click="tab = 'versions'">版本</button>
          <button :class="{ active: tab === 'permissions' }" @click="tab = 'permissions'">权限</button>
          <button :class="{ active: tab === 'share' }" @click="openShareTab">分享</button>
        </div>

        <section v-if="tab === 'comments'" class="grid comments-grid">
          <p class="meta">先在正文中选中任意文字，系统会固定该选区并允许添加评论。</p>
          <div v-if="selectedText" class="selection-box">
            <strong>当前批注选区</strong>
            <div class="selection-preview">{{ selectedText }}</div>
          </div>
          <div v-else class="selection-box selection-empty">尚未选择正文内容。</div>
          <textarea class="comment-input" v-model="commentText" rows="3" placeholder="输入评论内容，支持 @用户名"></textarea>
          <button :disabled="!selectedRange || !commentText.trim()" @click="addComment">添加评论</button>

          <div v-for="c in comments" :key="c.id" class="comment" :class="{ resolved: isResolved(c) }">
            <strong>{{ c.nickname || c.username }}</strong>
            <div v-if="c.selectedText" class="comment-anchor">
              <span>批注原文：</span>
              <mark>{{ c.selectedText }}</mark>
            </div>
            <div class="comment-content">{{ c.content }}</div>
            <p class="meta">{{ isResolved(c) ? '已解决' : '未解决' }} · {{ c.createdAt || c.created_at }}</p>
            <div class="comment-actions">
              <button v-if="c.anchorLength > 0" class="ghost" @click="locateComment(c)">定位原文</button>
              <button v-if="canWrite" class="ghost" @click="toggleComment(c)">{{ isResolved(c) ? '重新打开' : '解决' }}</button>
            </div>
            <div class="reply-list">
              <p v-for="reply in c.replies || []" :key="reply.id" class="reply">
                <strong>{{ reply.nickname || reply.username }}：</strong>{{ reply.content }}
              </p>
              <div class="actions reply-actions">
                <input v-model="replyDrafts[c.id]" placeholder="回复评论，支持 @用户名" />
                <button class="ghost" @click="replyComment(c)">回复</button>
              </div>
            </div>
          </div>
        </section>

        <section v-if="tab === 'versions'" class="grid">
          <div v-for="v in versions" :key="v.id" class="comment">
            <strong>版本 {{ v.versionNo }}</strong>
            <p class="meta">{{ v.createdAt }}</p>
            <button class="ghost" @click="previewVersion(v)">预览</button>
            <button v-if="canWrite" @click="rollback(v)">回滚</button>
          </div>
        </section>

        <section v-if="tab === 'permissions'" class="grid">
          <label>公开性
            <select v-model="visibility" :disabled="role !== 'OWNER'" @change="updateVisibility">
              <option value="PRIVATE">私有</option>
              <option value="PUBLIC">公开</option>
              <option value="ASSIGNED">指定人员访问</option>
            </select>
          </label>
          <template v-if="role === 'OWNER'">
            <label>用户名 / 邮箱 / 用户ID
              <input v-model="grantTarget" placeholder="例如 alice、bob 或 bob@example.com" />
            </label>
            <label>角色
              <select v-model="grantRole">
                <option value="EDITOR">编辑者</option>
                <option value="VIEWER">查看者</option>
              </select>
            </label>
            <button @click="grant">授权</button>
          </template>
          <div class="permission-card">
            <strong>已授权成员</strong>
            <p v-if="role !== 'OWNER'" class="meta">只有文档所有者可以查看和修改授权列表。</p>
            <p v-else-if="permissions.length === 0" class="meta">暂无额外授权成员。</p>
            <div v-for="p in permissions" :key="p.id" class="permission-row">
              <div>
                <strong>{{ p.nickname || p.username }}</strong>
                <p class="meta">{{ p.username }}{{ p.email ? ` · ${p.email}` : '' }} · {{ roleLabel(p.role) }}</p>
              </div>
              <button v-if="role === 'OWNER'" class="danger" @click="revoke(p)">移除</button>
            </div>
          </div>
        </section>

        <section v-if="tab === 'share'" class="grid share-grid share-panel">
          <template v-if="role === 'OWNER'">
            <div class="share-intro">
              <strong>文档分享</strong>
              <p>
                生成分享链接后，拥有链接的用户可以打开只读分享页；
                如果启用访问密码，访问时必须先输入密码。
                分享链接不会授予编辑权限。
              </p>
            </div>

            <div class="share-section-card">
              <div class="share-section-title">分享设置</div>

              <label class="share-password-toggle">
                <input type="checkbox" v-model="shareUsePassword" />
                <span>
                  <strong>启用访问密码</strong>
                  <small>开启后，访问分享链接时需要输入密码。</small>
                </span>
              </label>

              <input
                v-if="shareUsePassword"
                v-model="sharePassword"
                class="share-password-input"
                type="password"
                placeholder="请输入访问密码"
                maxlength="32"
              />

              <button class="share-primary-btn" @click="saveShareLink">
                {{ shareInfo ? '更新分享设置' : '生成分享链接' }}
              </button>
            </div>

            <div class="share-section-card">
              <div class="share-section-title">当前分享链接</div>

              <template v-if="shareInfo">
                <div class="share-status-row">
                  <span class="share-status enabled">已启用</span>
                  <span class="share-status-text">
                    {{ shareInfo.hasPassword ? '已设置访问密码' : '未设置访问密码' }}
                  </span>
                </div>

                <label class="share-label">链接地址</label>
                <div class="share-link-row">
                  <input class="share-url-input" :value="shareUrl" readonly />
                  <button class="ghost" @click="copyShareLink">复制</button>
                </div>

                <div class="share-actions-row">
                  <button class="ghost" @click="openSharePreview">打开预览</button>
                  <button class="danger" @click="disableShareLink">关闭分享</button>
                </div>
              </template>

              <div v-else class="share-empty-card">
                当前尚未生成分享链接。
              </div>
            </div>
          </template>

          <div v-else class="share-intro">
            <strong>无分享管理权限</strong>
            <p>只有文档所有者可以创建、复制或关闭分享链接。</p>
          </div>
        </section>
      </aside>
    </div>
  </AppShell>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import axios from 'axios'
import { saveAs } from 'file-saver'
import Quill from 'quill'
import QuillCursors from 'quill-cursors'
import 'quill-cursors/css'
import AppShell from '../components/AppShell.vue'
import { auth } from '../stores/auth'
import { COLLAB_BASE, COLLAB_WS, http } from '../api/http'
import CollaborativeEditor from '../collab/CollaborativeEditor'
import EditorEvents from '../collab/EditorEvents'

Quill.register('modules/cursors', QuillCursors)
const Delta = Quill.import('delta')

const route = useRoute()
const document = ref(null)
const role = ref('VIEWER')
const visibility = ref('PRIVATE')
const editorContainer = ref(null)
const quill = ref(null)
const sharedbDoc = ref(null)
const socket = ref(null)
const presence = ref(null)
const comments = ref([])
const versions = ref([])
const permissions = ref([])
const onlineUsers = ref([])
const tab = ref('comments')
const commentText = ref('')
const replyDrafts = ref({})
const selectedRange = ref(null)
const selectedText = ref('')
const grantTarget = ref('')
const grantRole = ref('EDITOR')
const shareInfo = ref(null)
const sharePassword = ref('')
const shareUsePassword = ref(false)

const toolbar = [
  [{ header: [1, 2, 3, false] }],
  ['bold', 'italic', 'underline'],
  [{ list: 'ordered' }, { list: 'bullet' }],
  ['blockquote', 'code-block'],
  ['clean']
]
const canWrite = computed(() => ['OWNER', 'EDITOR'].includes(role.value))
const shareUrl = computed(() => shareInfo.value?.token ? `${window.location.origin}/share/${shareInfo.value.token}` : '')

let collabReady = false
let queuedLocalCursor = null
let collabEditor = null
const pendingRemoteCursors = new Map()

async function loadMeta() {
  const res = await http.get(`/documents/${route.params.id}`)
  document.value = res.data.document
  role.value = res.data.role
  visibility.value = document.value.visibility
}

async function loadSideData() {
  comments.value = (await http.get(`/documents/${route.params.id}/comments`)).data
  versions.value = (await http.get(`/documents/${route.params.id}/versions`)).data
  if (role.value === 'OWNER') {
    permissions.value = (await http.get(`/documents/${route.params.id}/permissions`)).data
  } else {
    permissions.value = []
  }
}

async function initEditorIfReady() {
  await nextTick()
  if (!editorContainer.value || quill.value) return

  // 正文协同核心使用 GitHub 项目的 Composition/Synchronizer 架构；
  // 远程绿色光标仍保留当前项目的 quill-cursors + presence 实现。
  collabEditor = new CollaborativeEditor(editorContainer.value, {
    theme: 'snow',
    // ShareDB 快照加载前不允许输入，避免新文档第一笔输入发生在 doc.type 就绪前。
    readOnly: true,
    modules: {
      toolbar,
      cursors: {
        // 远程光标只负责显示，不参与正文 OT 合并，避免干扰中文输入法组合态。
        transformOnTextChange: false,
        hideDelayMs: 24 * 60 * 60 * 1000,
        hideSpeedMs: 0
      }
    }
  })

  quill.value = collabEditor.quill
  connectCollab()
  connectPresence()
}

function connectCollab() {
  const endpoint = `${COLLAB_WS}/sharedb?doc=${document.value.collabDocId}&token=${auth.currentToken()}`

  collabEditor.on(EditorEvents.documentLoaded, (doc) => {
    sharedbDoc.value = doc
    collabReady = true
    quill.value.enable(canWrite.value)
    queueCursorSend()
  })

  collabEditor.on(EditorEvents.userTextChanged, () => {
    queueCursorSend()
  })

  collabEditor.on(EditorEvents.upstreamTextChanged, () => {
    flushPendingRemoteCursors()
    refreshCursors()
  })

  collabEditor.on(EditorEvents.editorTextChanged, () => {
    flushPendingRemoteCursors()
    refreshCursors()
  })

  collabEditor.on(EditorEvents.localSubmitAck, () => {
    flushQueuedCursor()
  })

  collabEditor.on(EditorEvents.socketOpen, () => console.info('ShareDB websocket opened'))
  collabEditor.on(EditorEvents.socketClose, (event) => console.warn('ShareDB websocket closed:', event.code, event.reason))
  collabEditor.on(EditorEvents.socketError, (event) => console.error('ShareDB websocket error:', event))

  collabEditor.on(EditorEvents.documentDeleted, () => {
    alert('协同文档已被删除，请返回文档列表')
  })

  collabEditor.on(EditorEvents.synchronizationError, (err) => {
    console.error('ShareDB synchronization error:', err)
    alert(err?.message || '协同连接异常')
  })

  const result = collabEditor.syncThroughWebsocket(endpoint, 'documents', document.value.collabDocId)
  socket.value = result.socket
  sharedbDoc.value = result.doc

  quill.value.on('selection-change', (range) => {
    rememberCommentSelection(range)
    queueCursorSend(range)
  })
  bindCommentSelectionTracking()
}

function rememberCommentSelection(range) {
  if (!quill.value || !range || range.length <= 0) return
  const index = Number(range.index || 0)
  const length = Number(range.length || 0)
  const text = quill.value.getText(index, length)
  selectedRange.value = { index, length }
  selectedText.value = text
}

function captureCommentSelection() {
  if (!quill.value) return
  window.setTimeout(() => rememberCommentSelection(quill.value.getSelection()), 0)
}

function bindCommentSelectionTracking() {
  const root = quill.value?.root
  if (!root) return
  root.addEventListener('mouseup', captureCommentSelection)
  root.addEventListener('keyup', captureCommentSelection)
}

function unbindCommentSelectionTracking() {
  const root = quill.value?.root
  if (!root) return
  root.removeEventListener('mouseup', captureCommentSelection)
  root.removeEventListener('keyup', captureCommentSelection)
}

function connectPresence() {
  presence.value = new WebSocket(`${COLLAB_WS}/presence?doc=${document.value.collabDocId}&token=${auth.currentToken()}`)
  presence.value.onmessage = (event) => {
    const message = JSON.parse(event.data)
    if (message.type === 'presence') onlineUsers.value = message.users
    if (message.type === 'cursor' && quill.value && message.user) {
      handleRemoteCursor(message)
    }
  }
}

function handleRemoteCursor(message) {
  if (!sharedbDoc.value || typeof message.version !== 'number') {
    moveRemoteCursor(message)
    return
  }
  // 正文同步和 presence 是两条 WebSocket。远端光标声明的版本比本地高时，
  // 先缓存，等对应 ShareDB op 到达后再显示，避免“光标先到、正文未到”的错位。
  if (message.version > sharedbDoc.value.version) {
    pendingRemoteCursors.set(String(message.user.id), message)
    return
  }
  window.requestAnimationFrame(() => moveRemoteCursor(message))
}

function flushPendingRemoteCursors() {
  if (!sharedbDoc.value) return
  for (const [id, message] of pendingRemoteCursors.entries()) {
    if (typeof message.version !== 'number' || message.version <= sharedbDoc.value.version) {
      pendingRemoteCursors.delete(id)
      window.requestAnimationFrame(() => moveRemoteCursor(message))
    }
  }
}

function moveRemoteCursor(message) {
  const cursors = quill.value.getModule('cursors')
  const id = String(message.user.id)
  const range = safeRange(message.range)
  if (!range) {
    cursors.removeCursor(id)
    return
  }
  try {
    cursors.createCursor(id, message.user.nickname || message.user.username, message.color || userColor(message.user.id))
    cursors.moveCursor(id, range)
    cursors.toggleFlag(id, true)
  } catch (err) {
    console.warn('Move remote cursor failed:', err, message)
    cursors.removeCursor(id)
  }
}

function refreshCursors() {
  window.requestAnimationFrame(() => {
    try {
      quill.value?.getModule('cursors')?.update()
    } catch (err) {
      console.warn('Refresh cursors failed:', err)
    }
  })
}

function queueCursorSend(range = quill.value?.getSelection()) {
  queuedLocalCursor = range
  if (!collabEditor?.synchronizer?.hasPendingSubmit()) {
    window.requestAnimationFrame(flushQueuedCursor)
  }
}

function flushQueuedCursor() {
  if (collabEditor?.synchronizer?.hasPendingSubmit()) return
  const range = queuedLocalCursor
  queuedLocalCursor = null
  sendCursor(range)
}

function safeRange(range) {
  if (!range || typeof range.index !== 'number' || !quill.value) return null
  const maxIndex = Math.max(0, quill.value.getLength() - 1)
  const index = Math.min(Math.max(0, range.index), maxIndex)
  const length = Math.min(Math.max(0, range.length || 0), Math.max(0, maxIndex - index))
  return { index, length }
}

function sendCursor(range) {
  if (!collabReady || presence.value?.readyState !== WebSocket.OPEN) return
  presence.value.send(JSON.stringify({
    type: 'cursor',
    range: safeRange(range),
    color: userColor(auth.user?.id),
    version: sharedbDoc.value?.version || 0
  }))
}

async function addComment() {
  if (!selectedRange.value || !commentText.value.trim()) {
    alert('请先在正文中选中一段文字，再添加评论。')
    return
  }
  const range = selectedRange.value
  await http.post(`/documents/${route.params.id}/comments`, {
    content: commentText.value,
    anchorIndex: range.index,
    anchorLength: range.length,
    selectedText: selectedText.value || quill.value.getText(range.index, range.length)
  })
  commentText.value = ''
  selectedRange.value = null
  selectedText.value = ''
  await loadSideData()
}

function locateComment(comment) {
  if (!quill.value) return
  quill.value.focus()
  quill.value.setSelection(Number(comment.anchorIndex || comment.anchor_index || 0), Number(comment.anchorLength || comment.anchor_length || 0), 'user')
}

async function toggleComment(comment) {
  await http.post(`/documents/${route.params.id}/comments/${comment.id}/resolve?resolved=${!isResolved(comment)}`)
  await loadSideData()
}

async function replyComment(comment) {
  const content = replyDrafts.value[comment.id]
  if (!content?.trim()) return
  await http.post(`/documents/${route.params.id}/comments/${comment.id}/replies`, { content })
  replyDrafts.value[comment.id] = ''
  await loadSideData()
}

function editorContents() {
  return collabEditor?.getEditorContents?.() || quill.value.getContents()
}

async function saveVersion() {
  await http.post(`/documents/${route.params.id}/versions`, {
    title: document.value.title,
    contentJson: JSON.stringify(editorContents())
  })
  await loadSideData()
}

function previewVersion(version) {
  const delta = JSON.parse(version.contentJson)
  const text = (delta.ops || []).map((op) => typeof op.insert === 'string' ? op.insert : '[附件]').join('')
  alert(text.slice(0, 1200))
}

function normalizeVersionDelta(contentJson) {
  let raw = contentJson
  if (typeof contentJson === 'string') {
    raw = JSON.parse(contentJson || '{"ops":[{"insert":"\n"}]}')
  }

  const delta = Array.isArray(raw?.ops) ? new Delta(raw.ops) : new Delta().insert('\n')
  return delta.length() > 0 ? delta : new Delta().insert('\n')
}

function hasDeltaChanges(delta) {
  return Boolean(delta?.ops?.some((op) => op.insert || op.delete || op.retain))
}

function waitForCollabIdle() {
  return new Promise((resolve) => {
    const doc = sharedbDoc.value
    if (!doc?.whenNothingPending) {
      resolve()
      return
    }
    doc.whenNothingPending(resolve)
  })
}

function submitShareDbOp(delta, source = 'rollback') {
  return new Promise((resolve, reject) => {
    const doc = sharedbDoc.value
    if (!doc?.type) {
      reject(new Error('协同文档尚未连接成功，请稍后再试。'))
      return
    }
    doc.submitOp(delta, { source }, (err) => {
      if (err) reject(err)
      else resolve(doc)
    })
  })
}

async function rollback(version) {
  if (!confirm(`确定回滚到版本 ${version.versionNo}？`)) return

  try {
    const targetDelta = normalizeVersionDelta(version.contentJson)

    // 先等待当前用户正在提交的协同操作完成，避免回滚和正在输入的内容交叉。
    await waitForCollabIdle()

    const currentDelta = new Delta(editorContents().ops || [])
    const rollbackDelta = currentDelta.diff(targetDelta)

    // 后端接口负责更新文档标题并记录“回滚版本”的操作日志。
    await http.post(`/documents/${route.params.id}/versions/${version.id}/rollback`)

    if (hasDeltaChanges(rollbackDelta)) {
      // 通过当前 ShareDB 连接提交 OT 操作，其他在线用户会实时收到回滚后的正文。
      await submitShareDbOp(rollbackDelta, 'rollback')
    }

    // 本客户端的 ShareDB 本地回声会被协同模块跳过，所以这里主动刷新 Quill 内容。
    collabEditor?.composition?.setEditorContent(targetDelta)
    quill.value?.setSelection(0, 0, 'silent')
    selectedRange.value = null
    selectedText.value = ''

    await loadMeta()
    await loadSideData()
    alert(`已回滚到版本 ${version.versionNo}`)
  } catch (err) {
    console.error('Rollback failed:', err)
    alert(err?.message || '回滚失败，请查看前端控制台和协同服务日志。')
  }
}

async function openShareTab() {
  tab.value = 'share'
  await loadShareLink()
}

async function loadShareLink() {
  if (role.value !== 'OWNER') {
    shareInfo.value = null
    sharePassword.value = ''
    shareUsePassword.value = false
    return
  }
  const res = await http.get(`/documents/${route.params.id}/share`)
  shareInfo.value = res.data
  sharePassword.value = ''
  shareUsePassword.value = Boolean(res.data?.hasPassword)
}

async function saveShareLink() {
  if (role.value !== 'OWNER') return
  const password = shareUsePassword.value ? sharePassword.value.trim() : ''
  const res = await http.post(`/documents/${route.params.id}/share`, { password })
  shareInfo.value = res.data
  sharePassword.value = ''
  shareUsePassword.value = Boolean(res.data?.hasPassword)
  alert('分享设置已保存')
}

async function disableShareLink() {
  if (!confirm('确定关闭当前分享链接？关闭后旧链接将无法访问。')) return
  await http.delete(`/documents/${route.params.id}/share`)
  shareInfo.value = null
  sharePassword.value = ''
  shareUsePassword.value = false
  alert('分享链接已关闭')
}

async function copyShareLink() {
  if (!shareUrl.value) return
  await navigator.clipboard.writeText(shareUrl.value)
  alert('分享链接已复制')
}

function openSharePreview() {
  if (shareUrl.value) window.open(shareUrl.value, '_blank')
}

async function updateVisibility() {
  await http.put(`/documents/${route.params.id}`, { visibility: visibility.value })
}

async function grant() {
  if (!grantTarget.value.trim()) return
  const res = await http.post(`/documents/${route.params.id}/permissions`, {
    usernameOrEmail: grantTarget.value.trim(),
    role: grantRole.value
  })
  alert(`已授予 ${res.data.username} ${roleLabel(res.data.role)}权限`)
  grantTarget.value = ''
  await loadMeta()
  await loadSideData()
}

async function revoke(permission) {
  await http.delete(`/documents/${route.params.id}/permissions/${permission.id}`)
  await loadSideData()
}

async function exportDoc(format) {
  const response = await axios.post(
    `http://127.0.0.1:8080/api/documents/${route.params.id}/export`,
    { format, text: exportPlainText() },
    { headers: { Authorization: `Bearer ${auth.currentToken()}` }, responseType: 'blob' }
  )
  saveAs(response.data, `${document.value.title}.${format}`)
}

function exportPlainText() {
  return quill.value.getText().replace(/\n$/, '')
}

function userColor(id) {
  const colors = ['#2563eb', '#16a34a', '#dc2626', '#9333ea', '#ea580c']
  return colors[Number(id || 0) % colors.length]
}

function roleLabel(value) {
  return { OWNER: '所有者', EDITOR: '编辑者', VIEWER: '查看者', NONE: '无权限' }[value] || value
}

function isResolved(comment) {
  return comment.resolved === 1 || comment.resolved === true
}

onMounted(async () => {
  await loadMeta()
  await loadSideData()
  await initEditorIfReady()
})

onBeforeUnmount(() => {
  unbindCommentSelectionTracking()
  collabEditor?.close()
  socket.value?.close()
  pendingRemoteCursors.clear()
  presence.value?.close()
})
</script>
