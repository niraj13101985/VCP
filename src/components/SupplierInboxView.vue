<template>
  <div class="supplier-view">
    <!-- Banner -->
    <div class="page-banner mb-3">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-inbox-arrow-down</v-icon></div>
          <div class="banner-text">
            <div class="banner-title">Supplier Inbox</div>
            <div class="banner-sub">Supplier Data Packages</div>
          </div>
          <div class="banner-stats">
            <div class="banner-stat"><div class="stat-value">{{ items.length }}</div><div class="stat-label">Total</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-amber">{{ cntStatus('Pending') }}</div><div class="stat-label">Pending</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-cyan">{{ cntStatus('In Review') }}</div><div class="stat-label">In Review</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-teal">{{ cntStatus('Ready For Import') }}</div><div class="stat-label">Ready For Import</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-green">{{ cntStatus('Imported') }}</div><div class="stat-label">Imported</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-red">{{ cntStatus('Rejected') }}</div><div class="stat-label">Rejected</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-orange">{{ cntStatus('Failed') }}</div><div class="stat-label">Failed</div></div>
          </div>
        </div>
        <div class="banner-actions">
          <v-btn v-if="canCreate" color="white" variant="flat" rounded="pill" size="large" class="create-btn" elevation="2" @click="showCreate = true">
            <v-icon start size="18">mdi-plus-circle</v-icon>Create New Supplier Package
          </v-btn>
          <v-btn v-if="can('supplier.compare')" color="white" variant="flat" rounded="pill" size="large" class="create-btn" elevation="2" :disabled="items.length < 2" title="Compare two supplier packages or two revisions of one" @click="openCompare()">
            <v-icon start size="18">mdi-compare-horizontal</v-icon>Compare Supplier Packages
          </v-btn>
        </div>
      </div>
    </div>

    <!-- Status Tabs + Filters -->
    <div class="tabs-filters-row mb-2">
      <div class="status-tabs">
        <button v-for="tab in tabs" :key="tab.key" class="status-tab" :class="{ active: activeTab === tab.key }" @click="activeTab = tab.key">
          {{ tab.label }} <span class="tab-count" :class="{ 'tab-count-active': activeTab === tab.key }">{{ tab.count }}</span>
        </button>
      </div>
      <div class="filters-bar">
        <v-text-field v-model="searchQuery" placeholder="Search..." prepend-inner-icon="mdi-magnify" density="compact" variant="solo-filled" flat hide-details clearable class="search-field" bg-color="grey-lighten-4" />
        <v-select v-model="senderFilter" :items="senderOptions" label="Sender" density="compact" variant="solo-filled" flat hide-details clearable class="filter-select" bg-color="grey-lighten-4" />
        <v-select v-model="sortBy" :items="sortOptions" label="Sort" density="compact" variant="solo-filled" flat hide-details class="filter-select-sm" bg-color="grey-lighten-4" />
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Table Container (fills remaining height) -->
    <div class="pkg-table-wrapper">
      <div class="pkg-table">

        <!-- Sticky Header -->
        <div class="pkg-row pkg-header">
          <div class="pkg-col col-name">TITLE</div>
          <div class="pkg-col col-namerev">NAME</div>
          <div class="pkg-col col-namerev">REVISION</div>
          <div class="pkg-col col-sender">SENDER</div>
          <div class="pkg-col col-owner">OWNER</div>
          <div class="pkg-col col-created">CREATED</div>
          <div class="pkg-col col-modified">MODIFIED</div>
          <div class="pkg-col col-pkgfile">PACKAGE FILE</div>
          <div class="pkg-col col-srcfiles">SOURCE FILES</div>
          <div class="pkg-col col-mffiles">MANIFEST FILES</div>
          <div class="pkg-col col-app">CONSUMING APP</div>
          <div class="pkg-col col-status">STATUS</div>
          <div class="pkg-col col-actions">ACTIONS</div>
        </div>

        <!-- Scrollable Body -->
        <div class="pkg-body">
          <div v-if="filtered.length === 0 && !loading" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-inbox-arrow-down</v-icon>
            <div class="text-grey">No supplier packages found</div>
          </div>

          <div
            v-for="(item, idx) in pagedItems"
            :key="item.Id || idx"
            class="pkg-row pkg-data-row"
            @click="openDetail(item)"
            style="cursor:pointer"
          >
            <div class="pkg-col col-name">
              <div class="d-flex align-center ga-2">
                <v-avatar size="28" color="grey-lighten-3" rounded="lg"><v-icon size="16" color="primary">mdi-inbox-arrow-down</v-icon></v-avatar>
                <div class="pkg-title pkg-link">{{ item.Title }}</div>
              </div>
            </div>
            <div class="pkg-col col-namerev">{{ item.Name || '-' }}</div>
            <div class="pkg-col col-namerev">{{ item.Revision || '-' }}</div>
            <div class="pkg-col col-sender">{{ item.Sender || '-' }}</div>
            <div class="pkg-col col-owner">{{ item.OwnerFullName || item.Owner || '-' }}</div>
            <div class="pkg-col col-created">{{ fmtDate(item.CreatedAt) }}</div>
            <div class="pkg-col col-modified">{{ fmtDate(item.UpdatedAt) }}</div>
            <div class="pkg-col col-pkgfile">{{ item.PackageFileName || '-' }}</div>
            <div class="pkg-col col-srcfiles">{{ item.SourceFiles || '-' }}</div>
            <div class="pkg-col col-mffiles">{{ item.ManifestFiles || '-' }}</div>
            <div class="pkg-col col-app">{{ item.ConsumingApp || '-' }}</div>
            <div class="pkg-col col-status">
              <v-chip size="x-small" :color="statusColor(item.ImportStatus)" variant="flat" label>{{ item.ImportStatus }}</v-chip>
              <v-menu v-if="item.ImportStatus === 'Ready For Import'" location="bottom end">
                <template #activator="{ props: mp }">
                  <v-btn v-bind="mp" icon size="x-small" variant="text" color="primary" class="ml-1"><v-icon size="16">mdi-import</v-icon></v-btn>
                </template>
                <v-list density="compact" nav min-width="280">
                  <v-list-subheader>Import Actions</v-list-subheader>
                  <v-list-item prepend-icon="mdi-auto-fix" title="3DXML Auto Import" @click="doImportAction(item, '3DXML Auto Import')" />
                  <v-list-item prepend-icon="mdi-hand-pointing-right" title="3DXML Manually Imported" @click="doImportAction(item, '3DXML Manually Imported')" />
                  <v-list-item prepend-icon="mdi-file-cad-box" title="MDZIP/Other Manually Imported" @click="doImportAction(item, 'MDZIP/Other Manually Imported')" />
                </v-list>
              </v-menu>
            </div>
            <div class="pkg-col col-actions">
              <v-btn
                v-if="canDeleteItem(item)"
                icon size="x-small" variant="text" color="error"
                @click.stop="confirmDelete(item)"
                title="Delete package"
              ><v-icon size="16">mdi-delete-outline</v-icon></v-btn>
            </div>
          </div>

          <!-- Faint inbox icon behind the rows (only when there is data) -->
          <v-icon v-if="pagedItems.length > 0" class="pkg-watermark" color="primary" size="260">mdi-inbox-arrow-down</v-icon>
        </div>
        </div>
        <!-- Sticky Footer (between vertical scroll and horizontal scrollbar) -->
        <div class="pkg-footer" v-if="filtered.length > 0">
          <div class="text-grey text-body-2">{{ filtered.length }} package{{ filtered.length !== 1 ? 's' : '' }}</div>
          <div class="pg-controls">
            <span class="text-grey text-caption">Rows per page</span>
            <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
            <span class="text-grey text-caption">{{ pageFrom }}–{{ pageTo }} of {{ filtered.length }}</span>
            <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
          </div>
        </div>
    </div>

    <!-- Detail Dialog -->
    <SupplierDetailDialog :dialog="showDetail" :pkg="selectedPkg" @close="closeDetail" @updated="loadData" @compare="id => { closeDetail(); openCompare(id) }" />

    <!-- Compare two SDDPs / two revisions -->
    <SupplierCompareDialog :dialog="showCompare" :items="items" :base-id="compareBaseId" @close="showCompare = false" />

    <!-- Create Dialog -->
    <v-dialog v-model="showCreate" max-width="680" persistent :z-index="2500">
      <v-card rounded="lg">
        <v-toolbar color="secondary" density="compact" flat>
          <v-icon class="ml-3" color="white">mdi-inbox-arrow-down</v-icon>
          <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Create New Supplier Package</v-toolbar-title>
          <v-spacer />
          <v-btn icon color="white" size="small" @click="resetForm(); showCreate = false"><v-icon>mdi-close</v-icon></v-btn>
        </v-toolbar>
        <v-card-text class="pa-5">

          <!-- Step 1: Upload ZIP (always visible) -->
          <div class="text-subtitle-2 font-weight-bold mb-2"><v-icon size="16" class="mr-1" color="primary">mdi-upload</v-icon>Step 1: Upload Package File (.zip only) *</div>
          <v-file-input
            v-model="form.zipFile"
            label="Select or drag a .zip file"
            accept=".zip"
            density="compact"
            variant="outlined"
            prepend-icon="mdi-folder-zip"
            show-size
            :rules="[v => !!v || 'Package file is required', v => !v || v.name?.endsWith('.zip') || 'Only .zip']"
            :loading="parsing"
            :disabled="parsing"
            @update:model-value="onZipUploadAndParse"
          />

          <!-- Parsing progress -->
          <v-progress-linear v-if="parsing" indeterminate color="primary" height="3" rounded class="mb-3" />

          <!-- Parse result card -->
          <v-alert v-if="parseResult && !parsing" type="success" variant="tonal" density="compact" class="mb-4" rounded="lg">
            <div class="font-weight-bold">✅ ZIP parsed successfully</div>
            <div class="text-caption mt-1">
              {{ parseResult.manifestCount }} manifest file(s), {{ parseResult.fileCount }} source file(s) found.
              {{ parseResult.consumingApp ? 'App: ' + parseResult.consumingApp : '' }}
              {{ parseResult.sender !== 'Unknown Supplier' ? '| Sender: ' + parseResult.sender : '' }}
            </div>
          </v-alert>
          <v-alert v-if="parseError" type="error" variant="tonal" density="compact" class="mb-4" closable @click:close="parseError = ''">{{ parseError }}</v-alert>

          <!-- Step 2: Form fields (only enabled after parse) -->
          <fieldset :disabled="!parseResult" style="border:none;padding:0;margin:0" :style="{ opacity: parseResult ? 1 : 0.4 }">
            <div class="text-subtitle-2 font-weight-bold mb-2 mt-2"><v-icon size="16" class="mr-1" color="primary">mdi-form-textbox</v-icon>Step 2: Review & Edit Package Details</div>
            <v-form ref="formRef">
              <v-row dense>
                <v-col cols="8"><v-text-field v-model="form.title" label="Title *" density="compact" variant="outlined" :rules="[v => !!v || 'Required']" /></v-col>
                <v-col cols="4"><v-text-field v-model="form.revision" label="Revision" density="compact" variant="outlined" /></v-col>
                <v-col cols="6"><v-text-field v-model="form.packageFileName" label="Package File Name" density="compact" variant="outlined" disabled /></v-col>
                <v-col cols="6"><v-select v-model="form.sender" label="Sender *" :items="formOptions.supplierOrg" density="compact" variant="outlined" :rules="[v => !!v || 'Required']" /></v-col>
                <v-col cols="12"><v-select v-model="form.reviewType" :items="reviewTypes" label="To Review User Group" density="compact" variant="outlined" clearable no-data-text="No active Approval groups in this program" /></v-col>
                <v-col cols="12"><v-select v-model="form.consumingApp" label="Consuming Application" :items="formOptions.consumingApp" density="compact" variant="outlined" multiple chips /></v-col>
                <v-col v-if="parseResult?.manifestFiles" cols="12">
                  <v-text-field :model-value="parseResult.manifestFiles" label="Manifest Files (from ZIP)" density="compact" variant="outlined" disabled prepend-inner-icon="mdi-file-xml-box" />
                </v-col>
                <v-col v-if="parseResult?.sourceFiles" cols="12">
                  <v-text-field :model-value="parseResult.sourceFiles" label="Source Files (from ZIP)" density="compact" variant="outlined" disabled prepend-inner-icon="mdi-file-multiple" />
                </v-col>
              </v-row>
            </v-form>
          </fieldset>
        </v-card-text>
        <v-divider />
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="resetForm(); showCreate = false">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="creating" :disabled="!parseResult" @click="doCreate"><v-icon start>mdi-check</v-icon>Create</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Delete Confirmation Dialog -->
    <v-dialog v-model="showDeleteConfirm" max-width="440" :z-index="3000">
      <v-card rounded="lg">
        <v-card-title class="pa-4 d-flex align-center" style="background:#d32f2f;color:white">
          <v-icon class="mr-2" color="white">mdi-delete-alert</v-icon>Delete Supplier Package
        </v-card-title>
        <v-card-text class="pa-5">
          <p>Are you sure you want to delete this supplier package?</p>
          <div v-if="deleteTarget" class="mt-3 pa-3" style="background:#f5f5f5;border-radius:8px">
            <div class="font-weight-bold">{{ deleteTarget.Name }}</div>
            <div class="text-caption text-grey">{{ deleteTarget.Title }} — {{ deleteTarget.Sender || 'Unknown' }}</div>
          </div>
          <v-alert type="warning" variant="tonal" density="compact" class="mt-3">
            This action cannot be undone. All associated files and history will be permanently removed.
          </v-alert>
        </v-card-text>
        <v-card-actions class="pa-4">
          <v-spacer />
          <v-btn variant="outlined" @click="showDeleteConfirm = false">Cancel</v-btn>
          <v-btn color="error" variant="flat" :loading="deleting" @click="doDelete"><v-icon start size="16">mdi-delete</v-icon>Delete</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <v-snackbar v-model="snack" :color="snackColor" timeout="3000" location="bottom">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { useRbac } from '../composables/useRbac.js'
