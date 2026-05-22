import axios from 'axios'
import { auth } from '../stores/auth'

export const API_BASE = 'http://127.0.0.1:8080'
export const COLLAB_BASE = 'http://127.0.0.1:3001'
export const COLLAB_WS = 'ws://127.0.0.1:3001'

export const http = axios.create({ baseURL: `${API_BASE}/api` })

http.interceptors.request.use((config) => {
  const token = auth.currentToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => response.data,
  (error) => {
    const message = error.response?.data?.message || error.message
    return Promise.reject(new Error(message))
  }
)
