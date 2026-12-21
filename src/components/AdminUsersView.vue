<template>
  <div class="users-view">
    <div class="page-banner mb-4">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-account-group</v-icon></div>
          <div class="banner-text">
            <div class="banner-title">User Management</div>
            <div class="banner-sub">{{ users.length }} registered user{{ users.length !== 1 ? 's' : '' }}</div>
          </div>
        </div>
        <v-btn color="white" variant="flat" rounded="pill" size="large" class="refresh-btn" elevation="2" @click="loadUsers">
          <v-icon start size="18">mdi-refresh</v-icon>Refresh
        </v-btn>
      </div>
    </div>

    <!-- Stats -->
    <div class="stats-row mb-4">
      <div class="stat-card">
        <v-icon size="22" color="#1976d2">mdi-account-check</v-icon>
        <div class="stat-info">
          <div class="stat-val">{{ activeCount }}</div>
          <div class="stat-label">Active</div>
        </div>
      </div>
      <div class="stat-card">
        <v-icon size="22" color="#e53935">mdi-account-lock</v-icon>
        <div class="stat-info">
          <div class="stat-val">{{ lockedCount }}</div>
          <div class="stat-label">Locked</div>
        </div>
      </div>
      <div class="stat-card">
        <v-icon size="22" color="#f57c00">mdi-account-off</v-icon>
        <div class="stat-info">
          <div class="stat-val">{{ inactiveCount }}</div>
          <div class="stat-label">Inactive</div>
        </div>
      </div>
      <div class="stat-card" v-for="role in roles" :key="role.Id">
        <v-icon size="22" :color="roleColor(role.Name)">{{ roleIcon(role.Name) }}</v-icon>
        <div class="stat-info">
          <div class="stat-val">{{ roleCount(role.Id) }}</div>
          <div class="stat-label">{{ capitalize(role.Name) }}</div>
        </div>
      </div>
    </div>

    <!-- Search -->
    <div class="search-bar mb-3">
      <v-text-field
        v-model="search"
        density="compact"
        variant="outlined"
        placeholder="Search by username, name, or email..."
        prepend-inner-icon="mdi-magnify"
        hide-details
        clearable
        rounded="lg"
        style="max-width:400px"
      />
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Users Table -->
    <div class="users-table-wrap">
      <table class="users-table">
        <thead>
          <tr>
            <th class="col-user">User</th>
            <th>Username</th>
            <th>Email</th>
            <th class="col-role">Role</th>
            <th class="col-lock">Locked</th>
            <th class="col-status">Status</th>
            <th>Last Login</th>
            <th>Created</th>
            <th v-if="isSysAdmin" class="col-delete">Delete</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="filteredUsers.length === 0">
            <td :colspan="isSysAdmin ? 9 : 8" class="text-center pa-6 text-grey">No users found</td>
          </tr>
          <tr v-for="u in pagedUsers" :key="u.Id" :class="{ 'row-inactive': !u.IsActive }">
            <!-- User avatar + name -->
            <td class="col-user">
              <div class="user-cell">
                <v-avatar size="32" :color="u.IsActive ? roleColor(u.RoleName) : '#9e9e9e'">
                  <span class="text-caption font-weight-bold text-white">{{ initials(u) }}</span>
                </v-avatar>
                <div class="user-name">
                  <div class="name-primary">{{ u.FirstName || '' }} {{ u.LastName || '' }}</div>
                </div>
              </div>
            </td>
            <td><span class="username-badge">{{ u.Username }}</span></td>
            <td class="email-col">{{ u.Email }}</td>
            <!-- Role dropdown -->
            <td class="col-role">
              <v-select
                :model-value="u.RoleId"
                :items="roles"
                item-title="Name"
                item-value="Id"
                density="compact"
                variant="outlined"
                hide-details
                rounded="lg"
                class="role-select"
                :disabled="isRowProtected(u)"
                @update:model-value="v => updateRole(u, v)"
              >
                <template #selection="{ item }">
                  <v-chip :color="roleColor(item.raw.Name)" size="small" label class="text-capitalize font-weight-bold">
                    {{ item.raw.Name }}
                  </v-chip>
                </template>
                <template #item="{ item, props: itemProps }">
                  <v-list-item v-bind="itemProps" class="text-capitalize">
                    <template #prepend>
                      <v-icon :color="roleColor(item.raw.Name)" size="18">{{ roleIcon(item.raw.Name) }}</v-icon>
                    </template>
                  </v-list-item>
                </template>
              </v-select>
            </td>
            <!-- Lock / Unlock button -->
            <td class="col-lock">
              <v-btn
                v-if="u.IsLocked"
                size="small"
                color="error"
                variant="tonal"
                rounded="lg"
                class="lock-btn"
                :loading="u._unlocking"
                :disabled="isRowProtected(u)"
                @click="unlockUser(u)"
              >
                <v-icon start size="15">mdi-lock</v-icon>Locked
              </v-btn>
              <v-btn
                v-else
                size="small"
                color="success"
                variant="tonal"
                rounded="lg"
                class="lock-btn"
                :loading="u._locking"
                :disabled="isRowProtected(u)"
                @click="lockUser(u)"
              >
                <v-icon start size="15">mdi-lock-open-variant</v-icon>Unlocked
              </v-btn>
            </td>
            <!-- Active / Inactive button -->
            <td class="col-status">
              <v-btn
                v-if="u.IsActive"
                size="small"
                color="success"
                variant="tonal"
                rounded="lg"
                class="status-btn"
                :loading="u._toggling"
                :disabled="isRowProtected(u)"
                @click="toggleActive(u)"
              >
                <v-icon start size="15">mdi-check-circle</v-icon>Active
              </v-btn>
              <v-btn
                v-else
                size="small"
                color="grey"
                variant="tonal"
                rounded="lg"
                class="status-btn"
                :loading="u._toggling"
                :disabled="isRowProtected(u)"
                @click="toggleActive(u)"
              >
                <v-icon start size="15">mdi-close-circle</v-icon>Inactive
              </v-btn>
            </td>
            <td>{{ formatDate(u.LastLoginAt) }}</td>
            <td>{{ formatDate(u.CreatedAt) }}</td>
            <!-- Delete (sysadmin only) -->
            <td v-if="isSysAdmin" class="col-delete">
              <v-btn
                icon
                size="x-small"
                color="error"
                variant="tonal"
                :disabled="isRowProtected(u)"
                :loading="u._deleting"
                @click="confirmDelete(u)"
              >
                <v-icon size="16">mdi-delete</v-icon>
              </v-btn>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Pagination -->
    <div v-if="filteredUsers.length" class="d-flex align-center justify-end flex-wrap ga-3 mt-2">
      <span class="text-caption text-grey">Rows per page</span>
      <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
      <span class="text-caption text-grey">{{ pageFrom }}–{{ pageTo }} of {{ filteredUsers.length }}</span>
      <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
    </div>

    <!-- Delete Confirmation Dialog -->
    <v-dialog v-model="deleteDialog" max-width="400" :z-index="3000">
      <v-card rounded="lg">
        <v-card-title class="d-flex align-center pa-4" style="background:#fef2f2">
          <v-icon color="error" class="mr-2">mdi-alert-circle</v-icon>
          <span class="text-error font-weight-bold">Delete User</span>
        </v-card-title>
        <v-card-text class="pa-4">
          <p>Are you sure you want to <strong>permanently delete</strong> this user?</p>
          <div v-if="userToDelete" class="d-flex align-center ga-3 mt-3 pa-3" style="background:#f8f9fa;border-radius:8px">
            <v-avatar size="36" :color="roleColor(userToDelete.RoleName)">
              <span class="text-caption font-weight-bold text-white">{{ initials(userToDelete) }}</span>
            </v-avatar>
            <div>
              <div class="font-weight-bold">{{ userToDelete.FirstName }} {{ userToDelete.LastName }}</div>
              <div class="text-caption text-grey">{{ userToDelete.Username }} · {{ userToDelete.Email }}</div>
            </div>
          </div>
          <v-alert type="warning" variant="tonal" density="compact" class="mt-3" style="font-size:12px">
            This action cannot be undone. All sessions and data for this user will be removed.
          </v-alert>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="deleteDialog = false">Cancel</v-btn>
          <v-btn color="error" variant="flat" :loading="deleteLoading" @click="doDeleteUser">
            <v-icon start size="16">mdi-delete</v-icon>Delete
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="2500" location="bottom">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