import { formOptions, loadFormOptions } from '../composables/useFormOptions.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'
import SupplierDetailDialog from './SupplierDetailDialog.vue'
import SupplierCompareDialog from './SupplierCompareDialog.vue'

const { can, isAdmin, role } = useRbac()
loadFormOptions()
const canCreate = computed(() => can('supplier.create'))

const items = ref([])
const loading = ref(false)
const showCreate = ref(false)
const showDetail = ref(false)
const selectedPkg = ref(null)
const creating = ref(false)
const parsing = ref(false)
const parseResult = ref(null)
const parseError = ref('')
const formRef = ref(null)
const activeTab = ref('Pending')
const searchQuery = ref('')
const senderFilter = ref(null)
const sortBy = ref('Recently updated')
const sortOptions = ['Recently updated', 'Name A-Z', 'Name Z-A', 'Oldest first']
const showDeleteConfirm = ref(false)
const deleteTarget = ref(null)
const deleting = ref(false)
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const form = reactive({ title: '', revision: 'A', zipFile: null, packageFileName: '', consumingApp: [], sender: '', reviewType: '' })

// Review Type options: active Approval user groups of the current program
const reviewTypes = ref([])
async function loadReviewTypes () {
  try {
    const res = await authApi.get('/groups/type/Review')
    reviewTypes.value = (res.data?.data || []).map(g => g.Name)
  } catch { reviewTypes.value = [] }
}

