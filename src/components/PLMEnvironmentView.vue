<template>
  <div class="plm-env-view">
    <!-- Banner -->
    <div class="page-banner mb-4">
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-server-network</v-icon></div>
          <div>
            <div class="banner-title">{{ programName || 'Program' }} Environments</div>
            <div class="banner-sub">
              {{ environments.length }} environment{{ environments.length !== 1 ? 's' : '' }} configured for {{ programName || 'this program' }} ·
              only these appear on Create Package and the SDDP form of this program · inactive ones are hidden
            </div>
          </div>
        </div>
        <div class="d-flex align-center ga-2 banner-actions">
          <!-- Program = the one selected in the header switcher (this view reloads when it changes) -->
          <v-btn color="white" variant="flat" rounded="pill" size="large" class="action-btn" elevation="2" :disabled="!programId" @click="openCreate">
            <v-icon start size="18">mdi-plus</v-icon>Add Environment
          </v-btn>
        </div>
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Search / filter -->
    <div class="d-flex align-center flex-wrap ga-3 mb-3">
      <v-text-field
        v-model="search" placeholder="Search server, platform, URL, description"
        prepend-inner-icon="mdi-magnify" density="compact" variant="outlined" hide-details clearable
        class="search-field"
      />
      <v-select v-model="platformFilter" :items="platformItems" label="Platform" density="compact" variant="outlined" hide-details class="platform-filter" />
      <v-btn-toggle v-model="statusFilter" mandatory density="compact" color="primary" variant="outlined" divided>
        <v-btn value="All" size="small">All</v-btn>
        <v-btn value="Active" size="small">Active</v-btn>
        <v-btn value="Inactive" size="small">Inactive</v-btn>
      </v-btn-toggle>
      <v-spacer />
      <v-btn size="small" variant="tonal" color="primary" :loading="reloading" title="Re-read the program properties files from the server" @click="reloadFiles">
        <v-icon start size="16">mdi-file-refresh-outline</v-icon>Reload files
      </v-btn>
      <span class="text-caption text-grey">{{ filteredEnvs.length }} of {{ environments.length }} environments</span>
    </div>

    <div class="env-table-wrap">
      <table class="env-table">
        <thead>
          <tr>
            <th>PLM Server</th>
            <th>Platform</th>
            <th>Server URL</th>
            <th>Passport URL</th>
            <th>Also used by</th>
            <th>Status</th>
            <th>Inactive Since</th>
            <th>Last Activity</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="environments.length === 0"><td colspan="9" class="text-center pa-6 text-grey">No PLM environments configured for {{ programName || 'this program' }}. Click "Add Environment" to add one. Until then the program can use every Active environment.</td></tr>
          <tr v-else-if="filteredEnvs.length === 0"><td colspan="9" class="text-center pa-6 text-grey">No environments match the filter.</td></tr>
          <tr v-for="env in pagedEnvs" :key="env.Id" :class="{ 'row-inactive': env.Status === 'Inactive' }">
            <td class="font-weight-bold" style="color:#005685">{{ env.ServerName }}</td>
            <td><v-chip size="small" :color="env.Platform === 'MBSE' ? 'deep-purple' : 'primary'" label>{{ env.Platform }}</v-chip></td>
            <td class="text-grey url-cell" :title="env.ServerUrl">{{ env.ServerUrl || '—' }}</td>
            <td class="text-grey url-cell" :title="env.PassportUrl">{{ isThreeDx(env.Platform) ? (env.PassportUrl || '—') : 'n/a' }}</td>
            <td style="font-size:11px">{{ otherPrograms(env) || '—' }}</td>
            <td>
              <v-btn size="small" :color="env.Status === 'Active' ? 'success' : 'error'" variant="tonal" rounded="lg" class="status-btn" @click="toggleStatus(env)">
                <v-icon start size="15">{{ env.Status === 'Active' ? 'mdi-check-circle' : 'mdi-close-circle' }}</v-icon>
                {{ env.Status }}
              </v-btn>
            </td>
            <td style="font-size:11px;white-space:nowrap">{{ env.Status === 'Inactive' ? fmtDate(env.InactiveSince) : '—' }}</td>
            <td style="font-size:11px;white-space:nowrap">{{ fmtDate(env.LastActivityAt) }}</td>
            <td style="white-space:nowrap">
              <v-btn icon size="x-small" color="primary" variant="tonal" title="Edit" class="mr-1" @click="openEdit(env)">
                <v-icon size="16">mdi-pencil</v-icon>
              </v-btn>
              <v-btn icon size="x-small" color="error" variant="tonal" :title="`Remove from ${programName}`" @click="unlink(env)">
                <v-icon size="16">mdi-link-variant-off</v-icon>
              </v-btn>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Pagination -->
    <div v-if="filteredEnvs.length" class="d-flex align-center justify-end flex-wrap ga-3 mt-2">
      <span class="text-caption text-grey">Rows per page</span>
      <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
      <span class="text-caption text-grey">{{ pageFrom }}–{{ pageTo }} of {{ filteredEnvs.length }}</span>
      <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
    </div>

    <div class="text-caption text-grey mt-3">
      <v-icon size="14" class="mr-1">mdi-file-cog-outline</v-icon>
      Saved in <code>{{ filesDir || 'config/program-environments' }}</code> as <code>{{ fileName }}</code> (one file per program).
      You can edit these files and click Reload files, or restart the backend. Service secrets are not written to the files.
    </div>

    <!-- Create/Edit Dialog -->
    <v-dialog v-model="dialog" max-width="560" persistent>
      <v-card rounded="lg">
        <v-card-title class="pa-4" style="background:linear-gradient(135deg,#003c5a,#005685);color:white">
          <v-icon class="mr-2" color="white">mdi-server-network</v-icon>{{ editing ? 'Edit Environment' : 'Add PLM Environment' }}
        </v-card-title>
        <v-card-text class="pa-5">
          <v-form ref="formRef">
            <!-- Program comes from the selector in the banner; change it there to add to another program -->
            <v-text-field
              v-if="!editing"
              :model-value="programName" label="Program" readonly
              density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-airplane"
              append-inner-icon="mdi-lock-outline"
              hint="To add to another program, switch program in the header first" persistent-hint
            />
            <v-text-field v-else :model-value="editing.Programs || programName" label="Used by programs" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-airplane" readonly />
            <v-select v-model="form.platform" :items="platformOptions" label="Platform *" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-cloud" />
            <v-text-field v-model="form.serverName" label="Server Name (e.g. DEV001) *" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-label"
                          :rules="[v => !!(v || '').trim() || 'Server name is required']" />
            <v-text-field v-model="form.serverUrl" :label="isThreeDx(form.platform) ? '3DSpace Server URL *' : 'Server URL *'" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-link"
                          :rules="[urlRule]" />
            <v-text-field v-if="isThreeDx(form.platform)" v-model="form.passportUrl" label="Passport URL *" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-shield-key"
                          hint="3DPassport URL used to sign in to this 3DEXPERIENCE server" persistent-hint :rules="[urlRule]" />
            <v-text-field v-model="form.description" label="Description" density="compact" variant="outlined" prepend-inner-icon="mdi-text" />
            <v-alert v-if="editing && editingProgramCount > 1" type="info" variant="tonal" density="compact" class="mt-3">
              This environment is used by {{ editingProgramCount }} programs ({{ editing.Programs }}). Changes apply to all of them.
            </v-alert>
          </v-form>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="dialog = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="saving" @click="saveEnv">
            <v-icon start size="16">mdi-content-save</v-icon>{{ editing ? 'Update' : 'Create' }}
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="2500" location="bottom">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { showConfirm } from '../composables/useDialog.js'
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

