<template>
  <div class="cron-view">
    <!-- Banner -->
    <div class="page-banner mb-4">
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-timer-cog-outline</v-icon></div>
          <div>
            <div class="banner-title">Cron Jobs</div>
            <div class="banner-sub">
              {{ jobs.length }} scheduled job{{ jobs.length !== 1 ? 's' : '' }} ·
              {{ enabledCount }} enabled · {{ jobs.length - enabledCount }} disabled ·
              the on/off setting is saved and kept after a restart
            </div>
          </div>
        </div>
        <v-btn color="white" variant="flat" rounded="pill" size="large" class="action-btn" elevation="2" :loading="loading" @click="load">
          <v-icon start size="18">mdi-refresh</v-icon>Refresh
        </v-btn>
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />
    <v-alert v-if="loadError" type="error" variant="tonal" density="compact" class="mb-3">{{ loadError }}</v-alert>

    <div class="tbl-wrap">
      <table class="tbl">
        <thead>
          <tr><th>Job</th><th>What it does</th><th>Schedule</th><th>Status</th><th>Last Run</th><th>Last Changed</th><th>Enabled</th></tr>
        </thead>
        <tbody>
          <tr v-if="!jobs.length && !loading"><td colspan="7" class="text-center pa-6 text-grey">No jobs returned by the server.</td></tr>
          <tr v-for="j in jobs" :key="j.name" :class="{ 'row-off': !j.enabled }">
            <td>
              <div class="font-weight-bold" style="color:#005685">{{ j.label || j.name }}</div>
              <div class="text-caption text-grey">{{ j.name }}</div>
            </td>
            <td style="font-size:12px;max-width:380px">{{ j.description || '—' }}</td>
            <td style="font-size:12px">
              <div class="d-flex align-center ga-1">
                <span style="white-space:nowrap">{{ j.schedule || '—' }}</span>
                <v-btn icon size="x-small" variant="text" color="primary" :disabled="!!busy" :title="`Change schedule of ${j.label || j.name}`" @click="openSchedule(j)">
                  <v-icon size="16">mdi-pencil</v-icon>
                </v-btn>
              </div>
              <div v-if="!j.isDefaultSchedule" class="text-caption text-orange-darken-2">Custom<template v-if="j.scheduleChangedBy"> · {{ j.scheduleChangedBy }}</template></div>
              <div v-if="j.enabled && j.nextRun" class="text-caption text-grey">Next: {{ fmtDate(j.nextRun) }}</div>
            </td>
            <td>
              <v-chip size="small" :color="j.enabled ? 'success' : 'error'" variant="tonal" label>
                <v-icon start size="14">{{ j.enabled ? 'mdi-play-circle' : 'mdi-pause-circle' }}</v-icon>{{ j.enabled ? 'Enabled' : 'Disabled' }}
              </v-chip>
            </td>
            <td style="font-size:11px;white-space:nowrap">{{ j.lastRun ? fmtDate(j.lastRun) : 'Not run since start-up' }}</td>
            <td style="font-size:11px;white-space:nowrap">
              <template v-if="j.changedAt">{{ fmtDate(j.changedAt) }}<div v-if="j.changedBy" class="text-grey">{{ j.changedBy }}</div></template>
              <span v-else class="text-grey">Default (enabled)</span>
            </td>
            <td>
              <v-switch
                :model-value="j.enabled"
                color="success"
                density="compact"
                hide-details
                inset
                :loading="busy === j.name"
                :disabled="!!busy"
                :aria-label="(j.enabled ? 'Disable ' : 'Enable ') + (j.label || j.name)"
                @update:model-value="v => setJob(j, v)"
              />
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="text-caption text-grey mt-3">
      A disabled job is skipped at its next scheduled time; a run that has already started finishes.
      Use the pencil next to a schedule to change how often a job runs. On/off and schedule changes take effect immediately on this server and are kept after a restart.
    </div>

    <!-- Confirm before switching a job off -->
    <v-dialog v-model="confirm.show" max-width="460">
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">mdi-pause-circle</v-icon>Disable {{ confirm.job?.label }}?</v-card-title>
        <v-card-text class="pa-4">
          {{ confirm.job?.description }}
          <div class="mt-3"><strong>While disabled this job does not run.</strong> It stays disabled after a restart until you enable it again.</div>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="confirm.show = false">Cancel</v-btn>
          <v-btn color="error" variant="flat" @click="confirmDisable">Disable</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Change schedule -->
    <v-dialog v-model="sched.show" max-width="520" persistent>
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">mdi-calendar-clock</v-icon>Schedule: {{ sched.job?.label }}</v-card-title>
        <v-card-text class="pa-4">
          <div class="text-body-2 mb-3">Current: <b>{{ sched.job?.schedule }}</b><br>Default: {{ sched.job?.defaultScheduleText }}</div>

          <v-btn-toggle v-model="sched.type" mandatory color="primary" variant="outlined" density="compact" class="mb-4">
            <v-btn value="interval"><v-icon start size="16">mdi-timer-sync-outline</v-icon>Repeat every</v-btn>
            <v-btn value="daily"><v-icon start size="16">mdi-calendar-today</v-icon>Daily at</v-btn>
          </v-btn-toggle>

          <template v-if="sched.type === 'interval'">
            <div class="d-flex ga-3">
              <v-text-field v-model.number="sched.amount" type="number" min="1" label="Every" density="compact" variant="outlined" style="max-width:140px" :rules="[intervalRule]" />
              <v-select v-model="sched.unit" :items="unitItems" label="Unit" density="compact" variant="outlined" style="max-width:160px" />
            </div>
            <div class="text-caption text-grey">Between 30 seconds and 24 hours. The next run starts one interval after you save.</div>
          </template>

          <template v-else>
            <div class="d-flex flex-wrap ga-2 mb-2">
              <v-chip v-for="(t, i) in sched.times" :key="t" closable color="primary" variant="tonal" label @click:close="sched.times.splice(i, 1)">{{ t }}</v-chip>
              <span v-if="!sched.times.length" class="text-caption text-error">Add at least one time.</span>
            </div>
            <div class="d-flex align-center ga-2">
              <v-text-field v-model="sched.newTime" type="time" label="Add time (HH:mm)" density="compact" variant="outlined" hide-details style="max-width:180px" @keyup.enter="addTime" />
              <v-btn variant="tonal" color="primary" :disabled="!sched.newTime || sched.times.length >= 12" @click="addTime"><v-icon start>mdi-plus</v-icon>Add</v-btn>
            </div>
            <div class="text-caption text-grey mt-2">
              Times are in the server's time zone ({{ sched.job?.timeZone }}, now {{ sched.job?.serverTime }}). Up to 12 times a day.
              <template v-if="sched.job?.runAfterStartup"> The job also runs once shortly after the server starts.</template>
            </div>
          </template>

          <v-alert v-if="sched.error" type="error" variant="tonal" density="compact" class="mt-3">{{ sched.error }}</v-alert>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-btn v-if="!sched.job?.isDefaultSchedule" variant="text" color="warning" :loading="sched.saving === 'reset'" :disabled="!!sched.saving" @click="resetSchedule">
            <v-icon start>mdi-restore</v-icon>Reset to default
          </v-btn>
          <v-spacer />
          <v-btn variant="outlined" :disabled="!!sched.saving" @click="sched.show = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="sched.saving === 'save'" :disabled="!!sched.saving || !scheduleValid" @click="saveSchedule">
            <v-icon start>mdi-content-save</v-icon>Save
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="3000">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