const loading = ref(false)
const users = ref([])
const roles = ref([])
const search = ref('')
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')
const deleteDialog = ref(false)
const deleteLoading = ref(false)
const userToDelete = ref(null)

const currentUserId = computed(() => {
  try {
    const token = localStorage.getItem('authToken')
    if (!token) return null
    const payload = JSON.parse(atob(token.split('.')[1]))
    return payload.sub
  } catch { return null }
})

const isSysAdmin = computed(() => localStorage.getItem('userRole') === 'sysadmin')

function isRowProtected (u) {
  // Can't modify yourself
  if (u.Id === currentUserId.value) return true
  // Admin can't modify sysadmin users
  if (u.RoleName === 'sysadmin' && !isSysAdmin.value) return true
  return false
}

const activeCount = computed(() => users.value.filter(u => u.IsActive && !u.IsLocked).length)
const lockedCount = computed(() => users.value.filter(u => u.IsLocked).length)
const inactiveCount = computed(() => users.value.filter(u => !u.IsActive).length)

function roleCount (roleId) {
  return users.value.filter(u => u.RoleId === roleId).length
}

const filteredUsers = computed(() => {
  if (!search.value) return users.value
  const q = search.value.toLowerCase()
  return users.value.filter(u =>
    (u.Username || '').toLowerCase().includes(q) ||
    (u.FirstName || '').toLowerCase().includes(q) ||
    (u.LastName || '').toLowerCase().includes(q) ||
    (u.Email || '').toLowerCase().includes(q) ||
    (u.RoleName || '').toLowerCase().includes(q)
  )
})

