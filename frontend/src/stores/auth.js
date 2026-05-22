function createSessionId() {
  return `sid-${crypto.randomUUID()}`
}

function url() {
  return new URL(window.location.href)
}

function params() {
  return url().searchParams
}

function writeQuery(values) {
  const next = url()
  Object.entries(values).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') next.searchParams.delete(key)
    else next.searchParams.set(key, String(value))
  })
  window.history.replaceState({}, '', next)
}

function createUrlUser() {
  const q = params()
  if (!q.get('uid')) return null
  return {
    id: Number(q.get('uid')),
    username: q.get('username') || '',
    nickname: q.get('nickname') || q.get('username') || '',
    role: q.get('role') || 'USER'
  }
}

let sessionId = params().get('sid')
if (!sessionId || window.location.pathname === '/login') {
  sessionId = createSessionId()
  writeQuery({ sid: sessionId, access: null, uid: null, username: null, nickname: null, role: null })
}

let tokenKey = `token:${sessionId}`
let userKey = `user:${sessionId}`

const readUser = () => {
  const fromUrl = createUrlUser()
  if (fromUrl) return fromUrl
  try {
    return JSON.parse(sessionStorage.getItem(userKey) || 'null')
  } catch {
    return null
  }
}

export const auth = {
  sessionId,
  token: params().get('access') || sessionStorage.getItem(tokenKey) || '',
  user: readUser(),
  currentToken() {
    return params().get('access') || this.token || sessionStorage.getItem(tokenKey) || ''
  },
  routeQuery() {
    return {
      sid: this.sessionId,
      access: this.currentToken(),
      uid: this.user?.id,
      username: this.user?.username,
      nickname: this.user?.nickname,
      role: this.user?.role
    }
  },
  scopedLocation(path) {
    const next = new URL(path, window.location.origin)
    Object.entries(this.routeQuery()).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') next.searchParams.set(key, String(value))
    })
    return next.pathname + next.search
  },
  set(session) {
    this.token = session.token
    this.user = session.user
    sessionStorage.setItem(tokenKey, session.token)
    sessionStorage.setItem(userKey, JSON.stringify(session.user))
    writeQuery({
      sid: this.sessionId,
      access: session.token,
      uid: session.user.id,
      username: session.user.username,
      nickname: session.user.nickname,
      role: session.user.role
    })
    sessionStorage.removeItem('token')
    sessionStorage.removeItem('user')
  },
  clear() {
    this.token = ''
    this.user = null
    sessionStorage.removeItem(tokenKey)
    sessionStorage.removeItem(userKey)
    sessionStorage.removeItem('token')
    sessionStorage.removeItem('user')
    writeQuery({ access: null, uid: null, username: null, nickname: null, role: null })
  }
}
