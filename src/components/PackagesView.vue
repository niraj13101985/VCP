<template>
  <div class="packages-view">

    <!-- ── Banner ── -->
    <div class="page-banner mb-3">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap">
            <v-icon size="24" color="white">mdi-package-variant</v-icon>
          </div>
          <div class="banner-text">
            <div class="banner-title">Packages</div>
            <div class="banner-sub">Manage Digital Data Packages</div>
          </div>
          <div class="banner-stats">
            <div class="banner-stat">
              <div class="stat-value">{{ enrichedItems.length }}</div>
              <div class="stat-label">Total</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-blue">{{ countByStatus('draft') + countByStatus('preparing') }}</div>
              <div class="stat-label">In Process</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-green">{{ countByStatus('preparing') }}</div>
              <div class="stat-label">In Progress</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-amber">{{ countByStatus('review') }}</div>
              <div class="stat-label">In Review</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-teal">{{ countByStatus('ready') }}</div>
              <div class="stat-label">Ready</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-indigo">{{ countByStatus('sent') }}</div>
              <div class="stat-label">Sent</div>
            </div>
            <div class="banner-stat-divider" />
            <div class="banner-stat">
              <div class="stat-value stat-grey">{{ countByStatus('obsolete') }}</div>
              <div class="stat-label">Obsolete</div>
            </div>
          </div>
        </div>
        <div class="banner-actions">
          <v-btn v-if="canCreate" color="white" variant="flat" rounded="pill" size="large" class="create-btn" elevation="2" @click="$emit('create')">
            <v-icon start size="18">mdi-plus-circle</v-icon>Create New Package
          </v-btn>
          <v-btn v-if="can('package.compare')" color="white" variant="flat" rounded="pill" size="large" class="create-btn" elevation="2" :disabled="items.length < 2" title="Compare two packages or two revisions of one" @click="openCompare()">
            <v-icon start size="18">mdi-compare-horizontal</v-icon>Compare Packages
          </v-btn>
        </div>
      </div>
    </div>

    <!-- ── Status Tabs ── -->
    <div class="tabs-filters-row mb-2">
      <div class="status-tabs">
        <button
          v-for="tab in statusTabs"
          :key="tab.key"
          class="status-tab"
          :class="{ active: activeTab === tab.key }"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
          <span class="tab-count" :class="{ 'tab-count-active': activeTab === tab.key }">{{ tab.count }}</span>
        </button>
      </div>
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
          v-model="sortBy"
          :items="sortOptions"
          label="Sort"
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          class="filter-select-sm"
          bg-color="grey-lighten-4"
        />
        <v-checkbox
          v-model="draftsOnly"
          label="Drafts"
          density="compact"
          hide-details
          class="drafts-check"
      />
      </div>
    </div>

    <!-- ── Loading ── -->
    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded />

    <!-- ── Table Container (fills remaining height) ── -->
    <div class="pkg-table-wrapper">
      <div class="pkg-table">

        <!-- Sticky Header -->
        <div class="pkg-row pkg-header">
          <div class="pkg-col col-package">TITLE</div>
          <div class="pkg-col col-namerev">NAME</div>
          <div class="pkg-col col-namerev">REVISION</div>
          <div class="pkg-col col-owner">OWNER</div>
          <div class="pkg-col col-receiver">RECEIVER</div>
          <div class="pkg-col col-format">FORMAT</div>
          <div class="pkg-col col-status">MATURITY STATE</div>
          <div class="pkg-col col-created">CREATED</div>
          <div class="pkg-col col-updated">MODIFIED</div>
          <div class="pkg-col col-action">NEXT ACTION</div>
          <div class="pkg-col col-action">APPROVAL STATUS</div>
          <div class="pkg-col col-download">ACTIONS</div>
        </div>

        <!-- Scrollable Body -->
        <div class="pkg-body">
          <!-- Empty state -->
          <div v-if="!loading && filteredItems.length === 0" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-package-variant-closed</v-icon>
            <div class="text-grey">No packages found</div>
          </div>

          <!-- Rows -->
          <div
            v-for="(item, idx) in pagedItems"
            :key="item.id || idx"
            class="pkg-row pkg-data-row"
          >
            <div class="pkg-col col-package">
              <div class="d-flex align-center ga-3">
                <v-avatar size="36" color="grey-lighten-3" rounded="lg">
                  <v-icon size="20" color="primary">mdi-package-variant</v-icon>
                </v-avatar>
                <div class="pkg-title pkg-link" @click="$emit('open-detail', item)">{{ item.title || 'Untitled data package' }}</div>
              </div>
            </div>
            <div class="pkg-col col-namerev">{{ item.name || '-' }}</div>
            <div class="pkg-col col-namerev">{{ item.revision || '-' }}</div>
            <div class="pkg-col col-owner">{{ item.ownerName || '-' }}</div>
            <div class="pkg-col col-receiver">{{ item.receiver || '-' }}</div>
            <div class="pkg-col col-format">
              <template v-if="item.format && item.format !== '-'">
                <v-chip v-for="fmt in item.format.split(',')" :key="fmt" size="x-small" variant="outlined" color="grey-darken-1" label class="mr-1">{{ fmt.trim() }}</v-chip>
              </template>
              <span v-else class="text-grey">-</span>
            </div>
            <div class="pkg-col col-status">
              <span class="status-chip" :class="'status-' + item.statusKey">
                <span class="status-dot" :class="'dot-' + statusColor(item.statusKey)" />
                {{ item.statusLabel }}
              </span>
            </div>
            <div class="pkg-col col-created">{{ item.createdDate }}</div>
            <div class="pkg-col col-updated">{{ item.modifiedDate }}</div>
            <div class="pkg-col col-action">
              <v-btn
                v-if="item.statusKey === 'ready' && item.approvalStatus === 'approved'"
                size="small"
                color="primary"
                variant="tonal"
                rounded="lg"
                class="export-btn"
                :loading="item._exporting"
                @click.stop="exportToMFTS(item)"
              >
                <v-icon start size="15">mdi-export</v-icon>Export to MFTS
              </v-btn>
              <v-btn
                v-else-if="item.statusKey === 'sent'"
                size="small"
                color="orange"
                variant="tonal"
                rounded="lg"
                class="export-btn"
                :loading="item._exporting"
                @click.stop="reExchangeToMFTS(item)"
              >
                <v-icon start size="15">mdi-refresh</v-icon>Re-Exchange
              </v-btn>
              <button v-else-if="item.nextAction" class="action-link">
                {{ item.nextAction }} <v-icon size="14" class="ml-1">mdi-chevron-right</v-icon>
              </button>
            </div>
            <div class="pkg-col col-approval">
              <span class="status-chip" :class="'status-' + (item.approvalStatus || 'none')">
                <span class="status-dot" :class="'dot-' + approvalColor(item.approvalStatus)" />
                {{ item.approvalLabel || 'Not Started' }}
              </span>
            </div>
            <div class="pkg-col col-download">
              <v-btn
                v-if="(item.statusKey === 'ready' && item.approvalStatus === 'approved') || item.statusKey === 'sent'"
                size="x-small"
                color="primary"
                variant="tonal"
                rounded="lg"
                class="download-pkg-btn"
                :loading="item._downloading"
                @click.stop="downloadPackageZip(item)"
              >
                <v-icon start size="14">mdi-download</v-icon>Download
              </v-btn>
              <v-btn
                v-if="canRevisePkg(item)"
                size="x-small" color="success" variant="tonal" rounded="lg" class="mr-1"
                title="Create the next revision of this package as a new DDP"
                @click.stop="$emit('revise', item)"
              ><v-icon start size="14">mdi-source-branch-plus</v-icon>Revise</v-btn>
              <v-btn
                v-if="canDeletePkg(item)"
                icon size="x-small" variant="text" color="error"
                @click.stop="confirmDeletePkg(item)"
                title="Delete package"
                class="ml-1"
              ><v-icon size="16">mdi-delete-outline</v-icon></v-btn>
            </div>
          </div>

          <!-- Faint package icon behind the rows (only when there is data) -->
          <v-icon v-if="pagedItems.length > 0" class="pkg-watermark" color="primary" size="260">mdi-package-variant</v-icon>
        </div>
      </div>
      <!-- Sticky Footer -->
        <div class="pkg-footer" v-if="filteredItems.length > 0">
          <div class="text-grey text-body-2">{{ filteredItems.length }} package{{ filteredItems.length !== 1 ? 's' : '' }}</div>
          <div class="pg-controls">
            <span class="text-grey text-caption">Rows per page</span>
            <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
            <span class="text-grey text-caption">{{ pageFrom }}–{{ pageTo }} of {{ filteredItems.length }}</span>
            <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
          </div>
        </div>
    </div>

  </div>

  <v-snackbar v-model="exportSnack" :color="exportSnackColor" timeout="3000" location="bottom">{{ exportSnackMsg }}</v-snackbar>

  <!-- MFTS Export Progress Dialog -->
  <v-dialog v-model="mftsDialog" max-width="500" persistent :z-index="3500">
    <v-card rounded="lg">
      <v-card-title class="pa-4 d-flex align-center" style="background:linear-gradient(135deg,#003c5a,#005685);color:white">
        <v-icon class="mr-2" color="white">mdi-cloud-upload</v-icon>Export to MFTS
      </v-card-title>
      <v-card-text class="pa-5">
        <!-- Steps -->
        <div class="d-flex flex-column ga-3">
          <div class="d-flex align-center ga-3">
            <v-icon :color="mftsStep >= 1 ? 'success' : 'grey'" size="22">{{ mftsStep >= 1 ? 'mdi-check-circle' : 'mdi-circle-outline' }}</v-icon>
            <div>
              <div class="font-weight-bold" :class="mftsStep === 0 ? 'text-grey' : ''">Copying files to outbound folder</div>
              <div v-if="mftsStep === 0" class="text-caption text-grey">Waiting...</div>
              <div v-else-if="mftsStep >= 1" class="text-caption text-success">{{ mftsCopiedFiles.length }} file(s) copied</div>
            </div>
          </div>

          <div class="d-flex align-center ga-3">
            <v-progress-circular v-if="mftsStep === 1" indeterminate size="22" width="2" color="primary" />
            <v-icon v-else-if="mftsStep >= 2" :color="mftsSuccess ? 'success' : 'error'" size="22">{{ mftsSuccess ? 'mdi-check-circle' : 'mdi-close-circle' }}</v-icon>
            <v-icon v-else color="grey" size="22">mdi-circle-outline</v-icon>
            <div>
              <div class="font-weight-bold" :class="mftsStep < 1 ? 'text-grey' : ''">SFTP upload to MFTS server</div>
              <div v-if="mftsStep === 1" class="text-caption text-primary">Connecting and uploading via SFTP...</div>
              <div v-else-if="mftsStep >= 2 && mftsSuccess" class="text-caption text-success">Upload completed successfully</div>
              <div v-else-if="mftsStep >= 2 && !mftsSuccess" class="text-caption text-error">Upload failed</div>
              <div v-else class="text-caption text-grey">Waiting...</div>
            </div>
          </div>

          <div class="d-flex align-center ga-3">
            <v-icon :color="mftsStep >= 3 ? 'success' : 'grey'" size="22">{{ mftsStep >= 3 ? 'mdi-check-circle' : 'mdi-circle-outline' }}</v-icon>
            <div>
              <div class="font-weight-bold" :class="mftsStep < 2 ? 'text-grey' : ''">Promote to Exchange state</div>
              <div v-if="mftsStep >= 3" class="text-caption text-success">Package promoted to Exchange</div>
              <div v-else-if="mftsStep >= 2 && !mftsSuccess" class="text-caption text-error">Skipped — SFTP failed</div>
              <div v-else class="text-caption text-grey">Waiting...</div>
            </div>
          </div>
        </div>

        <!-- Error detail -->
        <v-alert v-if="mftsStep >= 2 && !mftsSuccess && mftsErrorDetail" type="error" variant="tonal" density="compact" class="mt-4" style="font-size:12px">
          {{ mftsErrorDetail }}
        </v-alert>

        <!-- Success detail -->
        <v-alert v-if="mftsStep >= 3 && mftsSuccess" type="success" variant="tonal" density="compact" class="mt-4">
          Package successfully sent to MFTS and promoted to Exchange state.
        </v-alert>
      </v-card-text>
      <v-card-actions class="pa-4">
        <v-spacer />
        <v-btn v-if="mftsStep >= 2" variant="flat" :color="mftsSuccess ? 'success' : 'error'" @click="closeMftsDialog">
          <v-icon start size="16">{{ mftsSuccess ? 'mdi-check' : 'mdi-close' }}</v-icon>
          {{ mftsSuccess ? 'Done' : 'Close' }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>

  <!-- Compare two packages / two revisions -->
  <SupplierCompareDialog kind="ddp" :dialog="showCompare" :items="items" :base-id="compareBaseId" @close="showCompare = false" />

  <!-- Delete Package Confirmation Dialog -->
  <v-dialog v-model="showDeleteConfirm" max-width="440" :z-index="3500">
    <v-card rounded="lg">
      <v-card-title class="pa-4 d-flex align-center" style="background:#d32f2f;color:white">
        <v-icon class="mr-2" color="white">mdi-delete-alert</v-icon>Delete Package
      </v-card-title>
      <v-card-text class="pa-5">
        <p>Are you sure you want to delete this package?</p>
        <div v-if="deleteTarget" class="mt-3 pa-3" style="background:#f5f5f5;border-radius:8px">
          <div class="font-weight-bold">{{ deleteTarget.name || deleteTarget.title }}</div>
          <div class="text-caption text-grey">{{ deleteTarget.statusLabel }} — {{ deleteTarget.ownerName || '-' }}</div>
        </div>
        <v-alert type="warning" variant="tonal" density="compact" class="mt-3">
          This action cannot be undone. All associated files, contents, routes, and history will be permanently removed.
        </v-alert>
      </v-card-text>
      <v-card-actions class="pa-4">
        <v-spacer />
        <v-btn variant="outlined" @click="showDeleteConfirm = false">Cancel</v-btn>
        <v-btn color="error" variant="flat" :loading="deleting" @click="doDeletePkg"><v-icon start size="16">mdi-delete</v-icon>Delete</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import SupplierCompareDialog from './SupplierCompareDialog.vue'
import { useRbac } from '../composables/useRbac.js'
import { authApi } from '../composables/useAuthApi.js'

const { can, isAdmin, role } = useRbac()
const canCreate = computed(() => can('package.create'))
const exportSnack = ref(false)
const exportSnackMsg = ref('')
const exportSnackColor = ref('success')

// Delete package
const showDeleteConfirm = ref(false)
const deleteTarget = ref(null)
const deleting = ref(false)

// MFTS export progress dialog
const mftsDialog = ref(false)
const mftsStep = ref(0)        // 0=idle, 1=copied, 2=sftp done, 3=promoted
const mftsSuccess = ref(false)
const mftsCopiedFiles = ref([])
const mftsErrorDetail = ref('')
const mftsExportingItem = ref(null)

const props = defineProps({
  items:   { type: Array, default: () => [] },
  loading: Boolean
})

const emit = defineEmits(['create', 'open-detail', 'revise', 'deleted'])

const searchQuery    = ref('')
const receiverFilter = ref(null)
const sortBy         = ref('Recently updated')
const draftsOnly     = ref(false)
const activeTab      = ref('inprocess')
const sortOptions    = ['Recently updated', 'Name A-Z', 'Name Z-A', 'Oldest first']

const enrichedItems = computed(() => {
  return props.items.map(raw => {
    const state = (raw.stateDisplay || raw.current || raw.state || '').toLowerCase()
    const title = raw.Title || raw.tree || raw.name || 'Untitled data package'

    let statusKey = 'draft', statusLabel = 'Draft', nextAction = 'Add Design Data'
    if (state === 'in work')                              { statusKey = 'preparing'; statusLabel = 'In Work';             nextAction = 'Generate Package Manifest' }
    else if (state === 'in approval')                     { statusKey = 'review';    statusLabel = 'In Approval';         nextAction = 'Awaiting Approval' }
    else if (state === 'released')                        { statusKey = 'ready';     statusLabel = 'Released';            nextAction = 'Send To Supplier(s)' }
    else if (state === 'exchange')                        { statusKey = 'sent';      statusLabel = 'Exchange';            nextAction = 'Re-Exchange' }
    else if (state === 'obsolete')                        { statusKey = 'obsolete';  statusLabel = 'Obsolete';            nextAction = '' }
    else if (state === 'frozen' || state === 'in review') { statusKey = 'review';    statusLabel = 'In Approval';         nextAction = 'Awaiting Approval' }

    return {
      ...raw, title, name: raw.name || '', revision: raw.revision || '',
      statusKey, statusLabel, nextAction,
      format: (raw['Export Formats'] || '').trim() || '-',
      receiver: raw.organization || raw.collabspace || raw.owner || '-',
      ownerName: raw.owner || '-',
      createdDate: formatShortDate(raw.originated || raw.modified || ''),
      modifiedDate: formatShortDate(raw.modified || raw.originated || ''),
      updatedAgo: formatTimeAgo(raw.modified || raw.originated || ''),
      approvalStatus: mapApprovalStatus(state),
      approvalLabel: mapApprovalLabel(state),
      _exporting: false,
      _downloading: false
    }
  })
})

const countByStatus = (key) => enrichedItems.value.filter(i => i.statusKey === key).length
const statusTabs = computed(() => [
  { key: 'inprocess',  label: 'In Process',         count: countByStatus('draft') + countByStatus('preparing') },
  { key: 'review',    label: 'In Review',    count: countByStatus('review') },
  { key: 'ready',     label: 'Ready For Exchange',        count: countByStatus('ready') },
  { key: 'sent',      label: 'Sent (Exchanged)',        count: countByStatus('sent') },
  { key: 'obsolete',  label: 'Obsolete',        count: countByStatus('obsolete') }
])

// Auto-select first non-empty tab when items load
let tabAutoSelected = false
watch(enrichedItems, (items) => {
  if (tabAutoSelected || !items.length) return
  tabAutoSelected = true
  const firstNonEmpty = statusTabs.value.find(t => t.count > 0)
  if (firstNonEmpty) activeTab.value = firstNonEmpty.key
})

const receiverOptions = computed(() => {
  const set = new Set(enrichedItems.value.map(i => i.receiver).filter(r => r && r !== '-'))
  return ['All receivers', ...Array.from(set).sort()]
})

const filteredItems = computed(() => {
  let r = [...enrichedItems.value]
  if (activeTab.value === 'inprocess') r = r.filter(i => i.statusKey === 'draft' || i.statusKey === 'preparing')
  else if (activeTab.value !== 'all') r = r.filter(i => i.statusKey === activeTab.value)
  if (searchQuery.value) { const q = searchQuery.value.toLowerCase(); r = r.filter(i => (i.title + i.name + i.revision).toLowerCase().includes(q)) }
  if (receiverFilter.value && receiverFilter.value !== 'All receivers') r = r.filter(i => i.receiver === receiverFilter.value)
  if (draftsOnly.value) r = r.filter(i => i.statusKey === 'draft')
  if (sortBy.value === 'Name A-Z') r.sort((a, b) => a.title.localeCompare(b.title))
  else if (sortBy.value === 'Name Z-A') r.sort((a, b) => b.title.localeCompare(a.title))
  else if (sortBy.value === 'Oldest first') r.sort((a, b) => new Date(a.modified || 0) - new Date(b.modified || 0))
  return r
})

// ── Pagination ──
const page = ref(1)
const pageSize = ref(10)
const pageCount = computed(() => Math.max(1, Math.ceil(filteredItems.value.length / pageSize.value)))
const pagedItems = computed(() => filteredItems.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredItems.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredItems.value.length))
watch([activeTab, searchQuery, receiverFilter, sortBy, draftsOnly, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

function statusColor (key) {
  return { draft: 'blue', preparing: 'green', review: 'orange', ready: 'teal', sent: 'indigo', obsolete: 'grey', attention: 'red' }[key] || 'grey'
}

function approvalColor (status) {
  return { pending: 'orange', approved: 'green', rejected: 'red', none: 'grey' }[status] || 'grey'
}

function mapApprovalStatus (state) {
  if (state === 'released') return 'approved'
  if (state === 'in approval' || state === 'in review' || state === 'frozen') return 'pending'
  if (state === 'obsolete') return 'none'
  return 'none'
}

function mapApprovalLabel (state) {
  if (state === 'released') return 'Approved'
  if (state === 'in approval' || state === 'in review' || state === 'frozen') return 'Pending'
  if (state === 'obsolete') return 'N/A'
  return 'Not Started'
}

function formatShortDate (dateStr) {
  if (!dateStr) return '-'
  try {
    const d = new Date(dateStr)
    if (isNaN(d)) return dateStr
    return d.toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true })
  } catch { return dateStr }
}

