import { AUTH_BASE } from './useAuthApi.js'

/**
 * Tell the server that this user is no longer online (logout, leaving the dashboard, closing the tab),
 * so other users see the user as offline at once instead of after the 90 s heartbeat timeout.
 * Reads the token and program now; `keepalive` lets the request finish while the page is closing.
 * Call it BEFORE the token is removed from localStorage.
 */
export function chatGoOffline () {
  const token = localStorage.getItem('authToken')
  const programId = localStorage.getItem('programId')
  if (!token || !programId) return
  try {
    fetch(`${AUTH_BASE}/chat/offline`, {
      method: 'POST',
      keepalive: true,
      headers: { Authorization: `Bearer ${token}`, 'X-Program-Id': programId, 'Content-Type': 'application/json' },
      body: '{}'
    }).catch(() => {})
  } catch { /* best effort */ }
}
