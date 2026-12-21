<template>
  <div class="ex-view">
    <!-- Banner -->
    <div class="page-banner mb-4">
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-alert-decagram-outline</v-icon></div>
          <div>
            <div class="banner-title">Exceptions</div>
            <div class="banner-sub">
              {{ summary.open }} open · {{ summary.high }} high · {{ summary.escalated }} escalated · {{ summary.closed }} closed.
              Failed imports and exports, rejected SDDPs and items that missed their SLA.
            </div>
          </div>
        </div>
        <div class="d-flex ga-2">
          <v-btn v-if="canRunCheck" color="white" variant="outlined" rounded="pill" class="action-btn-o" :loading="checking" title="Run the SLA check now" @click="runCheck">
            <v-icon start size="18">mdi-timer-sand</v-icon>Check SLA now
          </v-btn>
          <v-btn color="white" variant="flat" rounded="pill" class="action-btn" :loading="loading" @click="load">
            <v-icon start size="18">mdi-refresh</v-icon>Refresh
          </v-btn>
        </div>
      </div>
    </div>

    <!-- Filters -->
    <div class="d-flex align-center ga-3 mb-3 flex-wrap">
      <v-btn-toggle v-model="statusFilter" mandatory density="compact" color="primary" variant="outlined" @update:model-value="load">
        <v-btn value="Open">Open</v-btn>
        <v-btn value="Closed">Closed</v-btn>
        <v-btn value="All">All</v-btn>
      </v-btn-toggle>
      <v-select v-model="categoryFilter" :items="categoryItems" label="Category" density="compact" variant="outlined" hide-details style="max-width:260px" @update:model-value="load" />
      <v-spacer />
      <span class="text-caption text-grey">{{ rows.length }} shown</span>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />
    <v-alert v-if="loadError" type="error" variant="tonal" density="compact" class="mb-3">{{ loadError }}</v-alert>

    <div class="tbl-wrap">
      <table class="tbl">
        <thead>
          <tr><th style="width:80px">Severity</th><th>Exception</th><th style="width:150px">Item</th><th style="width:150px">Owner</th><th style="width:110px">Status</th><th style="width:90px">Age</th><th style="width:260px">Actions</th></tr>
        </thead>
        <tbody>
          <tr v-if="!rows.length && !loading"><td colspan="7" class="text-center pa-6 text-grey">
            <v-icon size="32" color="success" class="mb-1">mdi-check-circle-outline</v-icon><div>Nothing here. No {{ statusFilter === 'Closed' ? 'closed' : 'open' }} exceptions in this program.</div>
          </td></tr>
          <tr v-for="e in rows" :key="e.Id">
            <td><v-chip size="x-small" label :color="sevColor(e.Severity)" variant="flat">{{ e.Severity }}</v-chip></td>
            <td>
              <div class="font-weight-bold" style="color:#005685">{{ e.Title }}</div>
              <div class="text-caption text-grey" style="white-space:pre-wrap">{{ shorten(e.Detail) }}</div>
              <div class="mt-1 d-flex ga-1 flex-wrap">
                <v-chip size="x-small" label variant="tonal">{{ categoryLabel(e.Category) }}</v-chip>
                <v-chip v-if="e.Escalated" size="x-small" label color="error" variant="tonal"><v-icon start size="12">mdi-arrow-up-bold-circle</v-icon>Escalated</v-chip>
                <v-chip v-if="e.RetryCount > 0" size="x-small" label color="warning" variant="tonal">Repeated {{ e.RetryCount }}x</v-chip>
              </div>
              <div v-if="e.Resolution" class="text-caption mt-1"><b>{{ e.Status }}:</b> {{ e.Resolution }} <span class="text-grey">({{ e.ResolvedBy }}, {{ fmt(e.ResolvedAt) }})</span></div>
            </td>
            <td style="font-size:12px"><div class="font-weight-bold">{{ e.RefName || '—' }}</div><div class="text-grey">{{ e.RefType || '' }}</div></td>
            <td style="font-size:12px">{{ e.OwnerName || '—' }}</td>
            <td><v-chip size="small" label :color="statusColor(e.Status)" variant="tonal">{{ e.Status }}</v-chip></td>
            <td style="font-size:12px;white-space:nowrap">{{ age(e.AgeHours) }}</td>
            <td>
              <div class="d-flex ga-1 flex-wrap">
                <template v-if="e.Status === 'Open' || e.Status === 'In Progress'">
                  <v-btn size="x-small" variant="tonal" color="primary" :disabled="!!busy" @click="takeIt(e)"><v-icon start size="14">mdi-account-check-outline</v-icon>{{ e.Status === 'Open' ? 'Take' : 'Take over' }}</v-btn>
                  <v-btn size="x-small" variant="tonal" color="success" :disabled="!!busy" @click="openAction(e, 'resolve')"><v-icon start size="14">mdi-check</v-icon>Resolve</v-btn>
                  <v-btn size="x-small" variant="tonal" color="grey-darken-1" :disabled="!!busy" @click="openAction(e, 'dismiss')"><v-icon start size="14">mdi-close</v-icon>Dismiss</v-btn>
                </template>
                <v-btn v-else size="x-small" variant="tonal" color="warning" :disabled="!!busy" @click="reopen(e)"><v-icon start size="14">mdi-restore</v-icon>Re-open</v-btn>
                <v-btn size="x-small" variant="text" icon title="History" @click="openHistory(e)"><v-icon size="16">mdi-history</v-icon></v-btn>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="text-caption text-grey mt-3">
      Exceptions open by themselves when an import or export fails, an SDDP is rejected, or an approval, review, exchange or receipt passes its SLA deadline.
      They close by themselves when the problem is gone (for example the export worked the next time). Hours are set in <code>vcp.sla.*</code>.
    </div>

    <!-- Resolve / dismiss -->
    <v-dialog v-model="action.show" max-width="520" persistent>
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">{{ action.type === 'resolve' ? 'mdi-check-circle' : 'mdi-close-circle' }}</v-icon>{{ action.type === 'resolve' ? 'Resolve' : 'Dismiss' }}: {{ action.item?.Title }}</v-card-title>
        <v-card-text class="pa-4">
          <div class="text-body-2 mb-3">{{ action.type === 'resolve' ? 'Describe what was done to fix it.' : 'Say why no action is needed.' }} This is kept in the history.</div>
          <v-textarea v-model="action.text" :label="action.type === 'resolve' ? 'How it was resolved *' : 'Reason *'" maxlength="1000" counter rows="3" density="compact" variant="outlined" autofocus />
          <v-alert v-if="action.error" type="error" variant="tonal" density="compact" class="mt-2">{{ action.error }}</v-alert>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" :disabled="action.saving" @click="action.show = false">Cancel</v-btn>
          <v-btn :color="action.type === 'resolve' ? 'success' : 'grey-darken-1'" variant="flat" :loading="action.saving" :disabled="action.text.trim().length < 5" @click="submitAction">
            {{ action.type === 'resolve' ? 'Resolve' : 'Dismiss' }}
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- History -->
    <v-dialog v-model="hist.show" max-width="560">
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">mdi-history</v-icon>History: {{ hist.item?.Title }}</v-card-title>
        <v-card-text class="pa-4" style="max-height:55vh;overflow-y:auto">
          <v-progress-linear v-if="hist.loading" indeterminate height="2" />
          <div v-for="(h, i) in hist.rows" :key="i" class="mb-3">
            <div class="text-body-2"><b>{{ histLabel(h.Action) }}</b> <span class="text-grey">· {{ h.PerformedBy || 'system' }} · {{ fmt(h.PerformedAt) }}</span></div>
            <div v-if="h.Detail" class="text-caption" style="white-space:pre-wrap">{{ h.Detail }}</div>
          </div>
          <div v-if="!hist.loading && !hist.rows.length" class="text-grey text-center">No history.</div>
        </v-card-text>
        <v-card-actions class="pa-4"><v-spacer /><v-btn variant="outlined" @click="hist.show = false">Close</v-btn></v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="3500">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'

