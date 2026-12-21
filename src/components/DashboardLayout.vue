<template>
  <v-app>

    <!-- ── Toolbar ── -->
    <v-app-bar elevation="0" height="56" style="background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%) !important">
      <v-app-bar-nav-icon color="white" @click="drawer = !drawer" />
      <v-app-bar-title class="text-white font-weight-bold">
        {{ currentTitle }}
      </v-app-bar-title>
      <!-- Selected program + switcher (only programs the user has access to) -->
      <div class="d-flex align-center mr-3" style="min-width:260px">
        <v-btn variant="text" color="white" size="small" class="mr-1" title="All my programs" @click="router.push('/programs')">
          <v-icon size="18">mdi-view-list</v-icon>
        </v-btn>
        <v-select
          :model-value="currentProgramId"
          :items="myPrograms"
          item-title="Name"
          item-value="Id"
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          bg-color="rgba(255,255,255,0.15)"
          theme="dark"
          base-color="white"
          :menu-props="{ contentClass: 'program-switch-menu' }"
          :list-props="{ theme: 'light', bgColor: 'white', color: 'primary', density: 'compact' }"
          class="program-switch"
          prepend-inner-icon="mdi-airplane"
          :loading="programsLoading"
          @update:model-value="switchProgram"
        />
      </div>
      <template #append>
        <!-- Security context chip hidden -->
        <!-- Home: dashboard of the selected program -->
        <v-btn icon color="white" class="home-btn" :class="{ 'home-active': activeNav === 'dashboard' }"
               :title="`Dashboard of ${currentProgramName || 'this program'}`" aria-label="Program dashboard"
               @click.stop="handleNavigate('dashboard')">
          <v-icon>mdi-home</v-icon>
        </v-btn>
        <v-btn icon color="white" title="Refresh" @click.stop="handleRefresh"><v-icon>mdi-refresh</v-icon></v-btn>

        <!-- User menu -->
        <v-menu location="bottom end" :close-on-content-click="true">
          <template #activator="{ props: menuProps }">
            <v-btn icon color="white" class="ml-1" v-bind="menuProps">
              <v-avatar size="32" color="accent">
                <span class="text-caption font-weight-bold text-white">
                  {{ userInitials }}
                </span>
              </v-avatar>
            </v-btn>
          </template>
          <v-card min-width="220" elevation="4">
            <v-list-item
              :title="settings.username || 'Not configured'"
              :subtitle="settings.email || settings.securityContext || 'No security context'"
              class="py-3"
            >
              <template #prepend>
                <v-avatar color="secondary" size="40">
                  <span class="text-body-2 font-weight-bold text-white">{{ userInitials }}</span>
                </v-avatar>
              </template>
            </v-list-item>
            <v-divider />
            <v-list density="compact" nav>
              <v-list-item
                prepend-icon="mdi-account-circle"
                title="Profile"
                @click="openProfile"
              />
              <v-list-item
                prepend-icon="mdi-logout"
                title="Logout"
                base-color="error"
                @click="logoutDialog = true"
              />
            </v-list>
          </v-card>
        </v-menu>
      </template>
    </v-app-bar>

    <!-- ── Sidebar ── -->
    <AppSidebar :drawer="drawer" :active-nav="activeNav" @navigate="handleNavigate" />

    <!-- ── Main ── -->
    <v-main class="app-main" :style="{ paddingLeft: drawer ? '260px' : '56px' }">
      <div v-show="activeNav !== 'cameoGraph' && activeNav !== 'cadViewer' && activeNav !== 'generate'" class="pt-4 px-4 pb-0">

        <v-alert
          v-if="!securityContext"
          type="warning"
          variant="tonal"
          class="mb-4"
          title="No Security Context"
          text="Please configure your 3DSpace URL and Security Context in Settings."
        >
          <template #append>
            <v-btn size="small" color="warning" variant="outlined" @click.stop="settingsDialog = true">
              Open Settings
            </v-btn>
          </template>
        </v-alert>

        <v-progress-linear v-if="globalLoading" indeterminate color="primary" class="mb-2" />

        <!-- Dashboard View -->
        <DashboardHome
          v-if="activeNav === 'dashboard'"
          :packages="dashPackageItems"
          :supplier-packages="dashSupplierItems"
          :exchanges="dashExchangeItems"
          :loading="dashLoading"
        />

        <!-- Packages View -->
        <PackagesView
          v-else-if="activeNav === 'packages'"
          ref="packagesViewRef"
          :items="packageItems"
          :loading="packagesLoading"
          @create="showCreatePackage = true"
          @open-detail="openPackageDetail"
          @revise="item => openPackageDetail(item, { revise: true })"
          @deleted="loadPackages"
        />

        <!-- Approvals View -->
        <div v-else-if="activeNav === 'approvals'" class="page-view">
          <div class="page-banner" style="background: linear-gradient(135deg, #2e7d32, #66bb6a)">
            <v-icon size="36" color="white" class="mb-2">mdi-check-decagram</v-icon>
            <div class="text-h5 font-weight-bold text-white">Approvals</div>
            <div class="text-body-2 text-white" style="opacity:0.8">Review and approve pending items</div>
          </div>
          <v-card rounded="xl" elevation="0" class="mt-5 pa-8 text-center" color="grey-lighten-4">
            <v-icon size="64" color="grey-lighten-1" class="mb-3">mdi-clipboard-check-outline</v-icon>
            <div class="text-h6 text-grey-darken-1 mb-2">Approvals view coming soon</div>
            <div class="text-body-2 text-grey">Track approval workflows and pending review items.</div>
          </v-card>
        </div>

        <!-- Exchange View -->
        <ExchangeView v-else-if="activeNav === 'exchange'" :key="'exch-' + refreshKey" />

        <!-- Supplier Inbox View -->
        <SupplierInboxView v-else-if="activeNav === 'supplierInbox'" :key="'sup-' + refreshKey" />

        <!-- Analytics View -->
        <AnalyticsView v-else-if="activeNav === 'analytics'" :key="'an-' + refreshKey" @open-package="id => openPackageDetail({ id })" />

        <!-- Exceptions queue (failed imports / exports, rejected SDDPs, SLA misses) -->
        <ExceptionsView v-else-if="activeNav === 'exceptions'" :key="'exc-' + refreshKey" />

        <!-- User Groups View -->
        <UserGroupsView v-else-if="activeNav === 'userGroups'" :key="'grp-' + refreshKey" />

        <!-- Admin RBAC View -->
        <div v-else-if="activeNav === 'vcpPrevillage'" :key="'admin-' + refreshKey">
          <!-- SysAdmin: show both tabs -->
          <div v-if="isSysAdminRole" class="admin-tabs mb-4">
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'permissions' }"
              @click="adminTab = 'permissions'"
            >
              <span class="mdi mdi-shield-lock tab-icon" />RBAC Permissions
            </button>
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'users' }"
              @click="adminTab = 'users'"
            >
              <span class="mdi mdi-account-group tab-icon" />User Management
            </button>
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'plmEnv' }"
              @click="adminTab = 'plmEnv'"
            >
              <span class="mdi mdi-server-network tab-icon" />{{ currentProgramName || 'Program' }} Environments
            </button>
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'programs' }"
              @click="adminTab = 'programs'"
            >
              <span class="mdi mdi-airplane tab-icon" />Boeing Programs
            </button>
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'cronJobs' }"
              @click="adminTab = 'cronJobs'"
            >
              <span class="mdi mdi-timer-cog-outline tab-icon" />Cron Jobs
            </button>
            <button
              class="admin-tab-btn"
              :class="{ active: adminTab === 'formOptions' }"
              @click="adminTab = 'formOptions'"
            >
              <span class="mdi mdi-form-dropdown tab-icon" />Form Options
            </button>
          </div>
          <!-- SysAdmin: show RBAC or Users based on tab -->
          <AdminRbacView v-if="isSysAdminRole && adminTab === 'permissions'" />
          <PLMEnvironmentView v-else-if="isSysAdminRole && adminTab === 'plmEnv'" />
          <ProgramsView v-else-if="isSysAdminRole && adminTab === 'programs'" />
          <CronJobsView v-else-if="isSysAdminRole && adminTab === 'cronJobs'" />
          <FormOptionsView v-else-if="isSysAdminRole && adminTab === 'formOptions'" />
          <!-- Admin or SysAdmin (users tab): show User Management directly -->
          <AdminUsersView v-else />
        </div>

      </div>

      <!-- MBSE / Cameo Graph View — full bleed, no padding, dark background -->
      <CameoGraphView v-if="activeNav === 'cameoGraph'" :key="'cameo-' + refreshKey" class="cameo-fullbleed" />

      <!-- CAD Viewer — full bleed, no padding, dark background -->
      <CadWorkspace v-if="activeNav === 'cadViewer'" :key="'cad-' + refreshKey" class="cameo-fullbleed" />

      <!-- Generate 3DXML/STEP — full bleed -->

    </v-main>

    <!-- Settings -->
    <v-dialog v-model="settingsDialog" max-width="500" persistent :z-index="3000">
      <v-card>
        <v-card-title class="bg-secondary text-white pa-4 d-flex align-center">
          <v-icon start>mdi-cog</v-icon> Settings
          <v-spacer />
          <v-btn icon size="small" variant="text" color="white" @click="settingsDialog = false"><v-icon>mdi-close</v-icon></v-btn>
        </v-card-title>
        <v-card-text class="pa-4">
          <v-text-field v-model="settings.spaceUrl" label="3DSpace URL" density="compact" class="mb-3" disabled />
          <v-text-field v-model="settings.securityContext" label="Security Context" density="compact" class="mb-3" disabled />
          <v-text-field :model-value="userRoleLabel" label="VCP User Role" density="compact" disabled prepend-inner-icon="mdi-shield-account" />
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="settingsDialog = false">Cancel</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Profile Dialog -->
    <v-dialog v-model="profileDialog" max-width="520" persistent :z-index="3000">
      <v-card rounded="lg">
        <v-card-title class="pa-4 d-flex align-center" style="background:linear-gradient(135deg,#003c5a,#005685);color:white">
          <v-icon class="mr-2" color="white">mdi-account-circle</v-icon>User Profile
          <v-spacer />
          <v-btn icon size="small" variant="text" color="white" @click="profileDialog = false"><v-icon>mdi-close</v-icon></v-btn>
        </v-card-title>
        <v-card-text class="pa-5">
          <v-progress-linear v-if="profileLoading" indeterminate color="primary" height="2" class="mb-3" />

          <div class="d-flex align-center ga-4 mb-5">
            <v-avatar size="56" color="primary">
              <span class="text-h6 font-weight-bold text-white">{{ userInitials }}</span>
            </v-avatar>
            <div>
              <div class="text-h6 font-weight-bold">{{ profile.firstName }} {{ profile.lastName }}</div>
              <div class="text-body-2 text-grey">{{ profile.email }}</div>
              <v-chip size="x-small" :color="roleChipColor(profile.role)" label class="mt-1 font-weight-bold text-capitalize">{{ profile.role }}</v-chip>
            </div>
          </div>

          <v-text-field v-model="profile.username" label="Username" density="compact" variant="outlined" class="mb-3" disabled prepend-inner-icon="mdi-account" />
          <v-text-field v-model="profile.email" label="Email" density="compact" variant="outlined" class="mb-3" disabled prepend-inner-icon="mdi-email" />
          <div class="d-flex ga-3 mb-3">
            <v-text-field v-model="profile.firstName" label="First Name" density="compact" variant="outlined" disabled prepend-inner-icon="mdi-account" />
            <v-text-field v-model="profile.lastName" label="Last Name" density="compact" variant="outlined" disabled prepend-inner-icon="mdi-account" />
          </div>
          <v-text-field :model-value="profileRoleLabel" label="VCP User Role" density="compact" variant="outlined" class="mb-3" disabled prepend-inner-icon="mdi-shield-account" />
          <v-text-field :model-value="profileLastLogin" label="Last Login" density="compact" variant="outlined" class="mb-3" disabled prepend-inner-icon="mdi-clock-outline" />

          <v-divider class="mb-4" />
          <div class="text-subtitle-2 font-weight-bold mb-3"><v-icon size="16" class="mr-1" color="primary">mdi-pencil</v-icon>Editable Information</div>

          <v-text-field v-model="profile.phone" label="Contact Number" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-phone" placeholder="Enter your phone number" />
          <v-text-field v-model="profile.address" label="Address" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-map-marker" placeholder="Enter your address" />
          <v-textarea v-model="profile.description" label="Description" density="compact" variant="outlined" rows="2" prepend-inner-icon="mdi-text" placeholder="Tell us about yourself" />
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="profileDialog = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="profileSaving" @click="saveProfile">
            <v-icon start size="16">mdi-content-save</v-icon>Save Profile
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Profile Updated Alert -->
    <v-snackbar v-model="profileSnack" color="success" timeout="3000" location="bottom">
      {{ profileSnackMsg }}
    </v-snackbar>

    <!-- Logout confirm -->
    <v-dialog v-model="logoutDialog" max-width="360" :z-index="3000">
      <v-card>
        <v-card-title class="pa-4 d-flex align-center">
          <v-icon color="error" class="mr-2">mdi-logout</v-icon>Confirm Logout
        </v-card-title>
        <v-card-text class="px-4 pb-2">
          This will clear your session settings. You will need to re-enter your credentials to use the app again.
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="logoutDialog = false">Cancel</v-btn>
          <v-btn color="error" variant="flat" @click="doLogout">Logout</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Create Package Dialog -->
    <CreatePackageDialog
      :dialog="showCreatePackage"
      :loading="createPkgLoading"
      @close="showCreatePackage = false"
      @submit="submitCreatePackage"
    />

    <!-- Generate 3DXML / STEP for a package content part (on the part's own 3DX env) -->
    <v-dialog v-model="generateDialog" fullscreen transition="dialog-bottom-transition">
      <v-card class="d-flex flex-column" style="height:100vh">
        <div class="d-flex align-center px-3" style="background:#003c5a;height:40px">
          <v-spacer />
          <v-btn icon size="small" variant="text" color="white" @click="generateDialog = false"><v-icon>mdi-close</v-icon></v-btn>
        </div>
        <GeneratePage
          v-if="generateDialog && generateTarget"
          :key="'gen-' + generateTarget.serverName + '-' + generateTarget.part.id"
          :server-name="generateTarget.serverName"
          :initial-part="generateTarget.part"
          :package-id="generateTarget.packageId"
          :preloaded-config="generateTarget.preloadedConfig"
          :credentials="genCredentials"
          style="flex:1;min-height:0"
        />
      </v-card>
    </v-dialog>

    <SearchProgressCard
      :model-value="genCard.show"
      :phase="genCard.phase"
      :platform="genCard.platform"
      :server="genCard.server"
      :steps="genCard.steps"
      :error="genCard.error"
      title="Connecting to 3DX"
      @submit="onGenCardSubmit"
      @cancel="onGenCardCancel"
    />

    <!-- Package Detail Dialog -->
    <PackageDetailDialog
      :dialog="showPackageDetail"
      :pkg="selectedPackage"
      :open-revision="openRevisionOnOpen"
      @close="showPackageDetail = false; openRevisionOnOpen = false"
      @state-changed="handleStateChanged"
      @compare="id => { showPackageDetail = false; compareBaseOnReturn = id; packagesViewRef?.openCompare(id) }"
      @generate-export="openGenerateExport"
    />

    <AppSnackbar :snackbar="snackbar" @close="snackbar.show = false" />

    <!-- Chat between users online in this program -->
    <ChatWidget />


    <!-- Welcome Dialog -->
    <v-dialog v-model="showWelcome" max-width="440" :z-index="3500">
      <v-card rounded="lg" class="text-center pa-6">
        <v-avatar size="64" color="primary" class="mb-4">
          <v-icon size="36" color="white">mdi-hand-wave</v-icon>
        </v-avatar>
        <div class="text-h5 font-weight-bold mb-2">Welcome back!</div>
        <div class="text-body-1 text-grey-darken-1 mb-1">{{ settings.username }}</div>
        <div class="text-body-2 text-grey mb-5">You are logged in to the Supplier Collaboration Dashboard.</div>
        <v-btn color="primary" variant="flat" size="large" rounded="lg" block @click="showWelcome = false">
          <v-icon start>mdi-arrow-right</v-icon>Go to Dashboard
        </v-btn>
      </v-card>
    </v-dialog>

    <!-- Session Expired Dialog -->
    <v-dialog v-model="sessionExpired" persistent max-width="400" :z-index="4000">
      <v-card rounded="lg" class="text-center pa-6">
        <v-avatar size="64" color="error" class="mb-4">
          <v-icon size="36" color="white">mdi-clock-alert-outline</v-icon>
        </v-avatar>
        <div class="text-h5 font-weight-bold mb-2">Session Expired</div>
        <div class="text-body-2 text-grey mb-5">
          Your session has expired due to inactivity. Please sign in again to continue.
        </div>
        <v-btn color="error" variant="flat" size="large" rounded="lg" block @click="handleSessionExpiredOk">
          <v-icon start>mdi-login</v-icon>OK — Sign In
        </v-btn>
      </v-card>
    </v-dialog>

  </v-app>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'

import AppSidebar          from './AppSidebar.vue'
import AppSnackbar         from './AppSnackbar.vue'
import ChatWidget          from './ChatWidget.vue'
import { chatGoOffline }   from '../composables/useChatPresence.js'
import DashboardHome       from './DashboardHome.vue'
import PackagesView        from './PackagesView.vue'
import ExchangeView        from './ExchangeView.vue'
import SupplierInboxView   from './SupplierInboxView.vue'
import CameoGraphView      from './CameoGraphView.vue'
import CadWorkspace        from './CadWorkspace.vue'
import GeneratePage        from './GeneratePage.vue'
import SearchProgressCard  from './SearchProgressCard.vue'
import AdminRbacView       from './AdminRbacView.vue'
import PLMEnvironmentView  from './PLMEnvironmentView.vue'
import ProgramsView        from './ProgramsView.vue'
import CronJobsView        from './CronJobsView.vue'
import FormOptionsView     from './FormOptionsView.vue'
import AdminUsersView      from './AdminUsersView.vue'
import UserGroupsView      from './UserGroupsView.vue'
import ExceptionsView      from './ExceptionsView.vue'
import AnalyticsView       from './AnalyticsView.vue'
import CreatePackageDialog from './CreatePackageDialog.vue'
import PackageDetailDialog from './PackageDetailDialog.vue'
import { useNotification } from '../composables/useNotification.js'
import { useSessionGuard } from '../composables/useSessionGuard.js'
import { authApi }         from '../composables/useAuthApi.js'
import { setCurrentProgram, clearCurrentProgram } from '../composables/useProgram.js'
import { startLiveUpdates, stopLiveUpdates, onLiveChange, LIVE_REFRESH_MS } from '../composables/useLiveUpdates.js'

const router = useRouter()

// ── Session expiry auto-logout ─────────────────────────────────────────
const { showIdleWarning, sessionExpired } = useSessionGuard()

// ── Welcome popup ──────────────────────────────────────────────────────
const showWelcome = ref(true)

const handleSessionExpiredOk = () => {
  sessionExpired.value = false
  forceLogout()
}

// ── State ──────────────────────────────────────────────────────────────
const drawer              = ref(true)
const activeNav           = ref('dashboard')
const currentNavRole      = computed(() => localStorage.getItem('userRole') || 'viewer')
const isSysAdminRole      = computed(() => currentNavRole.value === 'sysadmin')
const adminTab            = ref(localStorage.getItem('userRole') === 'sysadmin' ? 'permissions' : 'users')
const refreshKey          = ref(0)
const globalLoading       = ref(false)
const settingsDialog      = ref(false)
const profileDialog       = ref(false)
const profileLoading      = ref(false)
const profileSaving       = ref(false)
const profileSnack        = ref(false)
const profileSnackMsg     = ref('')
const profile             = reactive({
  username: '', email: '', firstName: '', lastName: '',
  role: '', lastLoginAt: '', phone: '', address: '', description: ''
})
const logoutDialog        = ref(false)
const dashPackageItems    = ref([])
const dashSupplierItems  = ref([])
const dashExchangeItems  = ref([])
const dashLoading         = ref(false)
const packageItems        = ref([])
const packagesLoading     = ref(false)
const showCreatePackage   = ref(false)
const createPkgLoading    = ref(false)
const showPackageDetail   = ref(false)
const selectedPackage     = ref(null)

const cleanSecCtx = (ctx) => (ctx || '').replace('ctx::', '')

const settings = reactive({
  spaceUrl:        localStorage.getItem('spaceUrl')        || '',
  securityContext: cleanSecCtx(localStorage.getItem('securityContext')),
  sessionId:       localStorage.getItem('sessionId')       || '',
  username:        localStorage.getItem('username')        || '',
  email:           localStorage.getItem('email')           || ''
})

const securityContext = computed(() => settings.securityContext)

const { snackbar, showSuccess, showError } = useNotification()

// ── Navigation ─────────────────────────────────────────────────────────
const navTitles = {
  dashboard:      'Supplier Collaboration Dashboard',
  packages:       'Packages',
  approvals:      'Approvals',
  exchange:       'Exchange',
  supplierInbox:  'Supplier Inbox',
  analytics:      'Analytics',
  userGroups:     'User Groups',
  exceptions:     'Exceptions',
  vcpPrevillage:  'App Privileges',
  cameoGraph:     'MBSE Data Model Graph',
  cadViewer:      'CAD Viewer & Compare',
  generate:       'Generate 3DXML / STEP'
}
const currentTitle = computed(() => navTitles[activeNav.value] || 'Supplier Collaboration Dashboard')

// Program (workspace) selected at login
const generateDialog = ref(false)
const generateTarget = ref(null)

// Steps card shown before the Generate form: Validating user, Authenticated, Server connected
const genCard = reactive({ show: false, phase: 'progress', platform: '3DX', server: '', steps: [], error: '' })
let genCardTimer = null
function genSetSteps () {
  genCard.steps = [
    { key: 'validate', label: 'Validating user on server', status: 'pending' },
    { key: 'authenticate', label: 'Authenticated on server', status: 'pending' },
    { key: 'search', label: 'Loading export settings from server', status: 'pending' }
  ]
}
function genMark (key, status) {
  const s = genCard.steps.find(x => x.key === key)
  if (s) s.status = status
}
function closeGenCard () {
  if (genCardTimer) { clearTimeout(genCardTimer); genCardTimer = null }
  genCard.show = false
}

// The user's own 3DX credentials for the open Generate dialog only (memory, cleared when the dialog closes)
const genCredentials = ref(null)
let genPayload = null
watch(generateDialog, (open) => { if (!open) genCredentials.value = null })

function openGenerateExport (payload) {
  const server = payload?.serverName || ''
  if (!server) { showError('No 3DX environment for this item.'); return }
  genPayload = payload
  genCard.platform = '3DX'
  genCard.server = server
  genCard.error = ''
  genSetSteps()
  genCard.phase = 'credentials'
  genCard.show = true
}
function onGenCardCancel () { closeGenCard(); genPayload = null }
function onGenCardSubmit (creds) { return connectGenerate(genPayload, creds) }

async function connectGenerate (payload, creds) {
  if (!payload) return
  const server = payload.serverName
  genCard.phase = 'progress'
  genCard.error = ''
  genSetSteps()
  genMark('validate', 'active')
  const t1 = setTimeout(() => { genMark('validate', 'done'); genMark('authenticate', 'active') }, 600)
  const t2 = setTimeout(() => {
    if (genCard.steps[1].status === 'active') { genMark('authenticate', 'done'); genMark('search', 'active') }
  }, 1800)
  try {
    // One authenticated call: the backend checks the server, signs in as this user, reads the export settings, logs out
    const res = await authApi.post('/plm/jbdta-get', {
      serverName: server,
      path: '/resources/boejbdtaservices/digitalDataPackageExtractor/getAutomationFrameworkConfigServerProperties',
      queryParams: {},
      username: creds?.username, password: creds?.password
    })
    clearTimeout(t1); clearTimeout(t2)
    genCard.steps.forEach(s => { s.status = 'done' })
    genCredentials.value = creds ? { username: creds.username, password: creds.password } : null
    generateTarget.value = { ...payload, preloadedConfig: res.data }
    genCardTimer = setTimeout(() => { closeGenCard(); generateDialog.value = true }, 700)
  } catch (e) {
    clearTimeout(t1); clearTimeout(t2)
    const stage = e.response ? (e.response.data?.stage || 'search') : 'validate'
    const order = ['validate', 'authenticate', 'search']
    const failAt = Math.max(0, order.indexOf(stage))
    genCard.steps.forEach((s, i) => { s.status = i < failAt ? 'done' : (i === failAt ? 'error' : 'pending') })
    genCard.error = e.response?.data?.error || e.message || 'Could not connect to the 3DX server.'
    genCardTimer = setTimeout(closeGenCard, 4000)
  }
}

// ── Program switcher ──
const currentProgramId = ref(localStorage.getItem('programId') || '')
// Name of the selected program (home button tooltip)
const currentProgramName = computed(() =>
  myPrograms.value.find(p => String(p.Id) === String(currentProgramId.value))?.Name || localStorage.getItem('programName') || '')
const myPrograms = ref([])
const programsLoading = ref(false)

async function loadMyPrograms () {
  programsLoading.value = true
  try {
    const res = await authApi.get('/programs/mine')
    myPrograms.value = res.data?.data || []
    // Current program no longer accessible (inactivated / removed) → back to Programs page
    if (currentProgramId.value && !myPrograms.value.some(p => p.Id === currentProgramId.value)) {
      clearCurrentProgram()
      router.push('/programs')
    }
  } catch { myPrograms.value = [] }
  finally { programsLoading.value = false }
}

function switchProgram (id) {
  const p = myPrograms.value.find(x => x.Id === id)
  if (!p || id === currentProgramId.value) return
  setCurrentProgram(p)
  currentProgramId.value = id
  // Re-subscribe live updates to the new program
  stopLiveUpdates()
  startLiveUpdates()
  // Reload everything for the new program (DDP / SDDP / Exchange)
  selectedPackage.value = null
  showPackageDetail.value = false
  handleRefresh()
  if (activeNav.value !== 'dashboard') loadDashboardData()
}

const handleNavigate = (id) => {
  activeNav.value = id
  refreshKey.value++
  if (id === 'dashboard') loadDashboardData()
  else if (id === 'packages') loadPackages()
}

const handleRefresh = () => {
  refreshKey.value++
  if (activeNav.value === 'dashboard') loadDashboardData()
  else if (activeNav.value === 'packages') loadPackages()
}

// ── Normalize 3DSpace items ────────────────────────────────────────────
const normalizeItem = (raw) => {
  const item = {}
  for (const [k, v] of Object.entries(raw)) {
    const attrMatch = k.match(/^attribute\[(.+)]$/)
    if (attrMatch) {
      item[attrMatch[1]] = v
    } else if (k.startsWith('from[') && k.includes('.to.id')) {
      item.refDocId = v
    } else {
      item[k] = v
    }
  }
  if (item.Title && !item.tree) item.tree = item.Title
  if (item['PLMEntity.V_Name'] && !item.tree) item.tree = item['PLMEntity.V_Name']

  if (item['Is Content Released'] !== undefined) {
    item['Is Content Released'] = item['Is Content Released'].toUpperCase() === 'TRUE' ? 'Yes' : 'No'
  }
  if (item.containsIPData !== undefined) {
    item.containsIPData = item.containsIPData.toUpperCase() === 'TRUE' ? 'Yes' : 'No'
  }
  if (Array.isArray(item['Export Formats'])) {
    item['Export Formats'] = item['Export Formats'].join(', ')
  }

  const exStat = item['BOE_TDPDDPExchangedStatus']
  if (exStat && exStat.includes('|')) {
    const p = exStat.split('|')
    item.ddpFileName            = p[0] || ''
    item.sentBy                 = (p[1] || '').split('_')[0]
    const rawDate = p[2] || ''
    try {
      const d = new Date(rawDate)
      item.sentDate = isNaN(d) ? rawDate : d.toLocaleString('en-US', { year:'numeric', month:'short', day:'numeric', hour:'numeric', minute:'2-digit', second:'2-digit', hour12:true })
    } catch { item.sentDate = rawDate }
    item.sentToMFTS             = p[3] === 'Yes' ? 'Yes' : 'No'
    item.sentToSupplier         = p[4] === 'Yes' ? 'Yes' : 'No'
    item.receivedBySupplier     = p[5] === 'Yes' ? 'Yes' : 'No'
    item.failedtoReceivebySupplier = p[6] === 'Yes' ? 'Yes' : 'No'
  }
  return item
}
const normalizeItems = (arr) => Array.isArray(arr) ? arr.map(normalizeItem) : []

// ── API helpers ────────────────────────────────────────────────────────
const apiGet = (path, params = {}) =>
  axios.post('/api/proxy/get', {
    sessionId: settings.sessionId,
    serverUrl: settings.spaceUrl,
    path,
    headers: { SecurityContext: settings.securityContext },
    queryParams: Object.fromEntries(
      Object.entries(params).map(([k, v]) => [k, String(v)])
    )
  })

// ── Session expiry detection ───────────────────────────────────────────
const isSessionExpiredResponse = (data) => {
  if (!data) return false
  const msg = typeof data === 'string' ? data : (data.error || data.message || '')
  const lower = (msg || '').toLowerCase()
  return lower.includes('session expired') || lower.includes('please login again')
}

axios.interceptors.response.use(
  res => {
    if (settings.sessionId && isSessionExpiredResponse(res.data)) {
      showError('3DX session expired. Redirecting to login...')
      forceLogout()
      return Promise.reject(new Error('Session expired'))
    }
    return res
  },
  err => {
    if (err.response?.status === 401 && settings.sessionId) {
      if (isSessionExpiredResponse(err.response?.data)) {
        showError('Session expired. Redirecting to login...')
        forceLogout()
      }
    }
    return Promise.reject(err)
  }
)

// ── Dashboard loader ───────────────────────────────────────────────────
const loadDashboardData = async (quiet = false) => {
  if (quiet && dashLoading.value) return
  if (!quiet) dashLoading.value = true
  try {
    const [pkgRes, supRes, exchRes] = await Promise.allSettled([
      authApi.get('/packages'),
      authApi.get('/supplier-packages'),
      authApi.get('/exchange')
    ])
    // Quiet refresh keeps the current figures when a call fails
    if (!quiet || pkgRes.status === 'fulfilled') dashPackageItems.value = pkgRes.status === 'fulfilled' ? (pkgRes.value.data?.data || []) : []
    if (!quiet || supRes.status === 'fulfilled') dashSupplierItems.value = supRes.status === 'fulfilled' ? (supRes.value.data?.data || []) : []
    if (!quiet || exchRes.status === 'fulfilled') dashExchangeItems.value = exchRes.status === 'fulfilled' ? (exchRes.value.data?.data || []) : []
  } catch (e) {
    if (!quiet) showError(`Dashboard load failed: ${e.message}`)
  } finally {
    if (!quiet) dashLoading.value = false
  }
}

// Dashboard also refreshes every 15 s while it is open and the tab is visible (no loading bar)
let dashTimer = null
onMounted(() => {
  dashTimer = setInterval(() => {
    if (!document.hidden && activeNav.value === 'dashboard') loadDashboardData(true)
  }, LIVE_REFRESH_MS)
})
onUnmounted(() => clearInterval(dashTimer))

// ── Live updates (SSE + polling fallback) ──
// Dashboard counts/charts and the Packages list reload when data changes in this program
onLiveChange(['packages', 'suppliers', 'exchange', 'approvals'], () => {
  if (activeNav.value === 'dashboard') loadDashboardData(true)
  else if (activeNav.value === 'packages') loadPackages()
})
// Program list changes (e.g. program inactivated, user removed from its group)
onLiveChange(['programs'], () => loadMyPrograms())

onMounted(() => {
  startLiveUpdates()
  loadMyPrograms()
  loadDashboardData()
  openDeepLink()
})

// Link from the purge email: /dashboard?admin=programs&purge=<requestId>
// Opens VCP App Privileges > Boeing Programs; ProgramsView then highlights the request.
function openDeepLink () {
  const q = router.currentRoute.value.query || {}
  const tab = String(q.admin || '')
  if (!tab || !isSysAdminRole.value) return
  if (['permissions', 'users', 'plmEnv', 'programs', 'cronJobs', 'formOptions'].includes(tab)) {
    activeNav.value = 'vcpPrevillage'
    adminTab.value = tab
    if (q.purge) sessionStorage.setItem('vcpOpenPurge', String(q.purge))
  }
  router.replace({ path: '/dashboard' })   // drop the query so a reload does not repeat it
}

// ── Packages loader (from local DB) ────────────────────────────────────
const loadPackages = async () => {
  packagesLoading.value = true
  try {
    const res = await authApi.get('/packages')
    // Map DB fields to what PackagesView expects
    packageItems.value = (res.data?.data || []).map(p => ({
      id:             p.Id,
      name:           p.Name,
      Title:          p.Title,
      tree:           p.Title,
      description:    p.Description,
      revision:       p.Revision,
      stateDisplay:   p.Status === 'Draft' ? 'In Draft' : p.Status,
      current:        p.Status,
      state:          p.Status,
      owner:          p.OwnerFullName || p.Owner || p.CreatedByUsername || '',
      organization:   p.ReceivingOrg,
      'Export Formats': p.TargetFormats,
      'Package Level': p.PackageLevel,
      'Is Content Released': p.IsReleased ? 'Yes' : 'No',
      modified:       p.UpdatedAt,
      originated:     p.CreatedAt,
      collabspace:    p.FilterByOrg,
      fileCount:      p.FileCount || 0,
      createdBy:      p.CreatedBy || null,
      revisionOfName:   p.RevisionOfName || '',
      nextRevisionName: p.NextRevisionName || ''
    }))
  } catch (e) {
    showError(`Failed to load packages: ${e.message}`)
  } finally {
    packagesLoading.value = false
  }
}

// ── Create Package (saves to local DB) ─────────────────────────────────
const packagesViewRef = ref(null)
const compareBaseOnReturn = ref('')
const openRevisionOnOpen = ref(false)
const openPackageDetail = async (item, opts = {}) => {
  // "Revise" on a list row opens the package and goes straight to the revision dialog
  openRevisionOnOpen.value = !!opts.revise
  // Fetch fresh data from DB before opening
  try {
    const res = await authApi.get(`/packages/${item.id}`)
    const p = res.data?.data
    if (p) {
      selectedPackage.value = {
        ...item,
        id: p.Id,
        name: p.Name,
        title: p.Title || item.title,
        Title: p.Title,
        description: p.Description,
        revision: p.Revision,
        stateDisplay: p.Status,
        current: p.Status,
        state: p.Status,
        statusLabel: p.Status,
        owner: p.OwnerFullName || p.Owner || item.owner,
        ownerName: p.OwnerFullName || p.Owner || item.ownerName,
        receiver: p.ReceivingOrg || item.receiver,
        consumingApp: p.ConsumingApp,
        filterByOrg: p.FilterByOrg,
        packageLevel: p.PackageLevel,
        'Package Level': p.PackageLevel,
        'Export Formats': p.TargetFormats,
        format: p.TargetFormats || item.format || '-',
        createdDate: formatDateHelper(p.CreatedAt),
        modifiedDate: formatDateHelper(p.UpdatedAt),
        originated: p.CreatedAt,
        modified: p.UpdatedAt,
        createdBy: p.CreatedBy || item.createdBy || null,
        sourceType: p.SourceType || 'Single',
        contentMode: p.ContentMode || 'Automatic',
        sources: p.Sources || '',
        linkedEnvironments: Array.isArray(p.LinkedEnvironments) ? p.LinkedEnvironments : [],
        plmServerName: p.PLMServerName || item.PLMServerName || item.plmServerName || '',
        revisionOfName: p.RevisionOfName || '',
        nextRevisionName: p.NextRevisionName || ''
      }
    } else {
      selectedPackage.value = item
    }
  } catch {
    selectedPackage.value = item
  }
  showPackageDetail.value = true
}

function formatDateHelper (d) {
  if (!d) return '-'
  try { return new Date(d).toLocaleString('en-US', { year:'numeric', month:'short', day:'numeric', hour:'numeric', minute:'2-digit', hour12:true }) } catch { return d }
}

const handleStateChanged = () => {
  // Promote/demote/route/task changes: reload packages list (DDP + SDDP), dashboard counts and other views
  loadPackages()
  handleRefresh()
}

const submitCreatePackage = async (payload) => {
  createPkgLoading.value = true
  try {
    const pkgData = payload.data[0]
    const token = localStorage.getItem('authToken')

    const res = await authApi.post('/packages', {
      title:            pkgData.Title,
      description:      pkgData.description || '',
      disclaimer:       pkgData.TDP_Disclaimer || '',
      filterByOrg:      pkgData.BOE_TDPFilterByParts,
      receivingOrg:     pkgData.BOE_TDPReceivingOrganizationName,
      consumingApp:     Array.isArray(pkgData.BOE_TDPConsumingApplication) ? pkgData.BOE_TDPConsumingApplication.join(',') : (pkgData.BOE_TDPConsumingApplication || ''),
      packageLevel:     pkgData.TDP_PackageLevel || '',
      elementsRequired: Array.isArray(pkgData.TDP_Elements_Required) ? pkgData.TDP_Elements_Required.join(',') : (pkgData.TDP_Elements_Required || ''),
      targetFormats:    Array.isArray(pkgData.TDP_ExportFormats) ? pkgData.TDP_ExportFormats.join(',') : (pkgData.TDP_ExportFormats || ''),
      isReleased:       pkgData.TDP_IsContentReleased === 'true',
      plmServerName:    pkgData.plmServerName || localStorage.getItem('plmServerName') || '',
      sourceType:       pkgData.sourceType || 'Single',
      contentMode:      pkgData.contentMode || 'Automatic',
      sources:          pkgData.sources || '',
      assigneeUserId:       pkgData.assigneeUserId || null,
      assigneeGroupId:      pkgData.assigneeGroupId || null,
      assigneeInstructions: pkgData.assigneeInstructions || null
    }, {
      headers: { Authorization: `Bearer ${token}` }
    })

    const created = res.data?.data
    showSuccess(`${created?.Name || 'Package'} created successfully.`)
    showCreatePackage.value = false
    await loadPackages()

    // Auto-open the newly created package detail dialog
    if (created?.Id) {
      await openPackageDetail({ id: created.Id, name: created.Name, title: created.Title || pkgData.Title })
    }
  } catch (e) {
    const msg = e.response?.data?.error || e.message
    showError(`Create package failed: ${msg}`)
  } finally {
    createPkgLoading.value = false
  }
}

// ── Logout ─────────────────────────────────────────────────────────────
let _forceLogoutInProgress = false

const forceLogout = (skipBackendLogout = false) => {
  if (_forceLogoutInProgress) return
  _forceLogoutInProgress = true
  chatGoOffline() // before the token is cleared below, so other users see this user offline at once
  stopLiveUpdates()
  const sid = settings.sessionId
  localStorage.removeItem('spaceUrl')
  localStorage.removeItem('securityContext')
  localStorage.removeItem('sessionId')
  localStorage.removeItem('username')
  localStorage.removeItem('email')
  localStorage.removeItem('authToken')
  localStorage.removeItem('userRole')
  clearCurrentProgram()
  settings.spaceUrl        = ''
  settings.securityContext = ''
  settings.sessionId       = ''
  settings.username        = ''
  settings.email           = ''
  logoutDialog.value       = false
  _forceLogoutInProgress   = false
  if (!skipBackendLogout && sid) {
    axios.post('/api/auth/logout', { sessionId: sid }).catch(() => {})
  }
  router.push('/login')
}

const doLogout = async () => {
  const sid = settings.sessionId
  forceLogout(true)
  try {
    if (sid) await axios.post('/api/auth/logout', { sessionId: sid })
  } catch { /* ignore */ }
}

// ── Profile ────────────────────────────────────────────────────────────
async function openProfile () {
  profileDialog.value = true
  profileLoading.value = true
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get('/me', { headers: { Authorization: `Bearer ${token}` } })
    const u = res.data?.user
    if (u) {
      profile.username = u.username || ''
      profile.email = u.email || ''
      profile.firstName = u.firstName || ''
      profile.lastName = u.lastName || ''
      profile.role = u.role || ''
      profile.lastLoginAt = u.lastLoginAt || ''
      profile.phone = u.phone || ''
      profile.address = u.address || ''
      profile.description = u.description || ''
    }
  } catch (e) {
    console.error('[profile] load error:', e.message)
  } finally {
    profileLoading.value = false
  }
}