const jobs = ref([])
const loading = ref(false)
const loadError = ref('')
const busy = ref('')
const confirm = reactive({ show: false, job: null })
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const enabledCount = computed(() => jobs.value.filter(j => j.enabled).length)

function notify (m, c = 'success') { snackMsg.value = m; snackColor.value = c; snack.value = true }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }
function fmtDate (d) { try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', second: '2-digit' }) } catch { return d } }

async function load () {
  loading.value = true; loadError.value = ''
  try {
    const res = await authApi.get('/admin/cron')
    // Response is a map: jobName -> { name, label, description, schedule, enabled, ... }
    jobs.value = Object.values(res.data || {})
  } catch (e) {
    loadError.value = 'Could not load cron jobs: ' + errMsg(e)
  } finally { loading.value = false }
}

function setJob (job, on) {
  if (!on) { confirm.job = job; confirm.show = true; return }
  apply(job, true)
}
function confirmDisable () { const j = confirm.job; confirm.show = false; if (j) apply(j, false) }

async function apply (job, on) {
  busy.value = job.name
  try {
    await authApi.post(`/admin/cron/${encodeURIComponent(job.name)}/${on ? 'enable' : 'disable'}`)
    notify(`${job.label || job.name} ${on ? 'enabled' : 'disabled'}`, on ? 'success' : 'warning')
    await load()
  } catch (e) {
    notify(errMsg(e), 'error')
  } finally { busy.value = '' }
}

onMounted(load)

// ── Change schedule (sysadmin: admin.manage) ──
const unitItems = [{ title: 'seconds', value: 1 }, { title: 'minutes', value: 60 }, { title: 'hours', value: 3600 }]
const sched = reactive({ show: false, job: null, type: 'interval', amount: 60, unit: 1, times: [], newTime: '', error: '', saving: '' })
const intervalSeconds = computed(() => Math.round(Number(sched.amount) * sched.unit))
function intervalRule () {
  const s = intervalSeconds.value
  return (Number.isFinite(s) && s >= 30 && s <= 86400) || 'Between 30 seconds and 24 hours'
}
const scheduleValid = computed(() => sched.type === 'interval' ? intervalRule() === true : sched.times.length > 0)

function openSchedule (job) {
  const v = job.scheduleValue || job.defaultSchedule || ''
  sched.job = job; sched.error = ''; sched.saving = ''; sched.newTime = ''
  if (v.startsWith('every:')) {
    const n = Number(v.slice(6))
    sched.type = 'interval'
    if (n % 3600 === 0) { sched.amount = n / 3600; sched.unit = 3600 } else if (n % 60 === 0) { sched.amount = n / 60; sched.unit = 60 } else { sched.amount = n; sched.unit = 1 }
    sched.times = []
  } else {
    sched.type = 'daily'
    sched.times = v.startsWith('daily:') ? v.slice(6).split(',').filter(Boolean) : []
    sched.amount = 60; sched.unit = 1
  }
  sched.show = true
}
function addTime () {
  const t = (sched.newTime || '').slice(0, 5)
  if (!/^\d{2}:\d{2}$/.test(t)) return
  if (!sched.times.includes(t)) sched.times = [...sched.times, t].sort()
  sched.newTime = ''
}
async function saveSchedule () {
  if (!scheduleValid.value) return
  sched.saving = 'save'; sched.error = ''
  try {
    const body = sched.type === 'interval' ? { type: 'interval', seconds: intervalSeconds.value } : { type: 'daily', times: sched.times }
    const res = await authApi.put(`/admin/cron/${encodeURIComponent(sched.job.name)}/schedule`, body)
    notify(res.data?.message || 'Schedule saved')
    sched.show = false
    await load()
  } catch (e) {
    sched.error = errMsg(e)
  } finally { sched.saving = '' }
}
async function resetSchedule () {
  sched.saving = 'reset'; sched.error = ''
  try {
    const res = await authApi.post(`/admin/cron/${encodeURIComponent(sched.job.name)}/schedule/reset`)
    notify(res.data?.message || 'Schedule reset', 'info')
    sched.show = false
    await load()
  } catch (e) {
    sched.error = errMsg(e)
  } finally { sched.saving = '' }
}
</script>

<style scoped>
.cron-view { padding-bottom: 24px; }
.page-banner { display: flex; border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; flex: 1; align-items: center; justify-content: space-between; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; flex: 1; min-width: 0; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.75); }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.tbl-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 10px 12px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; white-space: nowrap; }
.tbl tbody td { padding: 10px 12px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
.tbl tbody tr:hover { background: #f0f6fb; }
.row-off { background: #fafafa; }
.dlg-head { background: linear-gradient(135deg, #003c5a, #005685); color: white; }
</style>
