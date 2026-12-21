/**
 * Auth API base URL resolver.
 *
 * When running via Vite dev server, the proxy handles
 * /api/local-auth → localhost:3001 automatically.
 * When served from the Java backend (port 8080) or production,
 * we call the Node.js auth server directly.
 */
import axios from 'axios'
import { showAlert } from './useDialog.js'

function getAuthBaseUrl () {
  const port = window.location.port

  // Vite dev server uses ports in the 5170+ range — proxy is active
  // Java backend uses 8080 — no proxy, call Node.js directly
  // Production with no port — call Node.js directly
  const isViteDev = port && parseInt(port) >= 5170 && parseInt(port) <= 5200

  if (isViteDev) {
    return '/api/local-auth'
  }

  // Direct call to the backend. Use the page's own scheme so an https page never calls http
  // (browsers block that as mixed content).
  return `${window.location.protocol}//${window.location.hostname}:3001/api/local-auth`
}

const AUTH_BASE = getAuthBaseUrl()

const authApi = axios.create({
  baseURL: AUTH_BASE,
  headers: { 'Content-Type': 'application/json' }
})

// Automatically attach JWT token and PLM server header to every request
authApi.interceptors.request.use(config => {
  const token = localStorage.getItem('authToken')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  // Program (workspace) selected at login — all DDP/SDDP data is scoped to it
  const programId = localStorage.getItem('programId')
  if (programId) {
    config.headers['X-Program-Id'] = programId
  }
  return config
})

// Global 401 handler — show session expired dialog and force logout
let sessionExpiredShown = false

authApi.interceptors.response.use(
  response => response,
  error => {
    if (error.response?.status === 401 && !sessionExpiredShown) {
      const msg = error.response?.data?.message || ''
      // Only trigger for session/auth errors, not login failures
      const isLoginEndpoint = error.config?.url?.includes('/login')
      if (!isLoginEndpoint) {
        sessionExpiredShown = true
        // Also logout 3DX session if active
        const sid = localStorage.getItem('sessionId')
        if (sid) {
          try { axios.post('/api/auth/logout-3dx', { sessionId: sid }).catch(() => {}) } catch {}
        }
        // Show the session-expired card, then redirect to login
        setTimeout(async () => {
          await showAlert('Your session has expired or is no longer valid. Please log in again.', { title: 'Session Expired', type: 'warning', okText: 'Log in' })
          localStorage.removeItem('authToken')
          localStorage.removeItem('refreshToken')
          localStorage.removeItem('sessionId')
          localStorage.removeItem('username')
          localStorage.removeItem('email')
          localStorage.removeItem('userRole')
          localStorage.removeItem('userFullName')
          sessionExpiredShown = false
          window.location.href = '/login'
        }, 100)
      }
    }
    return Promise.reject(error)
  }
)

export { authApi, AUTH_BASE }
