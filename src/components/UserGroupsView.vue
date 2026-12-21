<template>
  <div class="groups-view">
    <!-- Banner -->
    <div class="page-banner mb-4">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-account-multiple</v-icon></div>
          <div class="banner-text">
            <div class="banner-title">User Groups</div>
            <div class="banner-sub">
              {{ groups.length }} group{{ groups.length !== 1 ? 's' : '' }} in <strong>{{ programName }}</strong>
              · only the owner can modify a group
            </div>
          </div>
        </div>
        <v-btn v-if="canCreateGroup" color="white" variant="flat" rounded="pill" size="large" class="action-btn" elevation="2" @click="openCreate">
          <v-icon start size="18">mdi-plus</v-icon>Create Group
        </v-btn>
      </div>
    </div>

    <!-- Search / filter -->
    <div class="tabs-filters-row mb-2">
      <div class="filters-bar">
        <v-text-field
          v-model="searchQuery"
          placeholder="Search..."
          prepend-inner-icon="mdi-magnify"
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          clearable
          class="search-field"
          bg-color="grey-lighten-4"
        />
        <v-select
          v-model="typeFilter"
          :items="['All types', 'Approval', 'Notify', 'Review', 'Assignee']"
          label="Type"
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          class="filter-select"
          bg-color="grey-lighten-4"
        />
        <v-select
          v-model="statusFilter"
          :items="['All status', 'Active', 'Inactive']"
          label="Status"
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          class="filter-select"
          bg-color="grey-lighten-4"
        />
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Table Container (fills remaining height) -->
    <div class="pkg-table-wrapper">
      <div class="pkg-table">

        <!-- Sticky Header -->
        <div class="pkg-row pkg-header">
          <div class="pkg-col col-name">GROUP NAME</div>
          <div class="pkg-col col-type">TYPE</div>
          <div class="pkg-col col-desc">DESCRIPTION</div>
          <div class="pkg-col col-members">MEMBERS</div>
          <div class="pkg-col col-owner">OWNER</div>
          <div class="pkg-col col-status">STATUS</div>
          <div class="pkg-col col-created">CREATED</div>
          <div class="pkg-col col-actions">ACTIONS</div>
        </div>

        <!-- Scrollable Body -->
        <div class="pkg-body">
          <div v-if="!loading && groups.length === 0" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-account-multiple</v-icon>
            <div class="text-grey">No groups created yet</div>
          </div>
          <div v-else-if="!loading && filteredGroups.length === 0" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-magnify</v-icon>
            <div class="text-grey">No groups match the filter</div>
          </div>

          <div
            v-for="g in pagedGroups"
            :key="g.Id"
            class="pkg-row pkg-data-row"
            :class="{ 'row-inactive': !g.IsActive }"
            style="cursor:pointer"
            @click="openDetail(g)"
          >
            <div class="pkg-col col-name"><span class="pkg-title pkg-link">{{ g.Name }}</span></div>
            <div class="pkg-col col-type"><v-chip :color="typeColor(g.GroupType)" size="small" label>{{ g.GroupType }}</v-chip></div>
            <div class="pkg-col col-desc" :title="g.Description || ''">{{ g.Description || '—' }}</div>
            <div class="pkg-col col-members"><v-chip size="small" variant="tonal" color="primary">{{ g.MemberCount }}</v-chip></div>
            <div class="pkg-col col-owner">{{ g.CreatedByName || '—' }}</div>
            <div class="pkg-col col-status">
              <v-btn
                size="small"
                :color="g.IsActive ? 'success' : 'grey'"
                variant="tonal"
                rounded="lg"
                class="status-btn"
                :disabled="!canToggleStatus(g)"
                @click.stop="toggleGroupStatus(g)"
              >
                <v-icon start size="15">{{ g.IsActive ? 'mdi-check-circle' : 'mdi-close-circle' }}</v-icon>
                {{ g.IsActive ? 'Active' : 'Inactive' }}
              </v-btn>
            </div>
            <div class="pkg-col col-created">{{ fmtDate(g.CreatedAt) }}</div>
            <div class="pkg-col col-actions">
              <template v-if="canEdit(g)">
                <v-btn icon size="x-small" color="primary" variant="tonal" class="mr-1" title="Edit group" @click.stop="editGroup(g)"><v-icon size="16">mdi-pencil</v-icon></v-btn>
                <v-btn icon size="x-small" color="error" variant="tonal" title="Delete group" @click.stop="confirmDelete(g)"><v-icon size="16">mdi-delete</v-icon></v-btn>
              </template>
              <v-chip v-else size="x-small" variant="tonal" color="grey" label title="Only the group owner can modify this group">
                <v-icon start size="12">mdi-lock</v-icon>View only
              </v-chip>
            </div>
          </div>
        </div>
      </div>

      <!-- Sticky Footer -->
      <div class="pkg-footer" v-if="filteredGroups.length > 0">
        <div class="text-grey text-body-2">{{ filteredGroups.length }} group{{ filteredGroups.length !== 1 ? 's' : '' }}</div>
        <div class="pg-controls">
          <span class="text-grey text-caption">Rows per page</span>
          <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
          <span class="text-grey text-caption">{{ pageFrom }}–{{ pageTo }} of {{ filteredGroups.length }}</span>
          <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
        </div>
      </div>
    </div>

    <!-- Create / Edit Group Dialog -->
    <v-dialog v-model="dialog" max-width="600" persistent :z-index="3000">
      <v-card rounded="lg">
        <v-card-title class="pa-4" style="background:linear-gradient(135deg,#003c5a,#005685);color:white">
          <v-icon class="mr-2" color="white">mdi-account-multiple</v-icon>{{ editingGroup ? 'Edit Group' : 'Create Group' }}
        </v-card-title>
        <v-card-text class="pa-5">
          <v-text-field v-model="form.name" label="Group Name" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-label" />
          <v-select v-model="form.groupType" :items="groupTypes" label="Group Type" density="compact" variant="outlined" class="mb-3" prepend-inner-icon="mdi-tag" />
          <v-text-field v-model="form.description" label="Description (optional)" density="compact" variant="outlined" class="mb-4" prepend-inner-icon="mdi-text" />

          <v-divider class="mb-3" />
          <div class="text-subtitle-2 font-weight-bold mb-2"><v-icon size="16" class="mr-1" color="primary">mdi-account-plus</v-icon>Members</div>

          <!-- Search existing users -->
          <div class="d-flex ga-2 mb-3">
            <v-text-field v-model="memberSearch" label="Search users or enter email..." density="compact" variant="outlined" hide-details prepend-inner-icon="mdi-magnify" style="flex:1" @keyup.enter="searchUsers" />
            <v-btn color="primary" variant="tonal" size="small" rounded="lg" @click="searchUsers" :loading="searchingUsers">Search</v-btn>
          </div>

          <!-- Search results -->
          <div v-if="userResults.length > 0" class="mb-3" style="max-height:150px;overflow-y:auto;border:1px solid #eee;border-radius:8px">
            <div v-for="u in userResults" :key="u.Id" class="d-flex align-center pa-2" style="border-bottom:1px solid #f5f5f5;cursor:pointer" @click="addMemberFromSearch(u)">
              <v-avatar size="28" :color="u._added ? '#e0e0e0' : '#1565c0'" class="mr-2"><span class="text-caption text-white font-weight-bold">{{ (u.FirstName||'')[0] }}{{ (u.LastName||'')[0] }}</span></v-avatar>
              <div style="flex:1"><div class="text-body-2 font-weight-bold">{{ u.FirstName }} {{ u.LastName }}</div><div class="text-caption text-grey">{{ u.Email }}</div></div>
              <v-icon v-if="u._added" color="success" size="18">mdi-check</v-icon>
              <v-icon v-else color="primary" size="18">mdi-plus-circle</v-icon>
            </div>
          </div>

          <!-- Manual email add -->
          <div class="d-flex ga-2 mb-3">
            <v-text-field v-model="manualName" label="Name" density="compact" variant="outlined" hide-details style="flex:1" />
            <v-text-field v-model="manualEmail" label="Email" density="compact" variant="outlined" hide-details style="flex:1" />
            <v-btn color="success" variant="tonal" size="small" rounded="lg" @click="addManualMember">Add</v-btn>
          </div>

          <!-- Current members list -->
          <div v-if="form.members.length > 0" style="border:1px solid #eee;border-radius:8px;max-height:200px;overflow-y:auto">
            <div v-for="(m, idx) in form.members" :key="idx" class="d-flex align-center pa-2" style="border-bottom:1px solid #f5f5f5">
              <v-avatar size="28" color="#2e7d32" class="mr-2"><span class="text-caption text-white font-weight-bold">{{ (m.name||'')[0] }}</span></v-avatar>
              <div style="flex:1"><div class="text-body-2">{{ m.name }}</div><div class="text-caption text-grey">{{ m.email }} <v-chip v-if="m.type === 'DL'" size="x-small" color="orange" label class="ml-1">DL</v-chip></div></div>
              <v-btn icon size="x-small" variant="text" color="error" @click="form.members.splice(idx, 1)"><v-icon size="14">mdi-close</v-icon></v-btn>
            </div>
          </div>
          <div v-else class="text-center text-grey text-caption pa-3">No members added yet</div>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="dialog = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="saving" @click="saveGroup">
            <v-icon start size="16">mdi-content-save</v-icon>{{ editingGroup ? 'Update' : 'Create' }}
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Delete confirm -->
    <v-dialog v-model="deleteDialog" max-width="380" :z-index="3000">
      <v-card rounded="lg">
        <v-card-title class="pa-4" style="background:#fef2f2"><v-icon color="error" class="mr-2">mdi-alert</v-icon><span class="text-error font-weight-bold">Delete Group</span></v-card-title>
        <v-card-text class="pa-4">Delete "{{ groupToDelete?.Name }}" and all its members?</v-card-text>
        <v-card-actions class="pa-4"><v-spacer /><v-btn variant="outlined" @click="deleteDialog = false">Cancel</v-btn><v-btn color="error" variant="flat" :loading="deleting" @click="doDelete"><v-icon start size="16">mdi-delete</v-icon>Delete</v-btn></v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Group Detail Dialog -->
    <v-dialog v-model="detailDialog" max-width="600" :z-index="3000">
      <v-card v-if="selectedGroup" rounded="lg">
        <v-card-title class="pa-4" style="background:linear-gradient(135deg,#003c5a,#005685);color:white">
          <v-icon class="mr-2" color="white">mdi-account-multiple</v-icon>{{ selectedGroup.Name }}
          <v-spacer />
          <v-chip :color="selectedGroup.GroupType === 'Approval' ? 'white' : 'cyan'" size="small" label variant="flat" style="color:#003c5a">{{ selectedGroup.GroupType }}</v-chip>
        </v-card-title>
        <v-card-text class="pa-4">
          <div v-if="selectedGroup.Description" class="text-body-2 text-grey mb-3">{{ selectedGroup.Description }}</div>
          <div class="text-subtitle-2 font-weight-bold mb-2">Members ({{ detailMembers.length }})</div>
          <div v-for="m in detailMembers" :key="m.Id" class="d-flex align-center pa-2" style="border-bottom:1px solid #f5f5f5">
            <v-avatar size="28" color="#1565c0" class="mr-2"><span class="text-caption text-white font-weight-bold">{{ (m.MemberName||'')[0] }}</span></v-avatar>
            <div style="flex:1"><div class="text-body-2 font-weight-bold">{{ m.MemberName }}</div><div class="text-caption text-grey">{{ m.MemberEmail }}</div></div>
            <v-chip size="x-small" :color="m.MemberType === 'DL' ? 'orange' : 'grey'" label>{{ m.MemberType }}</v-chip>
          </div>
          <div v-if="detailMembers.length === 0" class="text-center text-grey pa-3">No members</div>
        </v-card-text>
        <v-card-actions class="pa-4"><v-spacer /><v-btn variant="outlined" @click="detailDialog = false">Close</v-btn><v-btn v-if="canEdit(selectedGroup)" color="primary" variant="flat" @click="editGroup(selectedGroup)"><v-icon start size="16">mdi-pencil</v-icon>Edit</v-btn></v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="2500" location="bottom">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { useRbac } from '../composables/useRbac.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'

