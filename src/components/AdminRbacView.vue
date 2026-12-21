<template>
  <div class="rbac-view">
    <div class="page-banner mb-4">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-shield-lock</v-icon></div>
          <div class="banner-text">
            <div class="banner-title">RBAC Permissions</div>
            <div class="banner-sub">Manage role-based access control</div>
          </div>
        </div>
        <div class="banner-actions">
          <v-btn v-if="!editMode" color="white" variant="flat" rounded="pill" size="large" class="action-btn" elevation="2" @click="enterEditMode">
            <v-icon start size="18">mdi-pencil</v-icon>Edit Permissions
          </v-btn>
          <template v-else>
            <v-btn color="white" variant="outlined" rounded="pill" size="large" class="action-btn mr-2" @click="cancelEdit">
              <v-icon start size="18">mdi-close</v-icon>Cancel
            </v-btn>
            <v-btn color="white" variant="flat" rounded="pill" size="large" class="action-btn save-btn" elevation="2" :loading="saving" @click="saveAll">
              <v-icon start size="18">mdi-content-save</v-icon>Save Changes
            </v-btn>
          </template>
        </div>
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-3" />

    <!-- DDP Permissions -->
    <div class="section-title mb-2"><v-icon size="18" color="primary" class="mr-2">mdi-package-variant</v-icon>Package (DDP) Permissions</div>
    <div class="perm-table mb-5">
      <div class="perm-row perm-header" :style="gridStyle">
        <div class="perm-col col-action">Action</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">{{ capitalize(r) }}</div>
      </div>
      <div v-for="p in ddpPerms" :key="p.key" class="perm-row" :style="gridStyle">
        <div class="perm-col col-action">{{ p.label }}</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">
          <v-icon v-if="!editMode" :color="hasRole(p.key, r) ? '#4caf50' : '#e0e0e0'" size="20">
            {{ hasRole(p.key, r) ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}
          </v-icon>
          <v-checkbox-btn
            v-else
            :model-value="hasRole(p.key, r)"
            :disabled="isCellDisabled(p.key, r)"
            color="success"
            density="compact"
            @update:model-value="v => toggleRole(p.key, r, v)"
          />
        </div>
      </div>
    </div>

    <!-- DDP Assignee Permissions: what the assignee (user / user group) of a DDP may do, in Draft and In Work only -->
    <div class="section-title mb-2"><v-icon size="18" color="primary" class="mr-2">mdi-account-arrow-right</v-icon>DDP Assignee Permissions (Draft and In Work only)</div>
    <div class="text-caption text-grey mb-2">The user or user group the owner assigns to a DDP. Only a System Admin can change these.</div>
    <div class="perm-table mb-5" :class="{ 'section-disabled': !isSysAdmin && editMode }">
      <div class="perm-row perm-header" :style="assigneeGridStyle">
        <div class="perm-col col-action">Action</div>
        <div class="perm-col col-role">Assignee</div>
      </div>
      <div v-for="p in assigneePerms" :key="p.key" class="perm-row" :style="assigneeGridStyle" :class="{ 'row-locked': !isSysAdmin && editMode }">
        <div class="perm-col col-action">{{ p.label }}</div>
        <div class="perm-col col-role">
          <v-icon v-if="!editMode" :color="hasRole(p.key, 'assignee') ? '#4caf50' : '#e0e0e0'" size="20">
            {{ hasRole(p.key, 'assignee') ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}
          </v-icon>
          <v-checkbox-btn
            v-else
            :model-value="hasRole(p.key, 'assignee')"
            :disabled="!isSysAdmin"
            color="success"
            density="compact"
            @update:model-value="v => toggleRole(p.key, 'assignee', v)"
          />
        </div>
      </div>
    </div>

    <!-- SDDP Permissions -->
    <div class="section-title mb-2"><v-icon size="18" color="primary" class="mr-2">mdi-inbox-arrow-down</v-icon>Supplier Package (SDDP) Permissions</div>
    <div class="perm-table">
      <div class="perm-row perm-header" :style="gridStyle">
        <div class="perm-col col-action">Action</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">{{ capitalize(r) }}</div>
      </div>
      <div v-for="p in sddpPerms" :key="p.key" class="perm-row" :style="gridStyle">
        <div class="perm-col col-action">{{ p.label }}</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">
          <v-icon v-if="!editMode" :color="hasRole(p.key, r) ? '#4caf50' : '#e0e0e0'" size="20">
            {{ hasRole(p.key, r) ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}
          </v-icon>
          <v-checkbox-btn
            v-else
            :model-value="hasRole(p.key, r)"
            :disabled="isCellDisabled(p.key, r)"
            color="success"
            density="compact"
            @update:model-value="v => toggleRole(p.key, r, v)"
          />
        </div>
      </div>
    </div>

    <!-- User Management Permissions -->
    <div class="section-title mb-2 mt-5"><v-icon size="18" color="primary" class="mr-2">mdi-account-cog</v-icon>User Management Permissions</div>
    <div class="perm-table" :class="{ 'section-disabled': !isSysAdmin && editMode }">
      <div class="perm-row perm-header" :style="gridStyle">
        <div class="perm-col col-action">Action</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">{{ capitalize(r) }}</div>
      </div>
      <div v-for="p in userPerms" :key="p.key" class="perm-row" :style="gridStyle" :class="{ 'row-locked': !isSysAdmin && editMode }">
        <div class="perm-col col-action">{{ p.label }}</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">
          <v-icon v-if="!editMode" :color="hasRole(p.key, r) ? '#4caf50' : '#e0e0e0'" size="20">
            {{ hasRole(p.key, r) ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}
          </v-icon>
          <v-checkbox-btn
            v-else
            :model-value="hasRole(p.key, r)"
            :disabled="isCellDisabled(p.key, r)"
            color="success"
            density="compact"
            @update:model-value="v => toggleRole(p.key, r, v)"
          />
        </div>
      </div>
      <div v-if="!isSysAdmin && editMode" class="locked-overlay">
        <v-icon size="16" color="#999" class="mr-1">mdi-lock</v-icon>
        <span>Only System Admin can modify user management permissions</span>
      </div>
    </div>

    <!-- User Groups Permissions -->
    <div class="section-title mb-2 mt-5"><v-icon size="18" color="primary" class="mr-2">mdi-account-multiple</v-icon>User Groups Permissions</div>
    <div class="perm-table" :class="{ 'section-disabled': !isSysAdmin && editMode }">
      <div class="perm-row perm-header" :style="gridStyle">
        <div class="perm-col col-action">Action</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">{{ capitalize(r) }}</div>
      </div>
      <div v-for="p in groupPerms" :key="p.key" class="perm-row" :style="gridStyle" :class="{ 'row-locked': !isSysAdmin && editMode }">
        <div class="perm-col col-action">{{ p.label }}</div>
        <div v-for="r in visibleRoles" :key="r" class="perm-col col-role">
          <v-icon v-if="!editMode" :color="hasRole(p.key, r) ? '#4caf50' : '#e0e0e0'" size="20">
            {{ hasRole(p.key, r) ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}
          </v-icon>
          <v-checkbox-btn
            v-else
            :model-value="hasRole(p.key, r)"
            :disabled="isCellDisabled(p.key, r)"
            color="success"
            density="compact"
            @update:model-value="v => toggleRole(p.key, r, v)"
          />
        </div>
      </div>
      <div v-if="!isSysAdmin && editMode" class="locked-overlay">
        <v-icon size="16" color="#999" class="mr-1">mdi-lock</v-icon>
        <span>Only System Admin can modify group permissions</span>
      </div>
    </div>

    <v-snackbar v-model="snack" :color="snackColor" timeout="2500" location="bottom">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { useRbac } from '../composables/useRbac.js'

const { reloadPermissions } = useRbac()
const loading = ref(false)
const saving = ref(false)
const editMode = ref(false)
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const currentRole = computed(() => localStorage.getItem('userRole') || 'viewer')
const isSysAdmin = computed(() => currentRole.value === 'sysadmin')

// Admin sees: admin, creator, leader, viewer (no sysadmin column)
// Sysadmin sees all 5 columns
const visibleRoles = computed(() => {
  if (isSysAdmin.value) return ['sysadmin', 'admin', 'creator', 'leader', 'viewer']
  return ['admin', 'creator', 'leader', 'viewer']
})

/**
 * Check if a cell should be disabled in edit mode.
 * Admin cannot edit: sysadmin column (hidden anyway), user.delete row, entire User Management section
 */
// Sysadmin never creates DDPs, SDDPs or user groups (also enforced by the backend)
const SYSADMIN_FORBIDDEN = new Set(['package.create', 'supplier.create', 'group.create'])

function isCellDisabled (permKey, role) {
  if (role === 'sysadmin' && SYSADMIN_FORBIDDEN.has(permKey)) return true
  if (isSysAdmin.value) return false // sysadmin can edit everything
  // Admin restrictions:
  if (role === 'sysadmin') return true
  if (permKey === 'user.delete') return true
  if (permKey.startsWith('user.')) return true
  return false
}

// Default permissions fallback
const DEFAULT_PERMS = {
  'package.view':            ['admin','sysadmin','creator','leader','viewer'],
  'package.create':          ['admin','sysadmin','creator'],
  'package.edit':            ['admin','sysadmin','creator'],
  'package.edit.any':        ['admin','sysadmin'],
  'package.delete':          ['admin','sysadmin','creator','leader'],
  'package.upload':          ['admin','sysadmin','creator'],
  'package.contents':        ['admin','sysadmin','creator'],
  'package.promote':         ['admin','sysadmin','creator'],
  'package.demote':          ['admin','sysadmin','leader'],
  'package.demote.released': ['admin','sysadmin'],
  'package.obsolete':        ['admin','sysadmin'],
  'package.revise':          ['admin','sysadmin','creator','leader'],
  'package.compare':         ['admin','sysadmin','creator','leader','viewer'],
  'route.create':            ['admin','sysadmin','creator','leader'],
  'route.approve':           ['admin','sysadmin','leader'],
  'route.cancel':            ['admin','sysadmin','leader'],
  'supplier.view':           ['admin','sysadmin','creator','leader','viewer'],
  'supplier.create':         ['admin','sysadmin','creator'],
  'supplier.edit':           ['admin','sysadmin','creator'],
  'supplier.edit.review':    ['admin','sysadmin','creator','leader'],
  'supplier.upload':         ['admin','sysadmin','creator'],
  'supplier.download':       ['admin','sysadmin','creator','leader','viewer'],
  'supplier.review':         ['admin','sysadmin','leader'],
  'supplier.import':         ['admin','sysadmin','creator','leader'],
  'supplier.compare':        ['admin','sysadmin','creator','leader','viewer'],
  'supplier.delete':         ['admin','sysadmin','creator'],
  'user.view':               ['admin','sysadmin'],
  'user.edit.role':          ['admin','sysadmin'],
  'user.edit.status':        ['admin','sysadmin'],
  'user.delete':             ['sysadmin'],
  'user.manage.rbac':        ['admin','sysadmin'],
  'group.view':              ['admin','sysadmin','creator','leader'],
  'group.create':            ['admin','sysadmin','creator','leader'],
  'group.edit':              ['admin','sysadmin','creator','leader'],
  'group.status':            ['admin','sysadmin'],
  'group.delete':            ['admin','sysadmin'],
  'assignee.edit':           ['assignee'],
  'assignee.upload':         ['assignee'],
  'assignee.contents':       ['assignee'],
  'assignee.promote':        ['assignee'],
  'assignee.demote':         ['assignee']
}

// Deep-clone object for local editing — initialise with defaults so UI is never empty
const localPerms = ref(JSON.parse(JSON.stringify(DEFAULT_PERMS)))
// Snapshot of DB state to revert on cancel
const savedPerms = ref(JSON.parse(JSON.stringify(DEFAULT_PERMS)))

const roles = ['sysadmin', 'admin', 'creator', 'leader', 'viewer']

// Dynamic grid columns based on visible roles
const gridStyle = computed(() => {
  const cols = visibleRoles.value.map(() => '90px').join(' ')
  return { gridTemplateColumns: `1fr ${cols}` }
})

const assigneeGridStyle = computed(() => ({ gridTemplateColumns: '1fr 90px' }))

const assigneePerms = [
  { key: 'assignee.edit', label: 'Edit properties and report work done with comments' },
  { key: 'assignee.upload', label: 'Upload / delete files' },
  { key: 'assignee.contents', label: 'Add / remove package contents' },
  { key: 'assignee.promote', label: 'Promote (Draft → In Work → In Approval)' },
  { key: 'assignee.demote', label: 'Demote (In Work → Draft)' }
]

const ddpPerms = [
  { key: 'package.view', label: 'View packages' },
  { key: 'package.create', label: 'Create new package' },
  { key: 'package.edit', label: 'Edit properties (Draft / In Work)' },
  { key: 'package.edit.any', label: 'Edit properties (In Approval+)' },
  { key: 'package.upload', label: 'Upload / delete files' },
  { key: 'package.contents', label: 'Add package contents' },
  { key: 'package.promote', label: 'Promote (Draft → In Work → In Approval)' },
  { key: 'package.demote', label: 'Demote (In Approval → In Work)' },
  { key: 'package.demote.released', label: 'Demote from Released / Exchange' },
  { key: 'package.obsolete', label: 'Mark as Obsolete' },
  { key: 'package.revise', label: 'Create revision (Released / Exchange / Obsolete) as a new DDP' },
  { key: 'package.compare', label: 'Compare DDPs / revisions and export the report (properties, contents, files, manifest, STEP, MDZIP)' },
  { key: 'route.create', label: 'Create approval route' },
  { key: 'route.approve', label: 'Approve / reject route task' },
  { key: 'route.cancel', label: 'Cancel approval route' },
  { key: 'package.delete', label: 'Delete package (Draft/In Work: Owner+Leader+Admin | In Approval: Admin only, if no route | not after that)' }
]

const sddpPerms = [
  { key: 'supplier.view', label: 'View supplier packages' },
  { key: 'supplier.create', label: 'Create new SDDP' },
  { key: 'supplier.edit', label: 'Edit properties (Pending)' },
  { key: 'supplier.edit.review', label: 'Edit properties (In Review). Locked in Ready For Import' },
  { key: 'supplier.upload', label: 'Upload / delete files (Pending, In Review only)' },
  { key: 'supplier.download', label: 'Download files' },
  { key: 'supplier.review', label: 'Review decision (Approve/Reject/Cancel) and move Ready For Import back to In Review' },
  { key: 'supplier.import', label: 'Import action (Ready For Import)' },
  { key: 'supplier.compare', label: 'Compare SDDPs / revisions and export the report (properties, files, manifest, STEP, MDZIP)' },
  { key: 'supplier.delete', label: 'Delete SDDP (Pending only: Owner+Leader+Admin | not after that)' }
]

const userPerms = [
  { key: 'user.view', label: 'View user management' },
  { key: 'user.edit.role', label: 'Change user role' },
  { key: 'user.edit.status', label: 'Activate / deactivate / lock users' },
  { key: 'user.delete', label: 'Delete user (permanent)' },
  { key: 'user.manage.rbac', label: 'Manage RBAC permissions' }
]

const groupPerms = [
  { key: 'group.view', label: 'View user groups' },
  { key: 'group.create', label: 'Create new group' },
  { key: 'group.edit', label: 'Edit group / add members' },
  { key: 'group.status', label: 'Activate / deactivate group' },
  { key: 'group.delete', label: 'Delete group (permanent)' }
]

function capitalize (s) {
  return s ? s.charAt(0).toUpperCase() + s.slice(1) : ''
}

function deepClone (obj) {
  return JSON.parse(JSON.stringify(obj))
}

function hasRole (permKey, role) {
  return (localPerms.value[permKey] || []).includes(role)
}

function toggleRole (permKey, role, checked) {
  if (!editMode.value) return
  if (checked && role === 'sysadmin' && SYSADMIN_FORBIDDEN.has(permKey)) return
  const current = [...(localPerms.value[permKey] || [])]
  if (checked && !current.includes(role)) current.push(role)
  else if (!checked) {
    const idx = current.indexOf(role)
    if (idx >= 0) current.splice(idx, 1)
  }
  localPerms.value = { ...localPerms.value, [permKey]: current }
}

function enterEditMode () {
  // Save snapshot so we can revert on cancel
  savedPerms.value = deepClone(localPerms.value)
  editMode.value = true
}

function cancelEdit () {
  // Revert to saved snapshot
  localPerms.value = deepClone(savedPerms.value)
  editMode.value = false
}

async function loadData () {
  loading.value = true
  try {
    const token = localStorage.getItem('authToken')
    const headers = token ? { Authorization: `Bearer ${token}` } : {}
    const res = await authApi.get('/permissions', { headers })
    const data = res.data?.data
    if (data && typeof data === 'object' && Object.keys(data).length > 0) {
      localPerms.value = JSON.parse(JSON.stringify(data))
      savedPerms.value = JSON.parse(JSON.stringify(data))
    }
    // If no data from API, the defaults already show
  } catch (e) {
    console.error('[AdminRbac] Load error:', e.message)
    // Defaults are already loaded — no need to show error toast
    // The UI will show the hardcoded defaults
  } finally {
    loading.value = false
  }
}

async function saveAll () {
  saving.value = true
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put('/permissions', { permissions: localPerms.value }, {
      headers: { Authorization: `Bearer ${token}` }
    })
    // Update saved snapshot to new state
    savedPerms.value = deepClone(localPerms.value)
    editMode.value = false
    await reloadPermissions()
    notify('Permissions saved successfully', 'success')
  } catch (e) {
    console.error('[AdminRbac] Save failed:', e.message)
    notify('Failed to save permissions: ' + (e.response?.data?.error || e.message), 'error')
  } finally {
    saving.value = false
  }
}

function notify (msg, color) {
  snackMsg.value = msg
  snackColor.value = color
  snack.value = true
}

onMounted(loadData)
</script>

<style scoped>
.rbac-view { padding-bottom: 24px; }

.page-banner { border-radius: 16px; position: relative; overflow: hidden; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-bg { position: absolute; inset: 0; pointer-events: none; }
.banner-bg::before { content: ''; position: absolute; top: -60%; right: -8%; width: 320px; height: 320px; background: radial-gradient(circle, rgba(84,179,214,.18) 0%, transparent 70%); border-radius: 50%; }
.banner-content { position: relative; z-index: 1; display: flex; align-items: center; justify-content: space-between; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.7); }
.banner-actions { display: flex; align-items: center; }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.action-btn.v-btn--variant-outlined { color: white !important; border-color: rgba(255,255,255,.6) !important; }
.save-btn { color: #005685 !important; }
.section-title { font-size: 14px; font-weight: 700; color: #1a1a2e; display: flex; align-items: center; }

.perm-table { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow: hidden; position: relative; }
.perm-row { display: grid; align-items: center; padding: 0 16px; min-height: 44px; }
.perm-header { background: #fafbfc; border-bottom: 1px solid #e8e8e8; min-height: 40px; }
.perm-header .perm-col { font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; }
.perm-row:not(.perm-header) { border-bottom: 1px solid #f4f4f5; }
.perm-row:not(.perm-header):hover { background: #f0f6fb; }
.col-action { font-size: 13px; color: #333; }
.col-role { text-align: center; display: flex; align-items: center; justify-content: center; }

.section-disabled { position: relative; }
.row-locked { opacity: 0.45; pointer-events: none; }
.locked-overlay {
  display: flex; align-items: center; justify-content: center; gap: 4px;
  padding: 8px 16px; background: #fafafa; border-top: 1px solid #f0f0f0;
  font-size: 12px; color: #999; font-style: italic;
}
</style>