async function saveProfile () {
  profileSaving.value = true
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put('/me/profile', {
      phone: profile.phone,
      address: profile.address,
      description: profile.description
    }, { headers: { Authorization: `Bearer ${token}` } })
    profileSnackMsg.value = 'User Profile updated successfully!'
    profileSnack.value = true
    profileDialog.value = false
  } catch (e) {
    profileSnackMsg.value = 'Failed to update profile: ' + (e.response?.data?.error || e.message)
    profileSnack.value = true
  } finally {
    profileSaving.value = false
  }
}

const profileRoleLabel = computed(() => {
  const map = { sysadmin: 'System Admin', admin: 'Admin', creator: 'Creator', leader: 'Leader', viewer: 'Viewer' }
  return map[profile.role] || profile.role || '-'
})

const profileLastLogin = computed(() => {
  if (!profile.lastLoginAt) return '-'
  try { return new Date(profile.lastLoginAt).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true }) } catch { return profile.lastLoginAt }
})

function roleChipColor (role) {
  return { sysadmin: '#1565c0', admin: '#1565c0', creator: '#2e7d32', leader: '#f57c00', viewer: '#757575' }[role] || '#757575'
}

// ── User role label ────────────────────────────────────────────────────
const userRoleLabel = computed(() => {
  const role = localStorage.getItem('userRole') || 'viewer'
  const map = { sysadmin: 'System Admin', admin: 'Admin', creator: 'Creator', leader: 'Leader', viewer: 'Viewer' }
  return map[role] || role.charAt(0).toUpperCase() + role.slice(1)
})