async function onZipUploadAndParse (file) {
  form.packageFileName = file?.name || ''
  parseResult.value = null
  parseError.value = ''

  if (!file || !file.name?.endsWith('.zip')) return

  parsing.value = true
  try {
    const formData = new FormData()
    formData.append('zipFile', file)
    const token = localStorage.getItem('authToken')
    const res = await authApi.post('/supplier-packages/parse-zip', formData, {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' }
    })
    const data = res.data?.data
    if (data) {
      parseResult.value = data
      // Auto-fill form fields from parsed data
      form.title = data.title || 'Supplier DDP Import'
      form.packageFileName = data.fileName || file.name

      // Auto-detect sender
      if (data.sender && data.sender !== 'Unknown Supplier') {
        const senderMap = { 'JAXA': 'JAXA', 'KHI': 'KHI', 'MHI': 'MHI', 'SUBARU': 'SUBARU' }
        const matched = Object.keys(senderMap).find(k => data.sender.toUpperCase().includes(k))
        if (matched) form.sender = senderMap[matched]
      }

      // Auto-fill consuming apps
      if (data.consumingApp) {
        const appMap = { '3DX': '3DX 2026x', 'MCS': 'MCS 2026x', 'DOORS': 'DOORS', 'STEP': 'STEP', 'CONTROL': 'SC CONTROL TOWER SYSTEM', 'FT': 'FT' }
        const apps = data.consumingApp.split(',').map(a => a.trim())
        const matched = []
        for (const app of apps) {
          for (const [key, val] of Object.entries(appMap)) {
            if (app.toUpperCase().includes(key) && !matched.includes(val)) matched.push(val)
          }
        }
        if (matched.length > 0) form.consumingApp = matched
      }
    }
  } catch (e) {
    parseError.value = 'Failed to parse ZIP: ' + (e.response?.data?.error || e.message)
  } finally {
    parsing.value = false
  }
}