const rows = ref([])
const summary = reactive({ open: 0, high: 0, escalated: 0, closed: 0 })
const loading = ref(false)
const loadError = ref('')
const busy = ref('')
const checking = ref(false)
const statusFilter = ref('Open')
const categoryFilter = ref('All')
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const canRunCheck = computed(() => ['admin', 'sysadmin'].includes(localStorage.getItem('userRole')))

const CATEGORIES = {
  SddpImportFailed: 'SDDP import failed',
  ExportFailed: 'Export to MFTS failed',
  NotReceived: 'Supplier did not receive',
  SddpRejected: 'SDDP rejected / failed',
  SlaApproval: 'SLA: approval',
  SlaSddpReview: 'SLA: SDDP review',
  SlaExchange: 'SLA: not sent to supplier',
  SlaReceipt: 'SLA: no receipt',
  SlaTask: 'SLA: approval task'
}
const categoryItems = [{ title: 'All categories', value: 'All' }, ...Object.entries(CATEGORIES).map(([value, title]) => ({ title, value }))]
const categoryLabel = c => CATEGORIES[c] || c

function notify (m, c = 'success') { snackMsg.value = m; snackColor.value = c; snack.value = true }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }
function fmt (d) { if (!d) return '—'; try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) } catch { return d } }
function age (h) { h = Number(h) || 0; return h < 1 ? '< 1 h' : h < 48 ? `${h} h` : `${Math.round(h / 24)} d` }
function shorten (s) { s = s || ''; return s.length > 260 ? s.slice(0, 260) + '…' : s }
function sevColor (s) { return { High: 'error', Medium: 'warning', Low: 'info' }[s] || 'grey' }
function statusColor (s) { return { Open: 'error', 'In Progress': 'warning', Resolved: 'success', Dismissed: 'grey' }[s] || 'grey' }
function histLabel (a) { return { RAISED: 'Raised', ASSIGNED: 'Assigned', RESOLVED: 'Resolved', DISMISSED: 'Dismissed', REOPENED: 'Re-opened', ESCALATED: 'Escalated', AUTO_RESOLVED: 'Closed automatically' }[a] || a }

