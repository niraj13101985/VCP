/**
 * Live updates via Server-Sent Events, with a polling fallback.
 *
 * One shared connection per browser tab for the current program.
 *   1. POST /events/ticket  (JWT + X-Program-Id) → one-time ticket
 *   2. EventSource /events/stream?ticket=...     → "change" events { topic, version }
 *   3. If the stream is down: GET /events/version every 20 s; a new version → reload everything.
 *
 * Views register a reload function per topic:
 *   onLiveChange(['packages','exchange'], () => loadData())
 * Events carry no data; the view reloads through the normal API (access rules still apply).
 */
import { onMounted, onUnmounted } from 'vue'
import { authApi, AUTH_BASE } from './useAuthApi.js'

const POLL_MS = 15000
/** Views that show figures (Dashboard, Analytics) also refresh on this fixed interval. */
export const LIVE_REFRESH_MS = 15000
const RECONNECT_MS = 5000
const DEBOUNCE_MS = 400

const listeners = new Set()     // { topics:Set|null, fn }
let source = null
let started = false
let pollTimer = null
let reconnectTimer = null
let lastVersion = null
let programId = null
const pending = new Map()       // fn → timeout (debounce bursts of events)

function notify (topic) {
  for (const l of listeners) {
    if (l.topics && topic !== '*' && !l.topics.has(topic)) continue
    clearTimeout(pending.get(l.fn))
    pending.set(l.fn, setTimeout(() => { pending.delete(l.fn); try { l.fn(topic) } catch (e) { console.warn('[live] reload failed', e) } }, DEBOUNCE_MS))
  }
}

function startPolling () {
  if (pollTimer) return
  pollTimer = setInterval(async () => {
    if (document.hidden) return
    try {
      const res = await authApi.get('/events/version')
      const v = res.data?.data?.version
      if (lastVersion !== null && v !== lastVersion) notify('*')
      lastVersion = v
    } catch { /* offline / session expired: auth interceptor handles 401 */ }
  }, POLL_MS)
}

function stopPolling () { clearInterval(pollTimer); pollTimer = null }

async function connect () {
  clearTimeout(reconnectTimer)
  if (source) { source.close(); source = null }
  if (!localStorage.getItem('authToken') || !localStorage.getItem('programId')) return
  programId = localStorage.getItem('programId')

  let ticket
  try {
    const res = await authApi.post('/events/ticket')
    ticket = res.data?.data?.ticket
    const v = res.data?.data?.version
    // Missed changes while disconnected → refresh once
    if (lastVersion !== null && v !== lastVersion) notify('*')
    lastVersion = v
  } catch {
    startPolling()
    reconnectTimer = setTimeout(connect, RECONNECT_MS * 6)
    return
  }

  source = new EventSource(`${AUTH_BASE}/events/stream?ticket=${encodeURIComponent(ticket)}`)
  source.addEventListener('ready', () => stopPolling())
  source.addEventListener('change', (e) => {
    try {
      const d = JSON.parse(e.data)
      lastVersion = null // version from stream is per-topic; resync on next ticket
      notify(d.topic)
    } catch { /* ignore */ }
  })
  source.onerror = () => {
    // Ticket is single-use, so EventSource can't reconnect by itself: close, poll, retry
    if (source) { source.close(); source = null }
    startPolling()
    clearTimeout(reconnectTimer)
    reconnectTimer = setTimeout(connect, RECONNECT_MS)
  }
}

function onVisibility () {
  if (document.hidden) return
  if (!source) connect()
  notify('*') // back on the tab → one refresh
}

/** Start the shared connection (once per tab). Call again after switching program. */
export function startLiveUpdates () {
  if (started && programId === localStorage.getItem('programId')) return
  started = true
  connect()
  document.removeEventListener('visibilitychange', onVisibility)
  document.addEventListener('visibilitychange', onVisibility)
}

export function stopLiveUpdates () {
  started = false
  clearTimeout(reconnectTimer)
  stopPolling()
  if (source) { source.close(); source = null }
  lastVersion = null
  document.removeEventListener('visibilitychange', onVisibility)
}

/**
 * Register a reload callback for the lifetime of the calling component.
 * @param {string[]|null} topics  e.g. ['packages','exchange']; null = every change
 * @param {Function} fn           reload function
 */
export function onLiveChange (topics, fn) {
  const entry = { topics: topics ? new Set(topics) : null, fn }
  onMounted(() => listeners.add(entry))
  onUnmounted(() => { listeners.delete(entry); clearTimeout(pending.get(fn)); pending.delete(fn) })
}
