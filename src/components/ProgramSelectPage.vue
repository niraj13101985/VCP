<template>
  <v-app>
    <v-app-bar elevation="0" height="56" style="background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%) !important">
      <v-icon color="white" class="ml-4 mr-2">mdi-airplane</v-icon>
      <v-app-bar-title class="text-white font-weight-bold">Supplier Collaboration — Programs</v-app-bar-title>
      <template #append>
        <span class="text-white text-body-2 mr-3">{{ userName }}</span>
        <v-btn variant="text" color="white" prepend-icon="mdi-logout" @click="logout">Logout</v-btn>
      </template>
    </v-app-bar>

    <v-main class="prog-main">
      <div class="prog-wrap">
        <div class="page-banner mb-4">
          <div class="banner-content">
            <div class="banner-left">
              <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-airplane</v-icon></div>
              <div>
                <div class="banner-title">Select a Program</div>
                <div class="banner-sub">{{ programs.length }} program{{ programs.length !== 1 ? 's' : '' }} available to you · click a program name to open its dashboard</div>
              </div>
            </div>
          </div>
        </div>

        <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />
        <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mb-3">{{ error }}</v-alert>

        <!-- Search / filter -->
        <div class="d-flex align-center flex-wrap ga-3 mb-3">
          <v-text-field
            v-model="search" placeholder="Search program, code, user group, description"
            prepend-inner-icon="mdi-magnify" density="compact" variant="outlined" hide-details clearable
            bg-color="white" class="search-field"
          />
          <v-btn-toggle v-model="defaultFilter" mandatory density="compact" color="primary" variant="outlined" divided bg-color="white">
            <v-btn value="All" size="small">All</v-btn>
            <v-btn value="WithData" size="small">With DDP/SDDP</v-btn>
            <v-btn value="Empty" size="small">Empty</v-btn>
          </v-btn-toggle>
          <v-spacer />
          <span class="text-caption text-grey-darken-1">{{ filteredPrograms.length }} of {{ programs.length }} programs</span>
        </div>

        <div class="tbl-wrap">
          <table class="tbl">
            <thead>
              <tr><th>Program</th><th>Code</th><th>User Group</th><th>Description</th><th>Status</th><th>DDPs</th><th>SDDPs</th><th>Last Activity</th></tr>
            </thead>
            <tbody>
              <tr v-if="!loading && !programs.length">
                <td colspan="8" class="text-center pa-6 text-grey">You don't have access to any active program. Please ask a system administrator to add you to a program user group.</td>
              </tr>
              <tr v-else-if="!loading && !filteredPrograms.length">
                <td colspan="8" class="text-center pa-6 text-grey">No programs match the filter.</td>
              </tr>
              <tr v-for="p in pagedPrograms" :key="p.Id">
                <td>
                  <a href="#" class="prog-link" @click.prevent="openProgram(p)">{{ p.Name }}</a>
                  <v-chip v-if="p.IsDefault === 1 || p.IsDefault === true" size="x-small" color="primary" variant="tonal" class="ml-2" label>Default</v-chip>
                </td>
                <td>{{ p.Code }}</td>
                <td>
                  <a href="#" class="prog-link" @click.prevent="openGroup(p)">
                    {{ p.GroupName || (p.Name + '-User-Group') }} ({{ p.MemberCount || 0 }})
                  </a>
                </td>
                <td class="text-grey" style="max-width:300px">{{ p.Description || '—' }}</td>
                <td><v-chip size="small" color="success" variant="tonal" label><v-icon start size="14">mdi-check-circle</v-icon>{{ p.Status }}</v-chip></td>
                <td><v-chip size="small" variant="tonal" color="primary">{{ p.DDPCount || 0 }}</v-chip></td>
                <td><v-chip size="small" variant="tonal" color="teal">{{ p.SDDPCount || 0 }}</v-chip></td>
                <td style="font-size:12px;white-space:nowrap">{{ fmtDate(p.LastActivityAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <!-- Pagination -->
        <div v-if="filteredPrograms.length" class="d-flex align-center justify-end flex-wrap ga-3 mt-3">
          <span class="text-caption text-grey-darken-1">Rows per page</span>
          <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details bg-color="white" class="page-size" />
          <span class="text-caption text-grey-darken-1">{{ pageFrom }}–{{ pageTo }} of {{ filteredPrograms.length }}</span>
          <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
        </div>
      </div>
    </v-main>

    <ProgramGroupDialog v-model="groupDialog" :program="groupProgram" @changed="loadPrograms" />
  </v-app>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { authApi } from '../composables/useAuthApi.js'
import { setCurrentProgram, clearCurrentProgram } from '../composables/useProgram.js'
import ProgramGroupDialog from './ProgramGroupDialog.vue'

const router = useRouter()
const programs = ref([])
const loading = ref(false)
const error = ref('')
const userName = localStorage.getItem('userFullName') || localStorage.getItem('username') || ''

// Search, filter, pagination
const search = ref('')
const defaultFilter = ref('All')
const page = ref(1)
const pageSize = ref(10)
const filteredPrograms = computed(() => {
  const q = (search.value || '').trim().toLowerCase()
  return programs.value.filter(p => {
    const hasData = (p.DDPCount || 0) + (p.SDDPCount || 0) > 0
    if (defaultFilter.value === 'WithData' && !hasData) return false
    if (defaultFilter.value === 'Empty' && hasData) return false
    if (!q) return true
    return [p.Name, p.Code, p.GroupName, p.Description]
      .some(v => String(v || '').toLowerCase().includes(q))
  })
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredPrograms.value.length / pageSize.value)))
const pagedPrograms = computed(() => filteredPrograms.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredPrograms.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredPrograms.value.length))
watch([search, defaultFilter, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

function fmtDate (d) {
  if (!d) return '—'
  try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) } catch { return d }
}

function openProgram (p) {
  setCurrentProgram(p)
  // Continue to the email link the user opened before signing in (only dashboard links are allowed)
  const after = sessionStorage.getItem('vcpAfterLogin')
  sessionStorage.removeItem('vcpAfterLogin')
  router.push(after && after.startsWith('/dashboard?') ? after : '/dashboard')
}

async function logout () {
  const sid = localStorage.getItem('sessionId')
  try { await authApi.post('/logout', { sessionId: sid }) } catch { /* ignore */ }
  ;['authToken', 'refreshToken', 'sessionId', 'username', 'userFullName', 'email', 'userRole', 'securityContext', 'loginUsername']
    .forEach(k => localStorage.removeItem(k))
  clearCurrentProgram()
  router.push('/login')
}

const groupDialog = ref(false)
const groupProgram = ref(null)
function openGroup (p) { groupProgram.value = p; groupDialog.value = true }

async function loadPrograms () {
  loading.value = true
  try {
    const res = await authApi.get('/programs/mine')
    programs.value = res.data?.data || []
  } catch (e) {
    error.value = 'Failed to load programs: ' + (e.response?.data?.message || e.message)
  } finally {
    loading.value = false
  }
}

onMounted(loadPrograms)
</script>

<style scoped>
.prog-main { background: #f0f4f8; min-height: 100vh; }
.prog-wrap { max-width: 1600px; width: 100%; margin: 0 auto; padding: 24px 32px; }
.search-field { max-width: 380px; min-width: 260px; }
.page-size { max-width: 90px; }
.page-banner { display: flex; border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; flex: 1; align-items: center; padding: 20px 28px; }
.banner-left { display: flex; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.75); }
.tbl-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 10px 12px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; white-space: nowrap; }
.tbl tbody td { padding: 14px 16px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
.tbl tbody tr:hover { background: #f0f6fb; }
.prog-link { color: #005685; font-weight: 700; text-decoration: underline; cursor: pointer; }
.prog-link:hover { color: #0288d1; }
</style>