// Pagination
const page = ref(1)
const pageSize = ref(10)
const pageCount = computed(() => Math.max(1, Math.ceil(filteredUsers.value.length / pageSize.value)))
const pagedUsers = computed(() => filteredUsers.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredUsers.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredUsers.value.length))
watch([search, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

function capitalize (s) { return s ? s.charAt(0).toUpperCase() + s.slice(1) : '' }

function initials (u) {
  const f = (u.FirstName || u.Username || '')[0] || ''
  const l = (u.LastName || '')[0] || ''
  return (f + l).toUpperCase() || 'U'
}

function roleColor (name) {
  const map = { admin: '#1565c0', creator: '#2e7d32', leader: '#f57c00', viewer: '#757575' }
  return map[name] || '#757575'
}

function roleIcon (name) {
  const map = { admin: 'mdi-shield-crown', creator: 'mdi-pencil-plus', leader: 'mdi-account-star', viewer: 'mdi-eye' }
  return map[name] || 'mdi-account'
}

function formatDate (d) {
  if (!d) return '—'
  try {
    return new Date(d).toLocaleString('en-US', {
      year: 'numeric', month: 'short', day: 'numeric',
      hour: 'numeric', minute: '2-digit', hour12: true
    })
  } catch { return d }
}

function notify (msg, color) {
  snackMsg.value = msg
  snackColor.value = color || 'success'
  snack.value = true
}

function getAuthHeaders () {
  const token = localStorage.getItem('authToken')
  return token ? { Authorization: `Bearer ${token}` } : {}
}

async function loadUsers () {
  loading.value = true
  try {
    const [usersRes, rolesRes] = await Promise.all([
      authApi.get('/users', { headers: getAuthHeaders() }),
      authApi.get('/users/roles', { headers: getAuthHeaders() })
    ])
    users.value = (usersRes.data?.data || []).map(u => ({ ...u, _unlocking: false, _toggling: false, _locking: false, _deleting: false }))
    roles.value = rolesRes.data?.data || []
  } catch (e) {
    console.error('[AdminUsers] Load error:', e.message)
    notify('Failed to load users', 'error')
  } finally {
    loading.value = false
  }
}

async function updateRole (user, newRoleId) {
  if (newRoleId === user.RoleId) return
  const oldRoleName = user.RoleName
  try {
    const res = await authApi.put(`/users/${user.Id}/role`, { roleId: newRoleId }, { headers: getAuthHeaders() })
    user.RoleId = newRoleId
    user.RoleName = res.data?.newRole || roles.value.find(r => r.Id === newRoleId)?.Name || ''
    notify(`${user.Username} role changed from ${oldRoleName} to ${user.RoleName}`)
  } catch (e) {
    notify('Failed to update role: ' + (e.response?.data?.error || e.message), 'error')
  }
}

async function unlockUser (user) {
  user._unlocking = true
  try {
    await authApi.put(`/users/${user.Id}/status`, { unlock: true }, { headers: getAuthHeaders() })
    user.IsLocked = false
    user.FailedLogins = 0
    notify(`${user.Username} unlocked`)
  } catch (e) {
    notify('Failed to unlock: ' + (e.response?.data?.error || e.message), 'error')
  } finally {
    user._unlocking = false
  }
}

async function lockUser (user) {
  user._locking = true
  try {
    await authApi.put(`/users/${user.Id}/status`, { lock: true }, { headers: getAuthHeaders() })
    user.IsLocked = true
    notify(`${user.Username} locked`)
  } catch (e) {
    notify('Failed to lock: ' + (e.response?.data?.error || e.message), 'error')
  } finally {
    user._locking = false
  }
}

async function toggleActive (user) {
  user._toggling = true
  try {
    const newActive = !user.IsActive
    await authApi.put(`/users/${user.Id}/status`, { isActive: newActive }, { headers: getAuthHeaders() })
    user.IsActive = newActive
    notify(`${user.Username} ${newActive ? 'activated' : 'deactivated'}`)
  } catch (e) {
    notify('Failed: ' + (e.response?.data?.error || e.message), 'error')
  } finally {
    user._toggling = false
  }
}

function confirmDelete (user) {
  userToDelete.value = user
  deleteDialog.value = true
}

async function doDeleteUser () {
  if (!userToDelete.value) return
  deleteLoading.value = true
  try {
    await authApi.delete(`/users/${userToDelete.value.Id}`, { headers: getAuthHeaders() })
    notify(`${userToDelete.value.Username} deleted`)
    users.value = users.value.filter(u => u.Id !== userToDelete.value.Id)
    deleteDialog.value = false
    userToDelete.value = null
  } catch (e) {
    notify('Failed to delete: ' + (e.response?.data?.error || e.message), 'error')
  } finally {
    deleteLoading.value = false
  }
}

onMounted(loadUsers)
</script>

<style scoped>
.users-view { padding-bottom: 24px; }

.page-banner { border-radius: 16px; position: relative; overflow: hidden; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-bg { position: absolute; inset: 0; pointer-events: none; }
.banner-bg::before { content: ''; position: absolute; top: -60%; right: -8%; width: 320px; height: 320px; background: radial-gradient(circle, rgba(84,179,214,.18) 0%, transparent 70%); border-radius: 50%; }
.banner-content { position: relative; z-index: 1; display: flex; align-items: center; justify-content: space-between; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.7); }
.refresh-btn { color: #005685 !important; font-weight: 600; text-transform: none; }

/* Stats row */
.stats-row { display: flex; gap: 12px; flex-wrap: wrap; }
.stat-card { display: flex; align-items: center; gap: 10px; background: white; border-radius: 10px; padding: 12px 18px; box-shadow: 0 1px 3px rgba(0,0,0,.06); min-width: 110px; }
.stat-val { font-size: 18px; font-weight: 700; color: #1a1a2e; line-height: 1; }
.stat-label { font-size: 11px; color: #888; text-transform: uppercase; letter-spacing: .4px; }

/* Search bar */
.search-bar { display: flex; }
.page-size { max-width: 90px; }

/* Table */
.users-table-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.users-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.users-table thead th {
  background: #fafbfc; border-bottom: 1px solid #e8e8e8;
  padding: 10px 12px; text-align: left; font-size: 11px;
  font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888;
  white-space: nowrap;
}
.users-table tbody td {
  padding: 10px 12px; border-bottom: 1px solid #f4f4f5;
  vertical-align: middle; white-space: nowrap;
}
.users-table tbody tr:hover { background: #f0f6fb; }
.row-inactive { opacity: 0.55; }

.col-user { min-width: 180px; }
.user-cell { display: flex; align-items: center; gap: 10px; }
.name-primary { font-weight: 600; color: #1a1a2e; font-size: 13px; }
.username-badge { background: #f0f4f8; padding: 2px 8px; border-radius: 4px; font-family: monospace; font-size: 12px; color: #555; }
.email-col { color: #555; font-size: 12px; }

.col-role { min-width: 140px; }
.role-select { max-width: 150px; }
.role-select :deep(.v-field) { min-height: 34px !important; }
.role-select :deep(.v-field__input) { padding-top: 4px !important; padding-bottom: 4px !important; min-height: 34px !important; }

.col-status { min-width: 120px; }
.col-lock { min-width: 120px; }
.lock-btn { text-transform: none !important; font-weight: 600; font-size: 12px !important; min-width: 100px; letter-spacing: 0; }
.status-btn { text-transform: none !important; font-weight: 600; font-size: 12px !important; min-width: 100px; letter-spacing: 0; }
.col-actions { min-width: 90px; }
.col-delete { min-width: 60px; text-align: center; }
.action-btns { display: flex; gap: 4px; }
</style>
