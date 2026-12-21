/**
 * Session guard with sliding expiry.
 *
 * - Tracks user activity (mouse, keyboard, scroll, touch)
 * - If user is active, auto-refreshes the JWT before it expires
 * - If user is idle for 30 minutes, shows session expired (via callback)
 * - Shows a warning 2 minutes before idle logout
 */
import { ref, onMounted, onUnmounted } from 'vue'
import { authApi } from './useAuthApi.js'

const IDLE_TIMEOUT_MS = 30 * 60 * 1000     // 30 minutes idle → expired
const IDLE_WARNING_MS = 28 * 60 * 1000     // warn at 28 min
const CHECK_INTERVAL_MS = 30 * 1000         // check every 30 seconds
const REFRESH_BUFFER_MS = 2 * 60 * 1000    // refresh token 2 min before expiry

export function useSessionGuard (onSessionExpired) {
  const showIdleWarning = ref(false)
  const sessionExpired = ref(false)
  let timer = null
  let lastActivity = Date.now()

  const activityEvents = ['mousedown', 'keydown', 'scroll', 'touchstart', 'mousemove', 'click']

  function onActivity () {
    // Once expired, ignore activity — user must click OK in the dialog
    if (sessionExpired.value) return
    lastActivity = Date.now()
    if (showIdleWarning.value) {
      showIdleWarning.value = false
    }
  }

  function getTokenExpiry () {
    const token = localStorage.getItem('authToken')
    if (!token) return null
    try {
      const payload = JSON.parse(atob(token.split('.')[1]))
      return payload.exp ? payload.exp * 1000 : null
    } catch {
      return null
    }
  }

  async function refreshToken () {
    const refreshTokenVal = localStorage.getItem('refreshToken')
    if (!refreshTokenVal) return false
    try {
      const res = await authApi.post('/refresh', { refreshToken: refreshTokenVal })
      if (res.data?.token) {
        localStorage.setItem('authToken', res.data.token)
        if (res.data.refreshToken) localStorage.setItem('refreshToken', res.data.refreshToken)
        if (res.data.sessionId) localStorage.setItem('sessionId', res.data.sessionId)
        return true
      }
    } catch (e) {
      console.warn('[session] Token refresh failed:', e.message)
    }
    return false
  }

  async function checkSession () {
    // Already expired — stop checking, wait for user to click OK
    if (sessionExpired.value) return

    const idleTime = Date.now() - lastActivity

    // Idle timeout → show expired dialog
    if (idleTime >= IDLE_TIMEOUT_MS) {
      sessionExpired.value = true
      if (onSessionExpired) onSessionExpired()
      return
    }

    // Idle warning
    if (idleTime >= IDLE_WARNING_MS) {
      showIdleWarning.value = true
    }

    // Check token expiry
    const expiry = getTokenExpiry()
    if (!expiry) return

    const timeLeft = expiry - Date.now()

    if (timeLeft <= 0) {
      if (idleTime < IDLE_TIMEOUT_MS) {
        const ok = await refreshToken()
        if (!ok) {
          sessionExpired.value = true
          if (onSessionExpired) onSessionExpired()
        }
      } else {
        sessionExpired.value = true
        if (onSessionExpired) onSessionExpired()
      }
    } else if (timeLeft <= REFRESH_BUFFER_MS && idleTime < IDLE_TIMEOUT_MS) {
      await refreshToken()
    }
  }

  function clearSession () {
    showIdleWarning.value = false
    sessionExpired.value = false
    localStorage.removeItem('spaceUrl')
    localStorage.removeItem('securityContext')
    localStorage.removeItem('sessionId')
    localStorage.removeItem('username')
    localStorage.removeItem('email')
    localStorage.removeItem('authToken')
    localStorage.removeItem('refreshToken')
    localStorage.removeItem('userRole')
  }

  onMounted(() => {
    activityEvents.forEach(e => document.addEventListener(e, onActivity, { passive: true }))
    checkSession()
    timer = setInterval(checkSession, CHECK_INTERVAL_MS)
  })

  onUnmounted(() => {
    activityEvents.forEach(e => document.removeEventListener(e, onActivity))
    if (timer) clearInterval(timer)
  })

  return { showIdleWarning, sessionExpired, checkSession, clearSession }
}