const THREE_DX = '3DEXPERIENCE'
const platformOptions = [THREE_DX, 'MBSE', 'Teamcenter', 'SAP PLM']
const isThreeDx = p => String(p || '').toUpperCase() === THREE_DX

const loading = ref(false)
const saving = ref(false)
const reloading = ref(false)
const environments = ref([])
const programs = ref([])
const programId = ref('')
const filesDir = ref('')
const dialog = ref(false)
const editing = ref(null)
const formRef = ref(null)
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const programName = computed(() => programs.value.find(p => String(p.Id) === String(programId.value))?.Name || '')
const fileName = computed(() => (programName.value || 'Program').trim().replace(/[^A-Za-z0-9-]+/g, '_').replace(/^_+|_+$/g, '') + '_Environment.properties')
const editingProgramCount = computed(() => editing.value?.Programs ? editing.value.Programs.split(',').length : 0)
function otherPrograms (env) {
  return (env.Programs || '').split(',').map(s => s.trim()).filter(n => n && n !== programName.value).join(', ')
}

// Search, filters and pagination
const search = ref('')
const statusFilter = ref('All')
const platformFilter = ref('All')
const page = ref(1)
const pageSize = ref(10)
const platformItems = computed(() => ['All', ...new Set(environments.value.map(e => e.Platform).filter(Boolean))])
const filteredEnvs = computed(() => {
  const q = (search.value || '').trim().toLowerCase()
  return environments.value.filter(e => {
    if (statusFilter.value !== 'All' && e.Status !== statusFilter.value) return false
    if (platformFilter.value !== 'All' && e.Platform !== platformFilter.value) return false
    if (!q) return true
    return [e.ServerName, e.Platform, e.ServerUrl, e.PassportUrl, e.Description, e.Status]
      .some(v => String(v || '').toLowerCase().includes(q))
  })
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredEnvs.value.length / pageSize.value)))
const pagedEnvs = computed(() => filteredEnvs.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredEnvs.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredEnvs.value.length))
watch([search, statusFilter, platformFilter, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

const form = reactive({ programId: '', serverName: '', serverUrl: '', passportUrl: '', platform: THREE_DX, description: '' })
const urlRule = v => /^https?:\/\/\S+$/i.test((v || '').trim()) || 'Enter a URL starting with http:// or https://'

function notify (msg, color) { snackMsg.value = msg; snackColor.value = color || 'success'; snack.value = true }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }
function fmtDate (d) { if (!d) return '—'; try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true }) } catch { return d } }