function resetForm () {
  Object.assign(form, { title: '', revision: 'A', zipFile: null, packageFileName: '', consumingApp: [], sender: '', reviewType: '' })
  parseResult.value = null
  parseError.value = ''
  formRef.value?.reset()
}

const cntStatus = (s) => items.value.filter(i => i.ImportStatus === s).length

const senderOptions = computed(() => {
  const set = new Set(items.value.map(i => i.Sender).filter(Boolean))
  return ['All senders', ...Array.from(set).sort()]
})

const tabs = computed(() => [
  { key: 'Pending', label: 'Pending', count: cntStatus('Pending') },
  { key: 'In Review', label: 'In Review', count: cntStatus('In Review') },
  { key: 'Ready For Import', label: 'Ready For Import', count: cntStatus('Ready For Import') },
  { key: 'Imported', label: 'Imported', count: cntStatus('Imported') },
  { key: 'Rejected', label: 'Rejected', count: cntStatus('Rejected') },
  { key: 'Failed', label: 'Failed', count: cntStatus('Failed') }
])

const filtered = computed(() => {
  let result = [...items.value]
  result = result.filter(i => i.ImportStatus === activeTab.value)
  if (searchQuery.value) {
    const q = searchQuery.value.toLowerCase()
    result = result.filter(i => (i.Title + i.Name + (i.Sender || '')).toLowerCase().includes(q))
  }
  if (senderFilter.value && senderFilter.value !== 'All senders') result = result.filter(i => i.Sender === senderFilter.value)
  if (sortBy.value === 'Name A-Z') result.sort((a, b) => (a.Title || '').localeCompare(b.Title || ''))
  else if (sortBy.value === 'Name Z-A') result.sort((a, b) => (b.Title || '').localeCompare(a.Title || ''))
  else if (sortBy.value === 'Oldest first') result.sort((a, b) => new Date(a.CreatedAt || 0) - new Date(b.CreatedAt || 0))
  return result
})