async function load () {
  loading.value = true; loadError.value = ''
  try {
    const [list, sum] = await Promise.all([
      authApi.get('/ops/exceptions', { params: { status: statusFilter.value, category: categoryFilter.value === 'All' ? undefined : categoryFilter.value } }),
      authApi.get('/ops/exceptions/summary')
    ])
    rows.value = list.data?.data || []
    Object.assign(summary, sum.data?.data || {})
  } catch (e) {
    loadError.value = 'Could not load the exceptions: ' + errMsg(e)
  } finally { loading.value = false }
}

async function takeIt (e) {
  busy.value = e.Id
  try { await authApi.put(`/ops/exceptions/${e.Id}/assign`, {}); notify('You now own this exception'); await load() }
  catch (x) { notify(errMsg(x), 'error') } finally { busy.value = '' }
}
async function reopen (e) {
  busy.value = e.Id
  try { await authApi.put(`/ops/exceptions/${e.Id}/reopen`); notify('Exception re-opened', 'warning'); await load() }
  catch (x) { notify(errMsg(x), 'error') } finally { busy.value = '' }
}

const action = reactive({ show: false, type: 'resolve', item: null, text: '', error: '', saving: false })
function openAction (item, type) { Object.assign(action, { show: true, type, item, text: '', error: '', saving: false }) }
async function submitAction () {
  action.saving = true; action.error = ''
  try {
    const body = action.type === 'resolve' ? { resolution: action.text.trim() } : { reason: action.text.trim() }
    await authApi.put(`/ops/exceptions/${action.item.Id}/${action.type}`, body)
    action.show = false
    notify(action.type === 'resolve' ? 'Exception resolved' : 'Exception dismissed')
    await load()
  } catch (x) { action.error = errMsg(x) } finally { action.saving = false }
}

const hist = reactive({ show: false, item: null, rows: [], loading: false })
async function openHistory (item) {
  Object.assign(hist, { show: true, item, rows: [], loading: true })
  try { hist.rows = (await authApi.get(`/ops/exceptions/${item.Id}/history`)).data?.data || [] } catch { hist.rows = [] } finally { hist.loading = false }
}

async function runCheck () {
  checking.value = true
  try {
    const d = (await authApi.post('/ops/sla/check')).data?.data || {}
    notify(`SLA check done: ${d.reminders || 0} reminder(s), ${d.escalations || 0} escalation(s)`)
    await load()
  } catch (x) { notify(errMsg(x), 'error') } finally { checking.value = false }
}

// Reload when something changes in this program (the backend publishes the 'exceptions' topic when one opens or closes)
onLiveChange(['exceptions'], () => load())
onMounted(load)
</script>

<style scoped>
.ex-view { padding-bottom: 24px; }
.page-banner { display: flex; border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; flex: 1; align-items: center; justify-content: space-between; gap: 16px; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; flex: 1; min-width: 0; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.75); }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.action-btn-o { color: white !important; border-color: rgba(255,255,255,.6) !important; text-transform: none; }
.tbl-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 10px 12px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; white-space: nowrap; }
.tbl tbody td { padding: 10px 12px; border-bottom: 1px solid #f4f4f5; vertical-align: top; }
.tbl tbody tr:hover { background: #f0f6fb; }
.dlg-head { background: linear-gradient(135deg, #003c5a, #005685); color: white; }
</style>