async function loadPrograms () {
  try {
    const res = await authApi.get('/programs')
    programs.value = (res.data?.data || []).map(p => ({ Id: String(p.Id), Name: p.Name, Code: p.Code, Status: p.Status }))
  } catch { programs.value = [] }
  // Default: the program the sysadmin is working in
  const current = String(localStorage.getItem('programId') || '')
  programId.value = programs.value.some(p => p.Id.toLowerCase() === current.toLowerCase())
    ? programs.value.find(p => p.Id.toLowerCase() === current.toLowerCase()).Id
    : (programs.value[0]?.Id || '')
}

async function loadAll () {
  if (!programId.value) { environments.value = []; return }
  loading.value = true
  try {
    const res = await authApi.get('/plm-environments', { params: { programId: programId.value } })
    environments.value = res.data?.data || []
  } catch (e) { notify('Failed to load: ' + errMsg(e), 'error') }
  finally { loading.value = false }
}


function openCreate () {
  editing.value = null
  Object.assign(form, { programId: programId.value, serverName: '', serverUrl: '', passportUrl: '', platform: THREE_DX, description: '' })
  dialog.value = true
}

function openEdit (env) {
  editing.value = env
  Object.assign(form, { programId: programId.value, serverName: env.ServerName, serverUrl: env.ServerUrl || '', passportUrl: env.PassportUrl || '', platform: env.Platform || THREE_DX, description: env.Description || '' })
  dialog.value = true
}

async function saveEnv () {
  const { valid } = await formRef.value.validate()
  if (!valid) return
  saving.value = true
  // Passport URL only for 3DEXPERIENCE
  const body = { ...form, passportUrl: isThreeDx(form.platform) ? form.passportUrl.trim() : '', serverName: form.serverName.trim(), serverUrl: form.serverUrl.trim() }
  try {
    if (editing.value) {
      await authApi.put(`/plm-environments/${editing.value.Id}`, body)
      notify('Environment updated')
    } else {
      const res = await authApi.post('/plm-environments', body)
      notify(res.data?.message || 'Environment created')
      if (form.programId !== programId.value) programId.value = form.programId
    }
    dialog.value = false
    loadAll()
  } catch (e) { notify(errMsg(e) || 'Save failed', 'error') }
  finally { saving.value = false }
}

async function toggleStatus (env) {
  const newStatus = env.Status === 'Active' ? 'Inactive' : 'Active'
  const others = otherPrograms(env)
  if (newStatus === 'Inactive' && !(await showConfirm(`Set ${env.ServerName} Inactive? It will no longer be offered as a source on package creation${others ? ` in ${programName.value} and ${others}` : ''}. Existing package data is kept.`, { title: 'Set environment inactive', okText: 'Set Inactive' }))) return
  try {
    await authApi.put(`/plm-environments/${env.Id}/status`, { status: newStatus })
    notify(`${env.ServerName} set to ${newStatus}`)
    loadAll()
  } catch (e) { notify('Failed: ' + errMsg(e), 'error') }
}

async function unlink (env) {
  if (!(await showConfirm(`Remove ${env.ServerName} from ${programName.value}? Users of this program can no longer pick it. The environment and other programs are not changed; existing packages keep their sources.`, { title: 'Remove environment', okText: 'Remove' }))) return
  try {
    await authApi.delete(`/plm-environments/${env.Id}/programs/${programId.value}`)
    notify(`${env.ServerName} removed from ${programName.value}`, 'warning')
    loadAll()
  } catch (e) { notify('Failed: ' + errMsg(e), 'error') }
}

async function reloadFiles () {
  reloading.value = true
  try {
    const res = await authApi.post('/plm-environments/reload-files')
    notify(res.data?.message || 'Files reloaded')
    loadAll()
  } catch (e) { notify('Reload failed: ' + errMsg(e), 'error') }
  finally { reloading.value = false }
}

onMounted(async () => {
  await loadPrograms()
  try { filesDir.value = (await authApi.get('/plm-environments/files')).data?.data?.directory || '' } catch { /* optional */ }
  await loadAll()
})
</script>

<style scoped>
.plm-env-view { padding-bottom: 24px; }
.page-banner { border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; width: 100%; padding: 20px 28px; }
.banner-left { flex: 1 1 auto; min-width: 0; }
.banner-actions { margin-left: auto; flex: 0 0 auto; justify-content: flex-end; }
.banner-left { display: flex; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.7); }
.program-pick { min-width: 220px; max-width: 260px; }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.env-table-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.env-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.env-table thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 10px 12px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; white-space: nowrap; }
.env-table tbody td { padding: 10px 12px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
.env-table tbody tr:hover { background: #f0f6fb; }
.url-cell { font-size: 11px; max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.row-inactive { opacity: 0.55; }
.search-field { max-width: 380px; min-width: 260px; }
.platform-filter { max-width: 200px; min-width: 150px; }
.page-size { max-width: 90px; }
.status-btn { text-transform: none !important; font-weight: 600; font-size: 12px !important; min-width: 90px; letter-spacing: 0; }
</style>