function formatTimeAgo (dateStr) {
  if (!dateStr) return '-'
  try {
    const d = new Date(dateStr); if (isNaN(d)) return dateStr
    const mins = Math.floor((Date.now() - d.getTime()) / 60000)
    if (mins < 1) return 'Just now'; if (mins < 60) return `${mins} min ago`
    const hrs = Math.floor(mins / 60); if (hrs < 24) return `${hrs} hr ago`
    const days = Math.floor(hrs / 24); if (days < 7) return `${days} day${days > 1 ? 's' : ''} ago`
    return d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' })
  } catch { return dateStr }
}

async function exportToMFTS (item) {
  // Open progress dialog
  mftsDialog.value = true
  mftsStep.value = 0
  mftsSuccess.value = false
  mftsCopiedFiles.value = []
  mftsErrorDetail.value = ''
  mftsExportingItem.value = item
  item._exporting = true

  try {
    const token = localStorage.getItem('authToken')

    // Step 1: Show "copying" (immediate)
    mftsStep.value = 0

    const res = await authApi.post(`/packages/${item.id}/export-mfts`, {
      exportedAt: new Date().toLocaleString('en-US', { year:'numeric', month:'2-digit', day:'2-digit', hour:'2-digit', minute:'2-digit', second:'2-digit', hour12:true })
    }, {
      headers: { Authorization: `Bearer ${token}` }
    })

    // Step 1 done: files copied
    const result = res.data?.data || res.data || {}
    mftsCopiedFiles.value = result.files || res.data?.files || []
    mftsStep.value = 1

    // Brief pause to show step 1 before jumping to result
    await new Promise(r => setTimeout(r, 300))

    if (result.success) {
      // Step 2: SFTP succeeded
      mftsStep.value = 2
      mftsSuccess.value = true
      await new Promise(r => setTimeout(r, 300))
      // Step 3: Promoted
      mftsStep.value = 3
      item.statusKey = 'sent'
      item.statusLabel = 'Exchange'
      item.nextAction = ''
      item.approvalStatus = 'approved'
    } else {
      mftsStep.value = 2
      mftsSuccess.value = false
      mftsErrorDetail.value = result.error || res.data?.error || 'Unknown error'
    }
  } catch (e) {
    const errData = e.response?.data?.data || e.response?.data || {}
    mftsCopiedFiles.value = errData.files || []
    if (mftsCopiedFiles.value.length > 0) mftsStep.value = 1
    mftsStep.value = 2
    mftsSuccess.value = false
    mftsErrorDetail.value = errData.detail || errData.error || e.message
  } finally {
    item._exporting = false
  }
}

