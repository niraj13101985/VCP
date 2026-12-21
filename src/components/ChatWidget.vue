<template>
  <div class="chat-root" :style="{ right: pos.right + 'px', bottom: pos.bottom + 'px' }">
    <!-- Floating button (drag to move, click to open) -->
    <v-btn
      v-if="!open"
      class="chat-fab"
      color="primary"
      size="large"
      icon
      elevation="6"
      title="Chat with online users (drag to move)"
      @pointerdown="startDrag"
      @click="onFabClick"
    >
      <v-badge :content="totalUnread" :model-value="totalUnread > 0" color="error" floating>
        <v-icon size="26">mdi-message-text</v-icon>
      </v-badge>
    </v-btn>

    <!-- Chat panel -->
    <v-card v-else class="chat-panel" elevation="10" rounded="lg">
      <div class="chat-head" title="Drag to move" @pointerdown="startDrag">
        <v-btn v-if="active" icon size="x-small" variant="text" color="white" class="mr-1" @click="closeConversation">
          <v-icon size="18">mdi-arrow-left</v-icon>
        </v-btn>
        <v-icon v-else size="20" color="white" class="mr-2">mdi-message-text</v-icon>
        <div class="chat-title">
          <template v-if="active">
            {{ active.name }}
            <span class="presence-dot" :class="active.online ? 'on' : 'off'" />
          </template>
          <template v-else>Chat · online in {{ programName || 'this program' }}</template>
        </div>
        <v-spacer />
        <v-btn icon size="x-small" variant="text" color="white" @click="closePanel"><v-icon size="18">mdi-close</v-icon></v-btn>
      </div>

      <!-- Contact list -->
      <div v-if="!active" class="chat-body">
        <div v-if="!contacts.length" class="chat-empty">
          <v-icon size="40" color="grey-lighten-1">mdi-account-off-outline</v-icon>
          <div>No other users are online right now.</div>
        </div>
        <div v-for="c in contacts" :key="c.id" class="contact" @click="openConversation(c)">
          <v-avatar size="34" :color="c.online ? 'primary' : 'grey'">
            <span class="text-caption font-weight-bold text-white">{{ initials(c.name) }}</span>
          </v-avatar>
          <div class="contact-info">
            <div class="contact-name">{{ c.name }}</div>
            <div class="contact-sub">{{ c.online ? 'Online' : 'Offline' }}</div>
          </div>
          <span class="presence-dot" :class="c.online ? 'on' : 'off'" />
          <v-chip v-if="c.unread" size="x-small" color="error" variant="flat" class="ml-2">{{ c.unread }}</v-chip>
        </div>
      </div>

      <!-- Conversation -->
      <template v-else>
        <div ref="scrollEl" class="chat-body chat-messages">
          <div v-if="!messages.length" class="chat-empty">Say hello to {{ active.name }}.</div>
          <template v-for="m in messages" :key="m.Id">
            <!-- "<name> closed the chat" notice -->
            <div v-if="m.Kind === 'close'" class="msg system">
              <div class="bubble">{{ m.SenderId === meId ? 'You' : active.name }} closed the chat</div>
              <div class="time">{{ fmtTime(m.CreatedAt) }}</div>
            </div>
            <div v-else class="msg" :class="m.SenderId === meId ? 'mine' : (m.SenderId === 'system' ? 'system' : 'theirs')">
              <div v-if="m.SenderId !== 'system'" class="sender">{{ m.SenderId === meId ? 'You' : active.name }}</div>
              <div class="bubble">{{ m.Body }}</div>
              <div class="time">{{ fmtTime(m.CreatedAt) }}</div>
            </div>
          </template>
        </div>
        <div v-if="!active.online" class="offline-note">{{ active.name }} is offline. Messages can only be sent to online users.</div>
        <div class="chat-input">
          <v-text-field
            v-model="draft"
            placeholder="Type a message"
            density="compact"
            variant="outlined"
            hide-details
            maxlength="1000"
            :disabled="!active.online"
            @keyup.enter="send"
          />
          <v-btn icon color="primary" variant="flat" size="small" class="ml-2" :disabled="!active.online || !draft.trim()" :loading="sending" @click="send">
            <v-icon size="18">mdi-send</v-icon>
          </v-btn>
        </div>
      </template>
    </v-card>
  </div>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onUnmounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'
import { chatGoOffline } from '../composables/useChatPresence.js'