// ── Pagination ──
const page = ref(1)
const pageSize = ref(10)
const pageCount = computed(() => Math.max(1, Math.ceil(filtered.value.length / pageSize.value)))
const pagedItems = computed(() => filtered.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filtered.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filtered.value.length))
watch([activeTab, searchQuery, senderFilter, sortBy, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

function openDetail (item) {
  selectedPkg.value = item
  showDetail.value = true
}

const showCompare = ref(false)
const compareBaseId = ref('')
function openCompare (baseId) { compareBaseId.value = baseId || ''; showCompare.value = true }

function closeDetail () {
  showDetail.value = false
  loadData()
}

async function doImportAction (item, actionType) {
  if (!item) return
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/supplier-packages/${item.Id}`, {
      importStatus: 'Imported',
      rejectionComment: `Import method: ${actionType}`
    }, { headers: { Authorization: `Bearer ${token}` } })
    await loadData()
  } catch (e) {
    console.error('Import action failed:', e.message)
  }
}

async function loadData () {
  loading.value = true
  try {
    const res = await authApi.get('/supplier-packages')
    items.value = res.data?.data || []
  } catch { /* ignore */ }
  finally { loading.value = false }
}

async function doCreate () {
  const { valid } = await formRef.value.validate()
  if (!valid) return
  creating.value = true
  try {
    const token = localStorage.getItem('authToken')
    const fd = new FormData()
    fd.append('title', form.title)
    fd.append('revision', form.revision)
    fd.append('consumingApp', Array.isArray(form.consumingApp) ? form.consumingApp.join(',') : form.consumingApp)
    fd.append('sender', form.sender)
    if (form.reviewType) fd.append('reviewType', form.reviewType)
    if (parseResult.value?.sourceFiles) fd.append('sourceFiles', parseResult.value.sourceFiles)
    if (parseResult.value?.manifestFiles) fd.append('manifestFiles', parseResult.value.manifestFiles)
    if (parseResult.value?.manifestsMissingApp) fd.append('manifestsMissingApp', parseResult.value.manifestsMissingApp)
    if (parseResult.value?.missingSourceFiles) fd.append('missingSourceFiles', parseResult.value.missingSourceFiles)
    fd.append('manifestCount', String(parseResult.value?.manifestCount || 0))
    if (form.zipFile) {
      fd.append('zipFile', form.zipFile)
    }

    const { AUTH_BASE } = await import('../composables/useAuthApi.js')
    const axios = (await import('axios')).default
    await axios.post(`${AUTH_BASE}/supplier-packages`, fd, {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
      timeout: 0
    })
    showCreate.value = false
    resetForm()
    await loadData()
  } catch (e) { console.error(e.message) }
  finally { creating.value = false }
}

function fmtDate (d) {
  if (!d) return '-'
  try { return new Date(d).toLocaleString('en-US', { month:'short', day:'numeric', year:'numeric', hour:'numeric', minute:'2-digit', hour12:true }) } catch { return d }
}

// ── Delete logic ──
// Only while Pending, by the package owner / creator, a leader, admin or sysadmin
function canDeleteItem (item) {
  if (!item) return false
  if (item.ImportStatus !== 'Pending') return false
  // Admin / SysAdmin / Leader
  if (isAdmin() || role.value === 'leader') return true
  // Owner can delete their own package
  const currentUser = localStorage.getItem('userFullName') || localStorage.getItem('userName') || ''
  const owner = item.OwnerFullName || item.Owner || ''
  if (currentUser && owner && currentUser.toLowerCase() === owner.toLowerCase()) return true
  return false
}

function confirmDelete (item) {
  deleteTarget.value = item
  showDeleteConfirm.value = true
}

async function doDelete () {
  if (!deleteTarget.value) return
  deleting.value = true
  try {
    const token = localStorage.getItem('authToken')
    await authApi.delete(`/supplier-packages/${deleteTarget.value.Id}`, {
      headers: { Authorization: `Bearer ${token}` }
    })
    snackMsg.value = `${deleteTarget.value.Name} deleted successfully`
    snackColor.value = 'success'
    snack.value = true
    showDeleteConfirm.value = false
    deleteTarget.value = null
    await loadData()
  } catch (e) {
    snackMsg.value = 'Delete failed: ' + (e.response?.data?.error || e.message)
    snackColor.value = 'error'
    snack.value = true
  } finally {
    deleting.value = false
  }
}

function statusColor (s) {
  return { Pending:'warning', 'Ready For Import':'teal', Imported:'success', 'In Review':'info', Rejected:'error', Failed:'error' }[s] || 'grey'
}

onMounted(() => { loadData(); loadReviewTypes() })
// Live updates: new SDDPs from the SFTP cron job or other users appear without refresh
onLiveChange(['suppliers'], () => loadData())
</script>

<style scoped>
.supplier-view { display:flex; flex-direction:column; height:calc(100vh - 88px); overflow:hidden; }
.page-banner { border-radius:16px; position:relative; overflow:hidden; flex-shrink:0; background:linear-gradient(135deg,#003c5a 0%,#005685 40%,#0288d1 100%); }
.banner-bg { position:absolute; inset:0; pointer-events:none; }
.banner-bg::before { content:''; position:absolute; top:-60%; right:-8%; width:320px; height:320px; background:radial-gradient(circle, rgba(255,255,255,.1) 0%, transparent 70%); border-radius:50%; }
.banner-content { position:relative; z-index:1; display:flex; align-items:center; justify-content:space-between; width:100%; padding:20px 28px; }
.banner-left { display:flex; align-items:center; gap:16px; }
.banner-icon-wrap { width:44px; height:44px; border-radius:12px; background:rgba(255,255,255,.12); display:flex; align-items:center; justify-content:center; }
.banner-text { margin-right:24px; }
.banner-title { font-size:18px; font-weight:700; color:white; }
.banner-sub { font-size:12px; color:rgba(255,255,255,.7); }
.banner-stats { display:flex; align-items:center; gap:16px; padding-left:24px; border-left:1px solid rgba(255,255,255,.15); }
.banner-stat { text-align:center; min-width:48px; }
.stat-value { font-size:20px; font-weight:800; color:white; line-height:1; }
.stat-green { color:#a5d6a7; } .stat-amber { color:#ffe082; } .stat-red { color:#ef9a9a; } .stat-blue { color:#90caf9; } .stat-cyan { color:#80deea; } .stat-orange { color:#ffab91; } .stat-teal { color:#80cbc4; }
.stat-label { font-size:10px; color:rgba(255,255,255,.6); text-transform:uppercase; letter-spacing:.5px; font-weight:500; margin-top:2px; }
.banner-stat-divider { width:1px; height:28px; background:rgba(255,255,255,.12); }
.create-btn { color:#005685 !important; font-weight:600; text-transform:none; letter-spacing:0; }
/* Create and Compare: stacked on the right, same width and look */
.banner-actions { display:flex; flex-direction:column; align-items:stretch; gap:10px; flex-shrink:0; }
.banner-actions .create-btn { width:100%; justify-content:flex-start; }
.banner-actions .create-btn.v-btn--disabled { opacity:.55; }

.status-tabs { display:flex; gap:2px; border-bottom:2px solid #eaeaea; flex-shrink:0; }
.status-tab { padding:9px 16px; font-size:13px; font-weight:500; color:#777; background:none; border:none; cursor:pointer; position:relative; transition:color .15s; display:flex; align-items:center; gap:6px; white-space:nowrap; border-radius:6px 6px 0 0; }
.status-tab:hover { color:#333; }
.status-tab.active { color:#005685; font-weight:600; }
.status-tab.active::after { content:''; position:absolute; bottom:-2px; left:0; right:0; height:2.5px; background:linear-gradient(90deg,#005685,#0288d1); border-radius:2px 2px 0 0; }
.tab-count { font-size:11px; font-weight:600; background:#ececec; color:#777; padding:1px 8px; border-radius:10px; }
.tab-count-active { background:#e3f0fa; color:#005685; }

.tabs-filters-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; border-bottom: 1px solid #e8ecf0; padding-bottom: 6px; }
.status-tabs { display: flex; gap: 2px; flex-shrink: 0; flex-wrap: wrap; }

.filters-bar { display:flex; align-items:center; gap:6px; flex-wrap:nowrap; margin-left:auto; }
.search-field { width:260px; }
.search-field :deep(.v-field) { font-size:11px; min-height:30px; border-radius:6px; }
.filter-select { width:120px; }
.filter-select :deep(.v-field) { font-size:11px; min-height:30px; border-radius:6px; }
.filter-select-sm { width:110px; }
.filter-select-sm :deep(.v-field) { font-size:11px; min-height:30px; border-radius:6px; }

/* ── Table wrapper (matches PackagesView exactly) ── */
/* Fills all the space under the tabs, so the footer sits at the bottom of the page (same in Packages) */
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
  grid-template-columns: minmax(240px, 1.6fr) 150px 80px 80px 110px 160px 160px 220px 220px 220px 130px 130px 70px;
  align-items: center;
  padding: 0 16px;
  min-height: 60px;
  min-width: 1960px;
  gap: 0 4px;
}

/* ── Sticky header ── */
.pkg-header {
  border-bottom: 1px solid #e8e8e8;
  min-height: 42px;
  flex-shrink: 0;
  background: #fafbfc;
}
.pkg-header .pkg-col {
  font-size: 10px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.8px;
  color: #999;
}

/* ── Scrollable body ── */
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
  padding-top: 6px;
  padding-bottom: 6px;
}
.pkg-data-row { position: relative; z-index: 1; }
.pkg-data-row:nth-child(even) { background: rgba(250, 251, 252, 0.55); }
.pkg-data-row:last-child { border-bottom: none; }
.pkg-data-row:hover { background: #f0f6fb; }

/* ── Columns ── */
.pkg-col { padding: 4px 8px; font-size: 12px; color: #333; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.col-name { overflow: hidden; min-width: 0; white-space: normal; }
.col-namerev { color: #555; font-size: 12px; font-weight: 500; overflow: hidden; text-overflow: ellipsis; }
.col-sender { color: #555; font-weight: 500; overflow: hidden; text-overflow: ellipsis; }
.col-owner { color: #555; font-weight: 500; font-size: 12px; overflow: hidden; text-overflow: ellipsis; }
.col-created { color: #999; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-modified { color: #999; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-pkgfile { color: #333; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-srcfiles { color: #333; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-mffiles { color: #333; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-app { color: #555; font-size: 11px; overflow: hidden; text-overflow: ellipsis; }
.col-status { font-size: 12px; overflow: visible; }
.col-actions { text-align: center; overflow: visible; }

.pkg-title { font-weight: 600; font-size: 13px; color: #005685; line-height: 1.3; word-break: break-word; }
/* Title is the hyperlink (always underlined); "Name - Revision" below it is plain text */
.pkg-link { cursor: pointer; text-decoration: underline; }
.pkg-link:hover { color: #0288d1; }
.pkg-subtitle { font-size: 11px; color: #aaa; margin-top: 1px; }

/* ── Empty ── */
.pkg-empty { padding: 48px 20px; text-align: center; display: flex; flex-direction: column; align-items: center; }

/* ── Sticky footer (between vertical scroll and horizontal scrollbar) ── */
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
  .pkg-row { grid-template-columns: 1fr 90px 100px 130px; }
  .col-pkgfile, .col-srcfiles, .col-mffiles, .col-app, .col-modified, .col-namerev { display: none; }
  .filters-bar { flex-direction: column; align-items: stretch; }
  .search-field, .filter-select { max-width: 100%; }
  .banner-stats { display: none; }
  .banner-content { flex-direction: column; align-items: flex-start; gap: 12px; }
}
</style>