// ── User initials ──────────────────────────────────────────────────────
const userInitials = computed(() => {
  const name = settings.username || ''
  if (name) {
    const parts = name.split(/[\s._-]+/)
    return parts.slice(0, 2).map(p => p[0]?.toUpperCase() || '').join('') || 'U'
  }
  const ctx = settings.securityContext || ''
  const ctxParts = ctx.split('.')
  return ctxParts.slice(0, 2).map(p => p[0]?.toUpperCase() || '').join('') || 'U'
})
</script>

<style>
/* Home button in the toolbar: lighter background while the dashboard is shown */
.home-btn { transition: background-color .2s; }
.home-btn:hover { background-color: rgba(255,255,255,.18) !important; }
.home-btn.home-active { background-color: rgba(255,255,255,.22) !important; }
.app-main {
  transition: padding-left 0.3s ease !important;
  background: linear-gradient(180deg, #e8f0f8 0%, #f0f4f8 30%, #f5f5f5 100%) !important;
}
.app-main:has(.cameo-fullbleed) {
  background: #f0f4f8 !important;
}
.cameo-fullbleed {
  background: #f0f4f8;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  min-height: calc(100vh - 64px);
  overflow: hidden;
}
.app-main > .v-main__wrap {
  padding: 0 !important;
  position: relative;
}
.page-view {
  padding-bottom: 24px;
}
.page-banner {
  border-radius: 8px;
  padding: 8px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  position: relative;
  overflow: hidden;
}
.page-banner::before {
  content: '';
  position: absolute;
  top: -40%;
  right: -10%;
  width: 250px;
  height: 200px;
  background: radial-gradient(circle, rgba(255,255,255,0.08) 0%, transparent 70%);
  border-radius: 50%;
}
/* Admin sub-tabs */
.admin-tabs {
  display: flex;
  gap: 4px;
  background: rgba(0,60,90,.08);
  border-radius: 10px;
  padding: 4px;
  width: fit-content;
}
.admin-tab-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 20px;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: all .15s;
  background: transparent;
  color: #888;
  white-space: nowrap;
}
.admin-tab-btn:hover {
  background: rgba(0,60,90,.06);
  color: #555;
}
.admin-tab-btn.active {
  background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%);
  color: white;
  box-shadow: 0 2px 8px rgba(0,86,133,.25);
}
.tab-icon {
  font-size: 16px;
}
/* Program switcher in the app bar (white text on the dark gradient; list menu stays light) */
.program-switch :deep(.v-field__input),
.program-switch :deep(.v-select__selection-text) { color: #fff !important; }
.program-switch { max-width: 240px; }
/* Dropdown list (teleported to body, so global selector): white menu, Boeing blue text */
:global(.program-switch-menu .v-list) { background: #fff !important; padding: 4px 0 !important; }
:global(.program-switch-menu .v-list-item) { color: #003c5a !important; min-height: 36px !important; }
:global(.program-switch-menu .v-list-item-title) { color: #003c5a !important; font-size: 13px; }
:global(.program-switch-menu .v-list-item--active) { background: #e3f2fd !important; }
:global(.program-switch-menu .v-list-item--active .v-list-item-title) { color: #005685 !important; font-weight: 700; }
:global(.program-switch-menu .v-list-item--active > .v-list-item__overlay) { opacity: 0 !important; }
:global(.program-switch-menu .v-list-item:hover) { background: #f0f6fb !important; }
.program-switch :deep(.v-field) { color: #fff !important; border-radius: 8px; }
.program-switch :deep(.v-field__input),
.program-switch :deep(.v-select__selection),
.program-switch :deep(.v-select__selection-text),
.program-switch :deep(.v-field__prepend-inner .v-icon),
.program-switch :deep(.v-field__append-inner .v-icon) { color: #fff !important; opacity: 1 !important; font-size: 13px; }
</style>