function closeMftsDialog () {
  mftsDialog.value = false
}

async function reExchangeToMFTS (item) {
  mftsDialog.value = true
  mftsStep.value = 0
  mftsSuccess.value = false
  mftsCopiedFiles.value = []
  mftsErrorDetail.value = ''
  item._exporting = true

  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.post(`/packages/${item.id}/re-exchange`, {
      exportedAt: new Date().toLocaleString('en-US', { year:'numeric', month:'2-digit', day:'2-digit', hour:'2-digit', minute:'2-digit', second:'2-digit', hour12:true })
    }, {
      headers: { Authorization: `Bearer ${token}` }
    })

    const result = res.data?.data || res.data || {}
    mftsCopiedFiles.value = result.files || res.data?.files || []
    mftsStep.value = 1
    await new Promise(r => setTimeout(r, 300))

    if (result.success) {
      mftsStep.value = 2
      mftsSuccess.value = true
      await new Promise(r => setTimeout(r, 300))
      mftsStep.value = 3
    } else {
      mftsStep.value = 2
      mftsSuccess.value = false
      mftsErrorDetail.value = result.error || res.data?.error || 'Unknown error'
    }
  } catch (e) {
    const errData = e.response?.data?.data || e.response?.data || {}
    mftsCopiedFiles.value = errData.files || []
    if (mftsCopiedFiles.value.length > 0) mftsStep.value = 1
    mftsStep.value = 2
    mftsSuccess.value = false
    mftsErrorDetail.value = errData.detail || errData.error || e.message
  } finally {
    item._exporting = false
  }
}