const { can } = useRbac()
const canCreateGroup = computed(() => can('group.create'))

const loading = ref(false)
const saving = ref(false)
const groups = ref([])

// Search, filters and pagination (same pattern as the Packages and Supplier Inbox views)
const searchQuery = ref('')
const typeFilter = ref('All types')
const statusFilter = ref('All status')
const page = ref(1)
const pageSize = ref(10)
const filteredGroups = computed(() => {
  const q = (searchQuery.value || '').trim().toLowerCase()
  return groups.value.filter(g => {
    if (typeFilter.value !== 'All types' && g.GroupType !== typeFilter.value) return false
    if (statusFilter.value === 'Active' && !g.IsActive) return false
    if (statusFilter.value === 'Inactive' && g.IsActive) return false
    if (!q) return true
    return [g.Name, g.Description, g.CreatedByName, g.GroupType]
      .some(v => String(v || '').toLowerCase().includes(q))
  })
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredGroups.value.length / pageSize.value)))
const pagedGroups = computed(() => filteredGroups.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredGroups.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredGroups.value.length))
watch([searchQuery, typeFilter, statusFilter, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

const isAdminUser = computed(() => {
  const role = localStorage.getItem('userRole')
  return role === 'admin' || role === 'sysadmin'
})

const currentUserId = computed(() => {
  try {
    const token = localStorage.getItem('authToken')
    if (!token) return null
    return JSON.parse(atob(token.split('.')[1])).sub
  } catch { return null }
})

// Program the list is scoped to (selected on the Programs page / header dropdown)
const programName = localStorage.getItem('programName') || ''

// Backend sends CanEdit = 1 for the group owner (or sysadmin); only they may modify a group
function canEdit (g) { return g.CanEdit === 1 || g.CanEdit === true }
function canToggleStatus (g) { return canEdit(g) }
function typeColor (t) { return { Approval: 'primary', Notify: 'teal', Review: 'deep-purple', Assignee: 'orange-darken-2' }[t] || 'grey' }

async function toggleGroupStatus (g) {
  try {
    const newStatus = !g.IsActive
    await authApi.put(`/groups/${g.Id}/status`, { isActive: newStatus }, { headers: getHeaders() })
    g.IsActive = newStatus
    notify(`Group ${newStatus ? 'activated' : 'deactivated'}`)
  } catch (e) {
    notify(e.response?.data?.error || 'Failed to update status', 'error')
  }
}
const dialog = ref(false)
const editingGroup = ref(null)
const deleteDialog = ref(false)
const groupToDelete = ref(null)
const deleting = ref(false)
const detailDialog = ref(false)
const selectedGroup = ref(null)
const detailMembers = ref([])
const memberSearch = ref('')
const userResults = ref([])
const searchingUsers = ref(false)
const manualName = ref('')
const manualEmail = ref('')
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

// Approval / Notify: approval routes. Review: SDDP review. Assignee: assigned to work on a DDP in Draft / In Work
const groupTypes = ['Approval', 'Notify', 'Review', 'Assignee']
const form = reactive({ name: '', groupType: 'Approval', description: '', members: [] })

function getHeaders () { return { Authorization: `Bearer ${localStorage.getItem('authToken')}` } }
function notify (msg, color) { snackMsg.value = msg; snackColor.value = color || 'success'; snack.value = true }
function fmtDate (d) { if (!d) return '—'; try { return new Date(d).toLocaleString('en-US', { year:'numeric',month:'short',day:'numeric',hour:'numeric',minute:'2-digit',hour12:true }) } catch { return d } }

async function loadGroups () {
  loading.value = true
  try {
    const res = await authApi.get('/groups', { headers: getHeaders() })
    groups.value = res.data?.data || []
  } catch { notify('Failed to load groups', 'error') }
  finally { loading.value = false }
}

function openCreate () {
  editingGroup.value = null
  form.name = ''; form.groupType = 'Approval'; form.description = ''; form.members = []
  userResults.value = []; memberSearch.value = ''; manualName.value = ''; manualEmail.value = ''
  dialog.value = true
}

async function editGroup (g) {
  detailDialog.value = false
  editingGroup.value = g
  form.name = g.Name; form.groupType = g.GroupType; form.description = g.Description || ''
  // Load members
  try {
    const res = await authApi.get(`/groups/${g.Id}/members`, { headers: getHeaders() })
    form.members = (res.data?.data || []).map(m => ({ name: m.MemberName, email: m.MemberEmail, type: m.MemberType, userId: m.UserId }))
  } catch { form.members = [] }
  dialog.value = true
}

async function saveGroup () {
  if (!form.name.trim()) return notify('Group name is required', 'error')
  saving.value = true
  try {
    if (editingGroup.value) {
      await authApi.put(`/groups/${editingGroup.value.Id}`, { name: form.name, groupType: form.groupType, description: form.description }, { headers: getHeaders() })
      // Sync members: delete all then re-add
      const oldMembers = await authApi.get(`/groups/${editingGroup.value.Id}/members`, { headers: getHeaders() })
      for (const m of (oldMembers.data?.data || [])) {
        await authApi.delete(`/groups/members/${m.Id}`, { headers: getHeaders() })
      }
      if (form.members.length > 0) {
        await authApi.post(`/groups/${editingGroup.value.Id}/members`, { members: form.members }, { headers: getHeaders() })
      }
      notify('Group updated')
    } else {
      await authApi.post('/groups', { name: form.name, groupType: form.groupType, description: form.description, members: form.members }, { headers: getHeaders() })
      notify('Group created')
    }
    dialog.value = false
    loadGroups()
  } catch (e) { notify(e.response?.data?.error || 'Save failed', 'error') }
  finally { saving.value = false }
}

function confirmDelete (g) { groupToDelete.value = g; deleteDialog.value = true }
async function doDelete () {
  deleting.value = true
  try {
    await authApi.delete(`/groups/${groupToDelete.value.Id}`, { headers: getHeaders() })
    notify(`"${groupToDelete.value.Name}" deleted`)
    deleteDialog.value = false
    loadGroups()
  } catch (e) {
    deleteDialog.value = false
    notify(e.response?.data?.error || e.response?.data?.message || 'Delete failed', 'error')
  }
  finally { deleting.value = false }
}

async function openDetail (g) {
  selectedGroup.value = g
  try {
    const res = await authApi.get(`/groups/${g.Id}/members`, { headers: getHeaders() })
    detailMembers.value = res.data?.data || []
  } catch { detailMembers.value = [] }
  detailDialog.value = true
}

async function searchUsers () {
  if (!memberSearch.value.trim()) return
  searchingUsers.value = true
  try {
    const res = await authApi.get('/users/search', { params: { q: memberSearch.value }, headers: getHeaders() })
    const q = memberSearch.value.toLowerCase()
    userResults.value = (res.data?.data || []).filter(u =>
      (u.Username||'').toLowerCase().includes(q) ||
      (u.FirstName||'').toLowerCase().includes(q) ||
      (u.LastName||'').toLowerCase().includes(q) ||
      (u.Email||'').toLowerCase().includes(q)
    ).map(u => ({ ...u, _added: form.members.some(m => m.email === u.Email) }))
  } catch { userResults.value = [] }
  finally { searchingUsers.value = false }
}

function addMemberFromSearch (u) {
  if (form.members.some(m => m.email === u.Email)) return
  form.members.push({ name: `${u.FirstName||''} ${u.LastName||''}`.trim() || u.Username, email: u.Email, type: 'User', userId: u.Id })
  u._added = true
}

function addManualMember () {
  if (!manualName.value.trim() || !manualEmail.value.trim()) return
  const isDL = manualEmail.value.includes('DL-') || manualEmail.value.includes('dl-')
  form.members.push({ name: manualName.value.trim(), email: manualEmail.value.trim(), type: isDL ? 'DL' : 'Email' })
  manualName.value = ''; manualEmail.value = ''
}

onMounted(loadGroups)
// Live updates: groups created / changed by other users in this program
onLiveChange(['groups'], () => loadGroups())
</script>

<style scoped>
.groups-view { display: flex; flex-direction: column; height: calc(100vh - 88px); overflow: hidden; }
.page-banner { border-radius: 16px; position: relative; overflow: hidden; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-bg { position: absolute; inset: 0; pointer-events: none; }
.banner-bg::before { content: ''; position: absolute; top: -60%; right: -8%; width: 320px; height: 320px; background: radial-gradient(circle, rgba(84,179,214,.18) 0%, transparent 70%); border-radius: 50%; }
.banner-content { position: relative; z-index: 1; display: flex; align-items: center; justify-content: space-between; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.7); }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.page-banner { flex-shrink: 0; }
.tabs-filters-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; border-bottom: 1px solid #e8ecf0; padding-bottom: 6px; flex-shrink: 0; }
.filters-bar { display: flex; align-items: center; gap: 6px; flex-wrap: nowrap; margin-left: auto; }
.search-field { width: 260px; }
.search-field :deep(.v-field) { font-size: 11px; min-height: 30px; border-radius: 6px; }
.filter-select { width: 130px; }
.filter-select :deep(.v-field) { font-size: 11px; min-height: 30px; border-radius: 6px; }

/* ── Table wrapper (same layout as Packages and Supplier Inbox) ── */
.pkg-table-wrapper { flex: 1; min-height: 380px; display: flex; flex-direction: column; }
.pkg-table {
  flex: 1; min-height: 0; background: white; border-radius: 14px;
  box-shadow: 0 1px 6px rgba(0,0,0,0.06), 0 0 1px rgba(0,0,0,0.04);
  display: flex; flex-direction: column; overflow-x: auto; overflow-y: auto;
}
.pkg-row {
  display: grid;
  grid-template-columns: minmax(160px, 1.2fr) 100px minmax(160px, 1.4fr) 90px 150px 130px 170px 130px;
  align-items: center; padding: 0 16px; min-height: 60px; min-width: 1100px; gap: 0 4px;
}
.pkg-header { border-bottom: 1px solid #e8e8e8; min-height: 42px; flex-shrink: 0; background: #fafbfc; }
.pkg-header .pkg-col { font-size: 10px; font-weight: 700; text-transform: uppercase; letter-spacing: .8px; color: #999; }
.pkg-body { flex: 1; min-height: 0; }
.pkg-data-row { border-bottom: 1px solid #f4f4f5; transition: background .12s; padding-top: 6px; padding-bottom: 6px; }
.pkg-data-row:nth-child(even) { background: #fafbfc; }
.pkg-data-row:last-child { border-bottom: none; }
.pkg-data-row:hover { background: #f0f6fb; }
.pkg-col { padding: 4px 8px; font-size: 12px; color: #333; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.col-name { white-space: normal; min-width: 0; }
.col-desc { color: #888; }
.col-owner { color: #555; font-weight: 500; }
.col-created { color: #999; font-size: 11px; }
.col-status, .col-actions { overflow: visible; }
.pkg-title { font-weight: 600; font-size: 13px; color: #005685; line-height: 1.3; word-break: break-word; }
.pkg-link:hover { text-decoration: underline; color: #0288d1; }
.pkg-empty { padding: 48px 20px; text-align: center; display: flex; flex-direction: column; align-items: center; }
.pkg-footer {
  display: flex; align-items: center; justify-content: space-between; padding: 10px 24px;
  border-top: 1px solid #f0f0f0; flex-shrink: 0; background: #fafbfc; font-size: 12px;
  border-radius: 14px; flex-wrap: wrap; gap: 8px;
}
.pg-controls { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.page-size { width: 84px; }
.page-size :deep(.v-field) { font-size: 12px; }
.row-inactive { opacity: 0.5; }
.status-btn { text-transform: none !important; font-weight: 600; font-size: 12px !important; min-width: 90px; letter-spacing: 0; }
</style>
