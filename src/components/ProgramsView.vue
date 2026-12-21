<template>
  <div class="programs-view">
    <!-- Banner -->
    <div class="page-banner mb-4">
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-airplane</v-icon></div>
          <div>
            <div class="banner-title">Boeing Programs</div>
            <div class="banner-sub">
              {{ programs.length }} program{{ programs.length !== 1 ? 's' : '' }} ·
              {{ totalDdp }} DDPs · {{ totalSddp }} SDDPs · purge approval after {{ purgeAfterDays }} inactive days
            </div>
          </div>
        </div>
        <div class="d-flex ga-2">
          <v-btn color="white" variant="outlined" rounded="pill" size="large" class="approver-btn" @click="approversDialog = true">
            <v-icon start size="18">mdi-shield-account</v-icon>{{ approverGroupName }} ({{ approverCount }})
          </v-btn>
          <v-btn color="white" variant="flat" rounded="pill" size="large" class="action-btn" elevation="2" @click="openCreate">
            <v-icon start size="18">mdi-plus</v-icon>Add Program
          </v-btn>
        </div>
      </div>
    </div>

    <v-alert v-if="requests.some(r => r.Status === 'Pending') && !youAreApprover" type="info" variant="tonal" density="compact" class="mb-3">
      Purge requests are decided by members of {{ approverGroupName }}. You are not in that group, so the purge buttons are disabled for you.
    </v-alert>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Search / filter -->
    <div class="d-flex align-center flex-wrap ga-3 mb-3">
      <v-text-field
        v-model="search" placeholder="Search code, program, user group, description"
        prepend-inner-icon="mdi-magnify" density="compact" variant="outlined" hide-details clearable
        class="search-field"
      />
      <v-btn-toggle v-model="statusFilter" mandatory density="compact" color="primary" variant="outlined" divided>
        <v-btn value="All" size="small">All</v-btn>
        <v-btn value="Active" size="small">Active</v-btn>
        <v-btn value="Inactive" size="small">Inactive</v-btn>
      </v-btn-toggle>
      <v-spacer />
      <span class="text-caption text-grey">{{ filteredPrograms.length }} of {{ programs.length }} programs</span>
    </div>

    <!-- Programs table -->
    <div class="tbl-wrap tbl-wide">
      <table class="tbl">
        <thead>
          <tr>
            <th>Code</th><th>Program</th><th>User Group</th><th>PLM Environments</th><th>Status</th><th>DDPs</th><th>SDDPs</th>
            <th>Inactive Days</th><th>Last Activity</th><th>Purge</th><th>Last Purge (Approval / Deletion)</th><th>Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!programs.length"><td colspan="12" class="text-center pa-6 text-grey">No programs. Add one or configure vcp.programs.</td></tr>
          <tr v-else-if="!filteredPrograms.length"><td colspan="12" class="text-center pa-6 text-grey">No programs match the filter.</td></tr>
          <tr v-for="p in pagedPrograms" :key="p.Id" :class="{ 'row-inactive': p.Status === 'Inactive' }">
            <td class="font-weight-bold" style="color:#005685">{{ p.Code }}</td>
            <td>
              <div>{{ p.Name }}</div>
              <div v-if="p.Description" class="text-caption text-grey">{{ p.Description }}</div>
            </td>
            <td>
              <a href="#" class="grp-link" @click.prevent="openGroup(p)">
                {{ p.GroupName || (p.Name + '-User-Group') }} ({{ p.MemberCount || 0 }})
              </a>
            </td>
            <td style="min-width:170px">
              <div class="d-flex align-center flex-wrap ga-1">
                <template v-if="p.EnvironmentNames">
                  <v-chip v-for="n in p.EnvironmentNames.split(',')" :key="n" size="x-small" color="indigo" variant="tonal" label>{{ n }}</v-chip>
                </template>
                <span v-else class="text-caption text-grey">All active</span>
                <v-btn icon size="x-small" variant="text" color="primary" :title="`Configure PLM environments of ${p.Name}`" @click="openEnvs(p)">
                  <v-icon size="16">mdi-pencil</v-icon>
                </v-btn>
              </div>
            </td>
            <td>
              <v-btn size="small" :color="p.Status === 'Active' ? 'success' : 'error'" variant="tonal" rounded="lg" class="status-btn" @click="toggleStatus(p)">
                <v-icon start size="15">{{ p.Status === 'Active' ? 'mdi-check-circle' : 'mdi-close-circle' }}</v-icon>{{ p.Status }}
              </v-btn>
            </td>
            <td><v-chip size="small" variant="tonal" color="primary">{{ p.DDPCount || 0 }}</v-chip></td>
            <td><v-chip size="small" variant="tonal" color="teal">{{ p.SDDPCount || 0 }}</v-chip></td>
            <td>
              <v-chip v-if="p.InactiveDays > 0" size="small" label
                      :color="p.InactiveDays >= purgeAfterDays ? 'error' : p.InactiveDays >= purgeAfterDays / 2 ? 'warning' : 'grey'">
                {{ p.InactiveDays }} days
              </v-chip>
              <span v-else class="text-grey text-caption">—</span>
            </td>
            <td style="font-size:11px;white-space:nowrap">{{ fmtDate(p.LastActivityAt) }}</td>
            <td>
              <v-chip v-if="p.LastPurgeStatus" size="x-small" :color="purgeColor(p.LastPurgeStatus)" label>{{ p.LastPurgeStatus }}</v-chip>
              <span v-else class="text-grey text-caption">—</span>
            </td>
            <td style="font-size:11px;min-width:220px">
              <template v-if="p.PurgedAt">
                <div><strong>Approved:</strong> {{ p.PurgeApprovedBy || '—' }} · {{ fmtDate(p.PurgeApprovedAt) }}</div>
                <div class="text-grey" style="max-width:260px">“{{ p.PurgeApprovalComments || '—' }}”</div>
                <div><strong>Deleted:</strong> {{ p.PurgedBy }} · {{ fmtDate(p.PurgedAt) }}</div>
                <div class="text-grey">{{ p.PurgedDDPCount || 0 }} DDPs, {{ p.PurgedSDDPCount || 0 }} SDDPs</div>
              </template>
              <span v-else class="text-grey text-caption">Never purged</span>
            </td>
            <td style="white-space:nowrap">
              <v-btn icon size="x-small" color="primary" variant="tonal" title="Edit" class="mr-1" @click="openEdit(p)">
                <v-icon size="16">mdi-pencil</v-icon>
              </v-btn>
              <v-btn icon size="x-small" color="error" variant="tonal" title="Delete program" @click="openDelete(p)">
                <v-icon size="16">mdi-delete</v-icon>
              </v-btn>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Pagination -->
    <div v-if="filteredPrograms.length" class="d-flex align-center justify-end flex-wrap ga-3 mt-2">
      <span class="text-caption text-grey">Rows per page</span>
      <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
      <span class="text-caption text-grey">{{ pageFrom }}–{{ pageTo }} of {{ filteredPrograms.length }}</span>
      <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
    </div>

    <!-- Purge requests -->
    <div v-if="requests.length" class="mt-6">
      <div class="section-title mb-2"><v-icon size="18" color="error" class="mr-2">mdi-delete-sweep</v-icon>Purge Requests</div>
      <div class="tbl-wrap">
        <table class="tbl">
          <thead>
            <tr><th>Program</th><th>Status</th><th>Inactive Days</th><th>DDPs</th><th>SDDPs</th><th>Raised</th><th>Approved / Decided By</th><th>Comments</th><th>Deleted By</th><th>Actions</th></tr>
          </thead>
          <tbody>
            <tr v-for="r in requests" :key="r.Id">
              <td class="font-weight-bold" style="color:#005685">{{ r.ProgramName }} ({{ r.ProgramCode }})</td>
              <td><v-chip size="small" :color="purgeColor(r.Status)" label>{{ r.Status }}</v-chip></td>
              <td>{{ r.InactiveDays }}</td>
              <td>{{ r.DDPCount }}</td>
              <td>{{ r.SDDPCount }}</td>
              <td style="font-size:11px;white-space:nowrap">{{ fmtDate(r.CreatedAt) }}<div class="text-grey">{{ r.RequestedBy }}</div></td>
              <td style="font-size:11px">{{ r.DecidedBy || '—' }}<div v-if="r.DecidedAt" class="text-grey">{{ fmtDate(r.DecidedAt) }}</div></td>
              <td style="font-size:11px;max-width:220px">{{ r.DecisionComments || r.RequestComments || '—' }}</td>
              <td style="font-size:11px">{{ r.ExecutedBy || '—' }}<div v-if="r.ExecutedAt" class="text-grey">{{ fmtDate(r.ExecutedAt) }}</div></td>
              <td style="white-space:nowrap">
                <template v-if="r.Status === 'Pending'">
                  <v-btn size="x-small" color="error" variant="tonal" class="mr-1" title="Approve and purge" :disabled="!youAreApprover" @click="openDecision(r, 'approve')"><v-icon size="14">mdi-delete-forever</v-icon></v-btn>
                  <v-btn size="x-small" color="warning" variant="tonal" class="mr-1" title="Extend" :disabled="!youAreApprover" @click="openDecision(r, 'extend')"><v-icon size="14">mdi-clock-plus</v-icon></v-btn>
                  <v-btn size="x-small" color="success" variant="tonal" title="Reject - never purge" :disabled="!youAreApprover" @click="openDecision(r, 'reject')"><v-icon size="14">mdi-shield-check</v-icon></v-btn>
                </template>
                <v-btn v-else-if="r.Status === 'Approved'" size="x-small" color="error" variant="flat" :disabled="!youAreApprover" @click="openDecision(r, 'execute')">
                  <v-icon start size="14">mdi-delete-forever</v-icon>Execute Purge
                </v-btn>
                <span v-else class="text-caption text-grey">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- History -->
    <div class="mt-6">
      <div class="section-title mb-2"><v-icon size="18" color="grey" class="mr-2">mdi-history</v-icon>Program History (status, user group, purge)</div>
      <div class="d-flex align-center flex-wrap ga-3 mb-3">
        <v-text-field
          v-model="histSearch" placeholder="Search program, comments, user"
          prepend-inner-icon="mdi-magnify" density="compact" variant="outlined" hide-details clearable
          class="search-field"
        />
        <v-select v-model="histAction" :items="histActionItems" label="Action" density="compact" variant="outlined" hide-details class="action-filter" />
        <v-spacer />
        <span class="text-caption text-grey">{{ filteredHistory.length }} of {{ history.length }} entries</span>
      </div>
      <div class="tbl-wrap">
        <table class="tbl">
          <thead><tr><th>Program</th><th>Action</th><th>DDPs Deleted</th><th>SDDPs Deleted</th><th>Comments</th><th>User</th><th>Date</th></tr></thead>
          <tbody>
            <tr v-if="!history.length"><td colspan="7" class="text-center pa-4 text-grey">No history yet</td></tr>
            <tr v-else-if="!filteredHistory.length"><td colspan="7" class="text-center pa-4 text-grey">No history matches the filter</td></tr>
            <tr v-for="h in pagedHistory" :key="h.Id">
              <td class="font-weight-bold" style="color:#005685">{{ h.ProgramName || h.ProgramCode }} ({{ h.ProgramCode }})</td>
              <td><v-chip size="x-small" :color="historyColor(h.Action)" label>{{ h.Action }}</v-chip></td>
              <td>{{ h.DDPsDeleted }}</td>
              <td>{{ h.SDDPsDeleted }}</td>
              <td style="font-size:11px;max-width:260px">{{ h.Comments || '—' }}</td>
              <td style="font-size:11px">{{ h.PerformedBy }}</td>
              <td style="font-size:11px;white-space:nowrap">{{ fmtDate(h.PerformedAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="filteredHistory.length" class="d-flex align-center justify-end flex-wrap ga-3 mt-2">
        <span class="text-caption text-grey">Rows per page</span>
        <v-select v-model="histPageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
        <span class="text-caption text-grey">{{ histFrom }}–{{ histTo }} of {{ filteredHistory.length }}</span>
        <v-pagination v-model="histPage" :length="histPageCount" :total-visible="5" density="comfortable" size="small" />
      </div>
    </div>

    <!-- Create / edit -->
    <v-dialog v-model="dialog" max-width="520" persistent>
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">mdi-airplane</v-icon>{{ editing ? 'Edit Program' : 'Add Program' }}</v-card-title>
        <v-card-text class="pa-5">
          <v-text-field v-model="form.code" label="Program Code *" :disabled="!!editing" density="compact" variant="outlined" class="mb-3" />
          <v-text-field v-model="form.name" label="Program Name *" density="compact" variant="outlined" class="mb-3" />
          <v-text-field v-model="form.description" label="Description" density="compact" variant="outlined" />
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="dialog = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="saving" @click="save"><v-icon start size="16">mdi-content-save</v-icon>{{ editing ? 'Update' : 'Create' }}</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Delete program -->
    <v-dialog v-model="deleteDialog" max-width="480">
      <v-card v-if="deleteTarget" rounded="lg">
        <v-card-title class="pa-4" style="background:#fef2f2">
          <v-icon color="error" class="mr-2">mdi-delete</v-icon>
          <span class="text-error font-weight-bold">Delete Program</span>
        </v-card-title>
        <v-card-text class="pa-4">
          <div class="mb-3"><strong>{{ deleteTarget.Name }}</strong> ({{ deleteTarget.Code }})</div>
          <v-alert v-if="deleteBlocked" type="warning" variant="tonal" density="compact">
            This program still has {{ deleteTarget.DDPCount || 0 }} DDP(s) and {{ deleteTarget.SDDPCount || 0 }} SDDP(s).
            Set it Inactive and purge the data before deleting it.
          </v-alert>
          <template v-else>
            <v-alert type="error" variant="tonal" density="compact" class="mb-3">
              This permanently deletes the program, its user group and {{ deleteTarget.MemberCount || 0 }} membership(s).
              It cannot be undone. The audit history is kept.
            </v-alert>
            <v-checkbox v-model="deleteConfirm" color="error" density="compact" hide-details
                        :label="`Yes, permanently delete program ${deleteTarget.Code}`" />
          </template>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="deleteDialog = false">Cancel</v-btn>
          <v-btn color="error" variant="flat" :loading="saving" :disabled="deleteBlocked || !deleteConfirm" @click="confirmDelete">
            <v-icon start size="16">mdi-delete</v-icon>Delete
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Decision (approve / reject / extend / execute) -->
    <v-dialog v-model="decisionDialog" max-width="500">
      <v-card v-if="target" rounded="lg">
        <v-card-title class="pa-4" style="background:#fef2f2">
          <v-icon color="error" class="mr-2">mdi-delete-sweep</v-icon>
          <span class="text-error font-weight-bold">{{ decisionTitle }}</span>
        </v-card-title>
        <v-card-text class="pa-4">
          <div class="mb-3">
            <strong>Program:</strong> {{ target.ProgramName }} ({{ target.ProgramCode }})<br>
            <strong>DDPs:</strong> {{ target.DDPCount }} · <strong>SDDPs:</strong> {{ target.SDDPCount }} · <strong>Inactive:</strong> {{ target.InactiveDays }} days
          </div>
          <v-alert v-if="decisionAction === 'execute' || decisionAction === 'approve'" type="error" variant="tonal" density="compact" class="mb-3">
            <template v-if="decisionAction === 'approve'">Approving deletes all {{ target.DDPCount }} DDPs and {{ target.SDDPCount }} SDDPs of this program now.</template>
            <template v-else>This permanently deletes all DDPs and SDDPs of this program.</template>
            It cannot be undone. The program, its history and a purge summary are kept.
          </v-alert>
          <v-textarea v-model="decisionComments" :label="decisionAction === 'execute' ? 'Comments (optional)' : 'Approval comments *'" rows="3" density="compact" variant="outlined" class="mb-2" />
          <v-text-field v-if="decisionAction === 'extend'" v-model.number="extendDays" type="number" label="Extend by (days)" density="compact" variant="outlined" />
          <v-text-field v-if="decisionAction === 'execute' || decisionAction === 'approve'" v-model="confirmCode" :label="`Type ${target.ProgramCode} to confirm`" density="compact" variant="outlined" />
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="decisionDialog = false">Cancel</v-btn>
          <v-btn :color="decisionAction === 'reject' ? 'primary' : 'error'" variant="flat" :loading="saving" :disabled="!canSubmitDecision" @click="submitDecision">
            <v-icon start size="16">mdi-check</v-icon>Confirm
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <ProgramGroupDialog v-model="groupDialog" :program="groupProgram" @changed="loadAll" />

    <!-- PLM environments of a program -->
    <v-dialog v-model="envs.show" max-width="620" persistent>
      <v-card rounded="lg">
        <v-card-title class="pa-4 dlg-head"><v-icon class="mr-2" color="white">mdi-server-network</v-icon>PLM Environments — {{ envs.program?.Name }}</v-card-title>
        <v-card-text class="pa-4">
          <div class="text-body-2 mb-3">
            Choose the environments this program's users can pick on <b>Create Package</b> and the <b>SDDP</b> edit form.
            With none selected, the program can use every Active environment.
          </div>
          <v-progress-linear v-if="envs.loading" indeterminate color="primary" height="2" class="mb-2" />
          <div v-if="!envs.loading && !envs.list.length" class="text-grey text-center pa-4">No PLM environments are configured. Add them on the PLM Environments tab.</div>
          <div v-for="e in envs.list" :key="e.Id" class="env-row" :class="{ 'env-off': e.Status !== 'Active' }">
            <v-checkbox v-model="envs.selected" :value="e.Id" density="compact" hide-details color="primary" class="flex-grow-0" />
            <div class="flex-grow-1">
              <div class="font-weight-bold" style="color:#005685">{{ e.ServerName }}</div>
              <div class="text-caption text-grey" style="word-break:break-all">{{ e.ServerUrl || '—' }}</div>
            </div>
            <v-chip size="x-small" variant="tonal" color="primary" label class="mr-2">{{ e.Platform }}</v-chip>
            <v-chip size="x-small" :color="e.Status === 'Active' ? 'success' : 'grey'" variant="tonal" label>{{ e.Status }}</v-chip>
          </div>
          <div class="text-caption text-grey mt-2">
            {{ envs.selected.length ? `${envs.selected.length} selected` : 'None selected: all Active environments' }}.
            Inactive environments stay hidden from users even when selected. Existing packages keep their sources.
          </div>
          <v-alert v-if="envs.error" type="error" variant="tonal" density="compact" class="mt-3">{{ envs.error }}</v-alert>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-btn variant="text" :disabled="envs.saving || !envs.selected.length" @click="envs.selected = []">Clear all</v-btn>
          <v-spacer />
          <v-btn variant="outlined" :disabled="envs.saving" @click="envs.show = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="envs.saving" @click="saveEnvs"><v-icon start>mdi-content-save</v-icon>Save</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
    <PurgeApproversDialog v-model="approversDialog" :purge-after-days="purgeAfterDays" @changed="loadApprovers" />

    <v-snackbar v-model="snack" :color="snackColor" timeout="3000">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { showConfirm } from '../composables/useDialog.js'
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import ProgramGroupDialog from './ProgramGroupDialog.vue'
import PurgeApproversDialog from './PurgeApproversDialog.vue'

const purgeAfterDays = 180

// Program-Purge-Approvers: the sysadmins who get purge emails and decide purge requests
const approversDialog = ref(false)
const approverGroupName = ref('Program-Purge-Approvers')
const approverCount = ref(0)
const youAreApprover = ref(false)
async function loadApprovers () {
  try {
    const res = await authApi.get('/purge-approvers')
    approverGroupName.value = res.data?.data?.groupName || approverGroupName.value
    approverCount.value = (res.data?.data?.members || []).length
    youAreApprover.value = !!res.data?.data?.youAreApprover
  } catch { youAreApprover.value = false }
}
const groupDialog = ref(false)
const groupProgram = ref(null)
function openGroup (p) { groupProgram.value = p; groupDialog.value = true }

// ── PLM environments per program ──
const envs = reactive({ show: false, program: null, list: [], selected: [], loading: false, saving: false, error: '' })
async function openEnvs (p) {
  Object.assign(envs, { show: true, program: p, list: [], selected: [], loading: true, saving: false, error: '' })
  try {
    const res = await authApi.get(`/programs/${p.Id}/environments`)
    envs.list = res.data?.data?.environments || []
    envs.selected = envs.list.filter(e => Number(e.Linked) === 1).map(e => e.Id)
  } catch (e) {
    envs.error = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { envs.loading = false }
}
async function saveEnvs () {
  envs.saving = true; envs.error = ''
  try {
    await authApi.put(`/programs/${envs.program.Id}/environments`, { environmentIds: envs.selected })
    notify(`PLM environments of ${envs.program.Name} saved`)
    envs.show = false
    await loadAll()
  } catch (e) {
    envs.error = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { envs.saving = false }
}
function historyColor (a) {
  return { PURGE_EXECUTED: 'error', MEMBER_ADDED: 'success', MEMBER_REMOVED: 'warning', MEMBERS_AUTO_REMOVED: 'deep-orange', SET_INACTIVE: 'grey-darken-1', SET_ACTIVE: 'primary', PROGRAM_DELETED: 'error' }[a] || 'grey'
}
const loading = ref(false)
const saving = ref(false)
const programs = ref([])
const requests = ref([])
const history = ref([])
const dialog = ref(false)
const editing = ref(null)
const form = reactive({ code: '', name: '', description: '' })
const decisionDialog = ref(false)
const decisionAction = ref('approve')
const decisionComments = ref('')
const extendDays = ref(180)
const confirmCode = ref('')
const target = ref(null)
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

// Search, status filter and pagination for the programs table
const search = ref('')
const statusFilter = ref('All')
const page = ref(1)
const pageSize = ref(10)
const filteredPrograms = computed(() => {
  const q = (search.value || '').trim().toLowerCase()
  return programs.value.filter(p => {
    if (statusFilter.value !== 'All' && p.Status !== statusFilter.value) return false
    if (!q) return true
    return [p.Code, p.Name, p.Description, p.GroupName, p.Status]
      .some(v => String(v || '').toLowerCase().includes(q))
  })
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredPrograms.value.length / pageSize.value)))
const pagedPrograms = computed(() => filteredPrograms.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredPrograms.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredPrograms.value.length))
watch([search, statusFilter, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

// Program history: search, action filter, pagination
const histSearch = ref('')
const histAction = ref('All')
const histPage = ref(1)
const histPageSize = ref(10)
const histActionItems = computed(() => ['All', ...new Set(history.value.map(h => h.Action).filter(Boolean))])
const filteredHistory = computed(() => {
  const q = (histSearch.value || '').trim().toLowerCase()
  return history.value.filter(h => {
    if (histAction.value !== 'All' && h.Action !== histAction.value) return false
    if (!q) return true
    return [h.ProgramName, h.ProgramCode, h.Action, h.Comments, h.PerformedBy]
      .some(v => String(v || '').toLowerCase().includes(q))
  })
})
const histPageCount = computed(() => Math.max(1, Math.ceil(filteredHistory.value.length / histPageSize.value)))
const pagedHistory = computed(() => filteredHistory.value.slice((histPage.value - 1) * histPageSize.value, histPage.value * histPageSize.value))
const histFrom = computed(() => filteredHistory.value.length ? (histPage.value - 1) * histPageSize.value + 1 : 0)
const histTo = computed(() => Math.min(histPage.value * histPageSize.value, filteredHistory.value.length))
watch([histSearch, histAction, histPageSize], () => { histPage.value = 1 })
watch(histPageCount, n => { if (histPage.value > n) histPage.value = n })

// Delete program
const deleteDialog = ref(false)
const deleteTarget = ref(null)
const deleteConfirm = ref(false)
const deleteBlocked = computed(() => !!deleteTarget.value && ((deleteTarget.value.DDPCount || 0) > 0 || (deleteTarget.value.SDDPCount || 0) > 0))
function openDelete (p) { deleteTarget.value = p; deleteConfirm.value = false; deleteDialog.value = true }
async function confirmDelete () {
  saving.value = true
  try {
    await authApi.delete(`/programs/${deleteTarget.value.Id}`)
    notify(`Program ${deleteTarget.value.Code} deleted`)
    deleteDialog.value = false
    loadAll()
  } catch (e) { notify(errMsg(e), 'error') }
  finally { saving.value = false }
}

const totalDdp = computed(() => programs.value.reduce((s, p) => s + (p.DDPCount || 0), 0))
const totalSddp = computed(() => programs.value.reduce((s, p) => s + (p.SDDPCount || 0), 0))
const decisionTitle = computed(() => ({ approve: 'Approve and Purge', reject: 'Reject - Never Purge', extend: 'Extend Timeline', execute: 'Execute Purge' }[decisionAction.value]))
// Approve now deletes at once, so it needs comments AND the typed program code, like Execute
const canSubmitDecision = computed(() => {
  const codeOk = confirmCode.value.trim() === target.value?.ProgramCode
  if (decisionAction.value === 'execute') return codeOk
  if (decisionAction.value === 'approve') return codeOk && !!decisionComments.value.trim()
  return !!decisionComments.value.trim()
})

function notify (m, c = 'success') { snackMsg.value = m; snackColor.value = c; snack.value = true }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }
function fmtDate (d) { if (!d) return '—'; try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) } catch { return d } }
function purgeColor (s) { return { Pending: 'warning', Approved: 'success', Rejected: 'grey', Cancelled: 'grey', Extended: 'info', Completed: 'error' }[s] || 'grey' }

async function loadAll () {
  loading.value = true
  try {
    const [p, r, h] = await Promise.all([
      authApi.get('/programs'),
      authApi.get('/program-purge-requests').catch(() => ({ data: { data: [] } })),
      authApi.get('/program-purge-history').catch(() => ({ data: { data: [] } }))
    ])
    programs.value = p.data?.data || []
    requests.value = r.data?.data || []
    history.value = h.data?.data || []
  } catch (e) { notify('Failed to load programs: ' + errMsg(e), 'error') }
  finally { loading.value = false }
}

function openCreate () { editing.value = null; Object.assign(form, { code: '', name: '', description: '' }); dialog.value = true }
function openEdit (p) { editing.value = p; Object.assign(form, { code: p.Code, name: p.Name, description: p.Description || '' }); dialog.value = true }

async function save () {
  if (!form.code.trim() || !form.name.trim()) return notify('Code and name are required', 'error')
  saving.value = true
  try {
    if (editing.value) await authApi.put(`/programs/${editing.value.Id}`, form)
    else await authApi.post('/programs', form)
    notify(editing.value ? 'Program updated' : 'Program created')
    dialog.value = false
    loadAll()
  } catch (e) { notify(errMsg(e), 'error') }
  finally { saving.value = false }
}

async function toggleStatus (p) {
  const status = p.Status === 'Active' ? 'Inactive' : 'Active'
  if (status === 'Inactive' && !(await showConfirm(`Set ${p.Code} Inactive?\n\nAll ${p.MemberCount || 0} user(s) in ${p.GroupName || p.Name + '-User-Group'} will be removed automatically and lose access (recorded in history). After ${purgeAfterDays} inactive days a purge approval email is sent to sysadmins.`, { title: 'Set program inactive', okText: 'Set Inactive' }))) return
  try {
    await authApi.put(`/programs/${p.Id}/status`, { status })
    notify(`${p.Code} set to ${status}`)
    loadAll()
  } catch (e) { notify(errMsg(e), 'error') }
}

function openDecision (r, action) {
  target.value = r; decisionAction.value = action
  decisionComments.value = ''; extendDays.value = 180; confirmCode.value = ''
  decisionDialog.value = true
}

async function submitDecision () {
  saving.value = true
  try {
    if (decisionAction.value === 'execute') {
      const res = await authApi.post(`/program-purge-requests/${target.value.Id}/execute`, { comments: decisionComments.value })
      notify(res.data?.data?.message || 'Purge executed')
    } else {
      const res = await authApi.put(`/program-purge-requests/${target.value.Id}/decide`, {
        action: decisionAction.value, comments: decisionComments.value, extendDays: extendDays.value
      })
      notify(res.data?.message || `Purge request ${decisionAction.value}d`)
    }
    decisionDialog.value = false
    loadAll()
  } catch (e) { notify(errMsg(e), 'error') }
  finally { saving.value = false }
}

// Opened from the purge email link: show that request's decision dialog
async function openFromEmail () {
  const id = sessionStorage.getItem('vcpOpenPurge')
  if (!id) return
  sessionStorage.removeItem('vcpOpenPurge')
  const r = requests.value.find(x => String(x.Id).toLowerCase() === id.toLowerCase())
  if (!r) return notify('That purge request no longer exists.', 'warning')
  if (r.Status !== 'Pending') return notify(`This purge request is already ${r.Status}.`, 'info')
  if (!youAreApprover.value) return notify(`Only members of ${approverGroupName.value} can decide this request.`, 'warning')
  openDecision(r, 'approve')
}

onMounted(async () => { await Promise.all([loadAll(), loadApprovers()]); openFromEmail() })
</script>

<style scoped>
.programs-view { padding-bottom: 24px; }
.page-banner { display: flex; border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; flex: 1; align-items: center; justify-content: space-between; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; flex: 1; min-width: 0; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.75); }
.action-btn { color: #005685 !important; font-weight: 600; text-transform: none; }
.approver-btn { font-weight: 600; text-transform: none; }
.section-title { font-size: 14px; font-weight: 700; color: #1a1a2e; display: flex; align-items: center; }
.tbl-wrap { background: white; border-radius: 12px; box-shadow: 0 1px 4px rgba(0,0,0,.06); overflow-x: auto; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl-wide .tbl { min-width: 1280px; }
.tbl-wide .tbl tbody td { padding: 14px 14px; }
.tbl-wide .tbl thead th { padding: 12px 14px; }
.search-field { max-width: 380px; min-width: 260px; }
.page-size { max-width: 90px; }
.action-filter { max-width: 240px; min-width: 180px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 10px 12px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; white-space: nowrap; }
.tbl tbody td { padding: 10px 12px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
.tbl tbody tr:hover { background: #f0f6fb; }
.row-inactive { opacity: .6; }
.status-btn { text-transform: none !important; font-weight: 600; font-size: 12px !important; min-width: 90px; }
.dlg-head { background: linear-gradient(135deg, #003c5a, #005685); color: white; }
.env-row { display: flex; align-items: center; gap: 10px; padding: 6px 8px; border: 1px solid #eef1f4; border-radius: 8px; margin-bottom: 6px; }
.env-row:hover { background: #f0f6fb; }
.env-off { opacity: .6; }
.grp-link { color: #005685; font-weight: 600; text-decoration: underline; cursor: pointer; white-space: nowrap; }
.grp-link:hover { color: #0288d1; }
</style>