async function downloadPackageZip (item) {
  item._downloading = true
  try {
    const res = await authApi.get(`/packages/${item.id}/download-zip`, { responseType: 'blob' })
    const url = window.URL.createObjectURL(new Blob([res.data]))
    const link = document.createElement('a')
    link.href = url
    link.setAttribute('download', `${item.name}_${(item.title || '').replace(/[^a-zA-Z0-9._-]/g, '_')}.zip`)
    document.body.appendChild(link)
    link.click()
    link.remove()
    window.URL.revokeObjectURL(url)
    exportSnackMsg.value = `${item.name} download started`
    exportSnackColor.value = 'success'
    exportSnack.value = true
  } catch (e) {
    exportSnackMsg.value = 'Download failed: ' + (e.response?.data?.error || e.message)
    exportSnackColor.value = 'error'
    exportSnack.value = true
  } finally {
    item._downloading = false
  }
}

// ── Compare two packages (or two revisions of one) ──
const showCompare = ref(false)
const compareBaseId = ref('')
function openCompare (baseId) { compareBaseId.value = baseId || ''; showCompare.value = true }
defineExpose({ openCompare })

// ── Revise: Released, Exchange and Obsolete packages that do not have a revision yet ──
function canRevisePkg (item) {
  if (!item) return false
  if (!['ready', 'sent', 'obsolete'].includes(item.statusKey)) return false
  if (item.nextRevisionName) return false
  return can('package.revise')
}