const open = ref(false)
const contacts = ref([])
const active = ref(null)
const messages = ref([])
const draft = ref('')
const sending = ref(false)
const scrollEl = ref(null)
const programName = localStorage.getItem('programName') || ''

const totalUnread = computed(() => contacts.value.reduce((s, c) => s + (c.unread || 0), 0))

// Own user id from the JWT (same way the other views read it)
const meId = computed(() => {
  try { return String(JSON.parse(atob(localStorage.getItem('authToken').split('.')[1])).sub || '').toLowerCase() } catch { return '' }
})

function initials (name) {
  const p = String(name || '').trim().split(/\s+/)
  return ((p[0]?.[0] || '') + (p.length > 1 ? p[p.length - 1][0] : '')).toUpperCase() || 'U'
}
function fmtTime (d) {
  try { return new Date(d).toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' }) } catch { return '' }
}

// Heartbeat: marks me online and returns the contact list
async function heartbeat () {
  if (!localStorage.getItem('authToken') || !localStorage.getItem('programId')) return
  try {
    const res = await authApi.post('/chat/heartbeat')
    contacts.value = res.data?.data || []
    if (active.value) {
      const c = contacts.value.find(x => x.id === active.value.id)
      active.value = c ? c : { ...active.value, online: false }
    }
  } catch { /* offline or session ended: the auth interceptor handles 401 */ }
}

async function loadMessages (markRead = true) {
  if (!active.value) return
  try {
    const res = await authApi.get('/chat/messages', { params: { with: active.value.id } })
    messages.value = res.data?.data || []
    await nextTick()
    if (scrollEl.value) scrollEl.value.scrollTop = scrollEl.value.scrollHeight
    if (markRead) heartbeat() // refreshes unread counts
  } catch { /* ignore */ }
}

function openPanel () { open.value = true; heartbeat(); nextTick(clampPos) }

// ── Drag to move (position kept in localStorage) ──
const POS_KEY = 'chatWidgetPos'
const pos = ref((() => {
  try { const p = JSON.parse(localStorage.getItem(POS_KEY)); if (p && Number.isFinite(p.right) && Number.isFinite(p.bottom)) return p } catch { /* default */ }
  return { right: 20, bottom: 20 }
})())
let drag = null
let dragged = false

function clampPos () {
  const el = document.querySelector('.chat-root')
  const w = el?.offsetWidth || 56
  const h = el?.offsetHeight || 56
  pos.value = {
    right: Math.min(Math.max(0, pos.value.right), Math.max(0, window.innerWidth - w)),
    bottom: Math.min(Math.max(0, pos.value.bottom), Math.max(0, window.innerHeight - h))
  }
}
function startDrag (e) {
  if (e.button !== 0 || e.target.closest('.chat-head .v-btn')) return // let header buttons work
  drag = { x: e.clientX, y: e.clientY, right: pos.value.right, bottom: pos.value.bottom }
  dragged = false
  window.addEventListener('pointermove', onDrag)
  window.addEventListener('pointerup', endDrag)
}
function onDrag (e) {
  if (!drag) return
  const dx = e.clientX - drag.x
  const dy = e.clientY - drag.y
  if (!dragged && Math.abs(dx) + Math.abs(dy) < 5) return
  dragged = true
  e.preventDefault()
  pos.value = { right: drag.right - dx, bottom: drag.bottom - dy }
  clampPos()
}
function endDrag () {
  window.removeEventListener('pointermove', onDrag)
  window.removeEventListener('pointerup', endDrag)
  if (dragged) localStorage.setItem(POS_KEY, JSON.stringify(pos.value))
  drag = null
}
function onFabClick () {
  if (dragged) { dragged = false; return } // the drag ended on the button: not a click
  openPanel()
}
async function openConversation (c) { active.value = c; messages.value = []; await loadMessages() }

// Leaving a conversation (back arrow or X) tells the other user that I closed the chat
function notifyClosed () {
  if (!active.value || !messages.value.some(m => m.Kind !== 'close' && m.SenderId !== 'system')) return
  authApi.post('/chat/close', { to: active.value.id }).catch(() => { /* best effort */ })
}
function closeConversation () { notifyClosed(); active.value = null; messages.value = []; heartbeat() }
function closePanel () { notifyClosed(); active.value = null; messages.value = []; open.value = false }

async function send () {
  const text = draft.value.trim()
  if (!text || !active.value || sending.value) return
  sending.value = true
  try {
    const res = await authApi.post('/chat/messages', { to: active.value.id, body: text })
    messages.value.push(res.data?.data)
    draft.value = ''
    await nextTick()
    if (scrollEl.value) scrollEl.value.scrollTop = scrollEl.value.scrollHeight
  } catch (e) {
    const msg = e.response?.data?.error || e.response?.data?.message || 'Message not sent'
    messages.value.push({ Id: 'err-' + Date.now(), SenderId: 'system', Body: msg, CreatedAt: new Date().toISOString() })
    if (e.response?.status === 409) heartbeat() // recipient went offline: refresh presence
  } finally {
    sending.value = false
  }
}

// A new message for me arrives on the live stream: reload the open conversation and the unread counts
onLiveChange(['chat'], () => {
  if (open.value && active.value) loadMessages()
  else heartbeat()
})

let timer = null
onMounted(() => {
  heartbeat()
  timer = setInterval(() => { if (!document.hidden || open.value) heartbeat() }, 20000)
  // Closing the tab or browser: go offline at once
  window.addEventListener('pagehide', chatGoOffline)
  window.addEventListener('resize', clampPos)
  nextTick(clampPos)
})
// The widget is removed when the dashboard closes (back to the Programs page): not online here any more.
// (Logout calls chatGoOffline itself before the token is cleared.)
onUnmounted(() => {
  clearInterval(timer)
  window.removeEventListener('pagehide', chatGoOffline)
  window.removeEventListener('resize', clampPos)
  endDrag()
  chatGoOffline()
})
</script>

<style scoped>
.chat-root { position: fixed; z-index: 2400; }
.chat-fab { box-shadow: 0 4px 14px rgba(0,0,0,.25); cursor: grab; touch-action: none; }
.chat-head { cursor: move; user-select: none; touch-action: none; }
.chat-panel { width: 340px; height: 460px; display: flex; flex-direction: column; overflow: hidden; }
.chat-head { display: flex; align-items: center; padding: 10px 12px; color: white; background: linear-gradient(135deg, #003c5a, #005685); flex-shrink: 0; }
.chat-title { font-size: 14px; font-weight: 700; display: flex; align-items: center; gap: 8px; }
.chat-body { flex: 1; min-height: 0; overflow-y: auto; background: #f8fafc; }
.chat-empty { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 36px 20px; color: #888; font-size: 13px; text-align: center; }
.contact { display: flex; align-items: center; gap: 10px; padding: 10px 14px; cursor: pointer; border-bottom: 1px solid #eef1f4; background: white; }
.contact:hover { background: #f0f6fb; }
.contact-info { flex: 1; min-width: 0; }
.contact-name { font-size: 13px; font-weight: 600; color: #1a1a2e; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.contact-sub { font-size: 11px; color: #999; }
.presence-dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; flex-shrink: 0; }
.presence-dot.on { background: #2e7d32; }
.presence-dot.off { background: #bdbdbd; }
.chat-messages { padding: 12px; display: flex; flex-direction: column; gap: 8px; }
.msg { display: flex; flex-direction: column; max-width: 82%; }
.msg.mine { align-self: flex-end; align-items: flex-end; }
.msg.theirs { align-self: flex-start; }
.sender { font-size: 11px; font-weight: 700; color: #005685; margin-bottom: 2px; }
.msg.mine .sender { color: #777; }
.msg.system { align-self: center; max-width: 92%; }
.msg.system .bubble { background: #fff3e0; color: #e65100; border: 1px solid #ffe0b2; font-size: 12px; }
.bubble { padding: 8px 12px; border-radius: 14px; font-size: 13px; line-height: 1.4; word-break: break-word; white-space: pre-wrap; }
.msg.mine .bubble { background: #005685; color: white; border-bottom-right-radius: 4px; }
.msg.theirs .bubble { background: white; color: #222; border: 1px solid #e3e8ee; border-bottom-left-radius: 4px; }
.time { font-size: 10px; color: #aaa; margin-top: 2px; }
.offline-note { padding: 6px 12px; font-size: 11px; color: #e65100; background: #fff3e0; flex-shrink: 0; }
.chat-input { display: flex; align-items: center; padding: 10px; border-top: 1px solid #e8ecf0; background: white; flex-shrink: 0; }
</style>