// ── Delete Package ──
// Draft, In Work: package owner / creator, leader, admin, sysadmin
// In Approval: admin and sysadmin only, and only if no approval route exists (checked on the server)
// Released, Exchange, Obsolete: nobody
function canDeletePkg (item) {
  if (!item) return false
  const sk = item.statusKey
  const userRole = role.value
  const isAdminOrSys = userRole === 'admin' || userRole === 'sysadmin'
  const currentUser = (localStorage.getItem('userFullName') || localStorage.getItem('userName') || '').toLowerCase()
  const ownerName = (item.ownerName || '').toLowerCase()
  const isOwner = currentUser && ownerName && currentUser === ownerName
  const isLeader = userRole === 'leader'

  if (sk === 'draft' || sk === 'preparing') {
    return isAdminOrSys || isOwner || isLeader
  }
  if (sk === 'review') {
    return isAdminOrSys
  }
  return false
}

function confirmDeletePkg (item) {
  deleteTarget.value = item
  showDeleteConfirm.value = true
}

async function doDeletePkg () {
  if (!deleteTarget.value) return
  deleting.value = true
  try {
    const token = localStorage.getItem('authToken')
    await authApi.delete(`/packages/${deleteTarget.value.id}`, {
      headers: { Authorization: `Bearer ${token}` }
    })
    exportSnackMsg.value = `${deleteTarget.value.name || deleteTarget.value.title} deleted successfully`
    exportSnackColor.value = 'success'
    exportSnack.value = true
    showDeleteConfirm.value = false
    deleteTarget.value = null
    // Notify parent to reload packages list
    emit('deleted')
  } catch (e) {
    exportSnackMsg.value = 'Delete failed: ' + (e.response?.data?.error || e.message)
    exportSnackColor.value = 'error'
    exportSnack.value = true
  } finally {
    deleting.value = false
  }
}
</script>

<style scoped>
/* ── Full-height layout ── */
.packages-view {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 88px);
  overflow: hidden;
}

/* ── Banner ── */
.page-banner {
  border-radius: 16px;
  padding: 0;
  position: relative;
  overflow: hidden;
  flex-shrink: 0;
  background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%);
}
.banner-bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.banner-bg::before {
  content: '';
  position: absolute;
  top: -60%;
  right: -8%;
  width: 320px;
  height: 320px;
  background: radial-gradient(circle, rgba(84,179,214,0.18) 0%, transparent 70%);
  border-radius: 50%;
}
.banner-bg::after {
  content: '';
  position: absolute;
  bottom: -50%;
  left: 15%;
  width: 220px;
  height: 220px;
  background: radial-gradient(circle, rgba(255,255,255,0.06) 0%, transparent 70%);
  border-radius: 50%;
}
.banner-content {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 20px 28px;
}
.banner-left {
  display: flex;
  align-items: center;
  gap: 16px;
}
.banner-icon-wrap {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: rgba(255,255,255,0.12);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.banner-text {
  margin-right: 24px;
}
.banner-title {
  font-size: 20px;
  font-weight: 700;
  color: white;
  line-height: 1.2;
}
.banner-sub {
  font-size: 12px;
  color: rgba(255,255,255,0.7);
  margin-top: 2px;
}
.banner-stats {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-left: 8px;
  padding-left: 24px;
  border-left: 1px solid rgba(255,255,255,0.15);
}
.banner-stat {
  text-align: center;
  min-width: 48px;
}
.stat-value {
  font-size: 20px;
  font-weight: 800;
  color: white;
  line-height: 1;
}
.stat-green { color: #a5d6a7; }
.stat-amber { color: #ffe082; }
.stat-blue { color: #90caf9; }
.stat-teal { color: #80deea; }
.stat-indigo { color: #b39ddb; }
.stat-grey { color: #bdbdbd; }
.stat-label {
  font-size: 10px;
  color: rgba(255,255,255,0.6);
  margin-top: 2px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  font-weight: 500;
}
.banner-stat-divider {
  width: 1px;
  height: 28px;
  background: rgba(255,255,255,0.12);
}
/* Create and Compare: stacked on the right, same width and look */
.banner-actions { display: flex; flex-direction: column; align-items: stretch; gap: 10px; flex-shrink: 0; }
.banner-actions .create-btn { width: 100%; justify-content: flex-start; }
.banner-actions .create-btn.v-btn--disabled { opacity: .55; }
.create-btn {
  color: #005685 !important;
  font-weight: 600;
  text-transform: none;
  letter-spacing: 0;
  padding: 0 24px !important;
  transition: transform 0.15s, box-shadow 0.15s;
}
.create-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 14px rgba(0,0,0,0.2) !important;
}

/* ── Status Tabs ── */
.status-tabs {
  display: flex;
  gap: 2px;
  border-bottom: 2px solid #eaeaea;
  flex-shrink: 0;
}
.status-tab {
  padding: 9px 16px;
  font-size: 13px;
  font-weight: 500;
  color: #777;
  background: none;
  border: none;
  cursor: pointer;
  position: relative;
  transition: color 0.15s, background 0.15s;
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  border-radius: 6px 6px 0 0;
}
.status-tab:hover { color: #333; background: rgba(0,86,133,0.04); }
.status-tab.active { color: #005685; font-weight: 600; background: rgba(0,86,133,0.06); }
.status-tab.active::after {
  content: '';
  position: absolute;
  bottom: -2px;
  left: 0;
  right: 0;
  height: 2.5px;
  background: linear-gradient(90deg, #005685, #0288d1);
  border-radius: 2px 2px 0 0;
}
.tab-count {
  font-size: 11px;
  font-weight: 600;
  background: #ececec;
  color: #777;
  padding: 1px 8px;
  border-radius: 10px;
  min-width: 22px;
  text-align: center;
  transition: all 0.15s;
}
.tab-count-active {
  background: linear-gradient(135deg, #e3f0fa, #d4e8f7);
  color: #005685;
}

/* ── Tabs + Filters Row ── */
.tabs-filters-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; border-bottom: 1px solid #e8ecf0; padding-bottom: 6px; }
.status-tabs { display: flex; gap: 2px; flex-shrink: 0; flex-wrap: wrap; }

/* ── Filters ── */
.filters-bar { display: flex; align-items: center; gap: 6px; flex-wrap: nowrap; margin-left: auto; }
.search-field { width: 300px; }
.search-field :deep(.v-field) { font-size: 11px; min-height: 30px; border-radius: 6px; }
.filter-select { max-width: 120px; flex-shrink: 0; }
.filter-select :deep(.v-field) { font-size: 11px; min-height: 30px; border-radius: 6px; }
.filter-select-sm { max-width: 110px; flex-shrink: 0; }
.filter-select-sm :deep(.v-field) { font-size: 11px; min-height: 30px; border-radius: 6px; }
.drafts-check { flex-shrink: 0; }
.drafts-check :deep(.v-label) { font-size: 11px; }

/* ── Table wrapper ── */
/* Fills all the space under the tabs, so the footer sits at the bottom of the page (same in Supplier Inbox) */
.pkg-table-wrapper {
  flex: 1;
  min-height: 380px;
  display: flex;
  flex-direction: column;
}
.pkg-table {
  flex: 1;
  min-height: 0;
  background: white;
  border-radius: 14px;
  box-shadow: 0 1px 6px rgba(0,0,0,0.06), 0 0 1px rgba(0,0,0,0.04);
  display: flex;
  flex-direction: column;
  overflow-x: auto;
  overflow-y: auto;
}

/* ── Grid row ── */
.pkg-row {
  display: grid;
  grid-template-columns: minmax(240px, 1.6fr) 140px 80px 100px 80px 110px 120px 150px 155px 170px 120px 90px;
  align-items: center;
  padding: 0 16px;
  min-height: 60px;
  min-width: 1620px;
}

/* ── Sticky header ── */
.pkg-header {
  border-bottom: 1px solid #e8e8e8;
  min-height: 42px;
  flex-shrink: 0;
  background: #fafbfc;
  position: sticky;
  top: 0;
  z-index: 2;
}
.pkg-header .pkg-col {
  font-size: 10px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.8px;
  color: #999;
}

/* ── Scrollable body ── */
/* No overflow here: the .pkg-table scrolls both ways, so rows are never clipped to the visible width */
.pkg-body { flex: 1; min-height: 0; position: relative; }
.pkg-watermark {
  position: absolute !important;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  opacity: 0.06;
  pointer-events: none;
  z-index: 0;
}

/* ── Data rows ── */
.pkg-data-row {
  border-bottom: 1px solid #f4f4f5;
  transition: background 0.12s;
  padding-top: 8px;
  padding-bottom: 8px;
}
.pkg-data-row { position: relative; z-index: 1; }
.pkg-data-row:nth-child(even) { background: rgba(250, 251, 252, 0.55); }
.pkg-data-row:last-child { border-bottom: none; }
.pkg-data-row:hover { background: #f0f6fb; }
.pkg-col { padding: 4px 8px; font-size: 13px; color: #333; white-space: nowrap; }
.col-package { overflow: hidden; min-width: 0; white-space: normal; }
.col-namerev { color: #555; font-size: 12px; font-weight: 500; }
.col-owner { color: #555; font-weight: 500; font-size: 12px; }
.col-receiver { color: #555; font-weight: 500; }
.col-created { color: #999; font-size: 11px; }
.col-updated { color: #999; font-size: 12px; }
.col-approval { font-size: 12px; }
.status-none { background: #f5f5f5; color: #999; } .dot-grey { background: #999; }
.status-pending { background: #fef7e0; color: #e37400; } .dot-orange { background: #e37400; }
.status-approved { background: #e6f4ea; color: #1e8e3e; } .dot-green { background: #1e8e3e; }
.status-rejected { background: #fce8e6; color: #d93025; } .dot-red { background: #d93025; }
.pkg-title { font-weight: 600; font-size: 13px; color: #1a1a2e; line-height: 1.3; word-break: break-word; }
/* Title is the hyperlink (always underlined); "Name - Revision" below it is plain text */
.pkg-link { color: #005685; cursor: pointer; text-decoration: underline; }
.pkg-link:hover { color: #0288d1; }
.pkg-subtitle { font-size: 11px; color: #aaa; margin-top: 1px; word-break: break-word; }

/* ── Status Chips ── */
.status-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  font-weight: 600;
  padding: 4px 12px;
  border-radius: 14px;
  white-space: nowrap;
}
.status-dot { width: 7px; height: 7px; border-radius: 50%; flex-shrink: 0; }
.status-draft     { background: #e8f0fe; color: #1a73e8; } .dot-blue   { background: #1a73e8; }
.status-preparing { background: #e6f4ea; color: #1e8e3e; } .dot-green  { background: #1e8e3e; }
.status-review    { background: #fef7e0; color: #e37400; } .dot-orange { background: #e37400; }
.status-ready     { background: #e0f7fa; color: #00838f; } .dot-teal   { background: #00838f; }
.status-sent      { background: #e8eaf6; color: #3949ab; } .dot-indigo { background: #3949ab; }
.status-obsolete  { background: #f1f1f1; color: #666; }    .dot-grey   { background: #999; }
.status-attention { background: #fce8e6; color: #d93025; } .dot-red    { background: #d93025; }

/* ── Action Link ── */
/* Next Action text wraps onto a second line instead of being cut off */
.col-action { white-space: normal; overflow: visible; }
.action-link {
  display: inline-flex;
  align-items: center;
  text-align: left;
  white-space: normal;
  line-height: 1.3;
  color: #666;
  font-size: 12px;
  font-weight: 500;
  background: none;
  border: none;
  cursor: pointer;
  padding: 4px 0;
  transition: color 0.15s;
}
.action-link:hover { color: #005685; }
.export-btn { text-transform: none !important; font-weight: 600; font-size: 11px !important; letter-spacing: 0; }
.col-download { text-align: center; }
.download-pkg-btn { text-transform: none !important; font-weight: 600; font-size: 11px !important; letter-spacing: 0; }

/* ── Empty ── */
.pkg-empty { padding: 48px 20px; text-align: center; display: flex; flex-direction: column; align-items: center; }

/* ── Sticky footer ── */
.pkg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 24px;
  border-top: 1px solid #f0f0f0;
  flex-shrink: 0;
  background: #fafbfc;
  font-size: 12px;
  border-radius: 14px;
  flex-wrap: wrap;
  gap: 8px;
}
.pg-controls { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.page-size { width: 84px; }
.page-size :deep(.v-field) { font-size: 12px; }

@media (max-width: 960px) {
  .pkg-row { grid-template-columns: 1fr 100px 120px 90px 80px; }
  .col-format, .col-action, .col-owner, .col-created, .col-approval, .col-namerev { display: none; }
  .filters-bar { flex-direction: column; align-items: stretch; }
  .search-field, .filter-select { max-width: 100%; }
  .banner-stats { display: none; }
  .banner-content { flex-direction: column; align-items: flex-start; gap: 12px; }
}
</style>
