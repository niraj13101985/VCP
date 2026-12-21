<template>
  <div class="exchange-view">
    <!-- Banner -->
    <div class="page-banner mb-3">
      <div class="banner-bg" />
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-swap-horizontal</v-icon></div>
          <div class="banner-text">
            <div class="banner-title">Exchange</div>
            <div class="banner-sub">DDP Exchange Status & Tracking</div>
          </div>
          <div class="banner-stats">
            <div class="banner-stat"><div class="stat-value">{{ items.length }}</div><div class="stat-label">Total</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-green">{{ items.filter(i => i.ReceivedBySupplier).length }}</div><div class="stat-label">Received</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-amber">{{ items.filter(i => i.SentToMFTS && !i.ReceivedBySupplier).length }}</div><div class="stat-label">In Transit</div></div>
            <div class="banner-stat-divider" />
            <div class="banner-stat"><div class="stat-value stat-red">{{ items.filter(i => i.FailedToReceive).length }}</div><div class="stat-label">Failed</div></div>
          </div>
        </div>
      </div>
    </div>

    <!-- Search -->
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
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />

    <!-- Table Container (fills remaining height) -->
    <div class="pkg-table-wrapper">
      <div class="pkg-table">

        <!-- Sticky Header -->
        <div class="pkg-row pkg-header">
          <div class="pkg-col col-package">PACKAGE</div>
          <div class="pkg-col col-file">EXPORT FILE</div>
          <div class="pkg-col col-sentby">SENT BY</div>
          <div class="pkg-col col-date">SENT DATE</div>
          <div class="pkg-col col-supplier">SUPPLIER</div>
          <div class="pkg-col col-check">SENT TO MFTS</div>
          <div class="pkg-col col-check">SENT TO SUPPLIER</div>
          <div class="pkg-col col-check">RECEIVED</div>
          <div class="pkg-col col-check">FAILED</div>
        </div>

        <!-- Scrollable Body -->
        <div class="pkg-body">
          <div v-if="!loading && items.length === 0" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-swap-horizontal</v-icon>
            <div class="text-grey">No exchange records yet. Send a Released package to start.</div>
          </div>
          <div v-else-if="!loading && filteredItems.length === 0" class="pkg-empty">
            <v-icon size="48" color="grey-lighten-1" class="mb-2">mdi-magnify</v-icon>
            <div class="text-grey">No exchange records match the search</div>
          </div>

          <div v-for="(item, idx) in pagedItems" :key="item.Id || idx" class="pkg-row pkg-data-row">
            <div class="pkg-col col-package">
              <div class="pkg-title">{{ item.PackageName }}</div>
              <div class="pkg-subtitle">{{ item.PackageTitle }}</div>
            </div>
            <div class="pkg-col col-file">
              <span v-if="item.ExportFileName" :title="item.ExportFileName">{{ item.ExportFileName }}</span>
              <span v-else class="text-grey">—</span>
            </div>
            <div class="pkg-col col-sentby">{{ item.SentByFullName || item.SentBy || '-' }}</div>
            <div class="pkg-col col-date">{{ fmtDate(item.SentAt) }}</div>
            <div class="pkg-col col-supplier">{{ item.SupplierName || item.ReceivingOrg || '-' }}</div>
            <div class="pkg-col col-check">
              <v-icon :color="item.SentToMFTS ? 'success' : '#e0e0e0'" size="20">{{ item.SentToMFTS ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}</v-icon>
            </div>
            <div class="pkg-col col-check">
              <v-icon :color="item.SentToSupplier ? 'primary' : '#e0e0e0'" size="20">{{ item.SentToSupplier ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}</v-icon>
            </div>
            <div class="pkg-col col-check">
              <v-icon :color="item.ReceivedBySupplier ? 'success' : '#e0e0e0'" size="20">{{ item.ReceivedBySupplier ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}</v-icon>
            </div>
            <div class="pkg-col col-check">
              <v-icon :color="item.FailedToReceive ? 'error' : '#e0e0e0'" size="20">{{ item.FailedToReceive ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline' }}</v-icon>
            </div>
          </div>
        </div>
      </div>

      <!-- Sticky Footer -->
      <div class="pkg-footer" v-if="filteredItems.length > 0">
        <div class="text-grey text-body-2">{{ filteredItems.length }} record{{ filteredItems.length !== 1 ? 's' : '' }}</div>
        <div class="pg-controls">
          <span class="text-grey text-caption">Rows per page</span>
          <v-select v-model="pageSize" :items="[5, 10, 25, 50]" density="compact" variant="outlined" hide-details class="page-size" />
          <span class="text-grey text-caption">{{ pageFrom }}–{{ pageTo }} of {{ filteredItems.length }}</span>
          <v-pagination v-model="page" :length="pageCount" :total-visible="5" density="comfortable" size="small" />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'

const items = ref([])
const loading = ref(false)

// Search + pagination (same pattern as the Packages and Supplier Inbox views)
const searchQuery = ref('')
const page = ref(1)
const pageSize = ref(10)
const filteredItems = computed(() => {
  const q = (searchQuery.value || '').trim().toLowerCase()
  if (!q) return items.value
  return items.value.filter(i =>
    [i.PackageName, i.PackageTitle, i.ExportFileName, i.SentBy, i.SentByFullName, i.SupplierName, i.ReceivingOrg]
      .some(v => String(v || '').toLowerCase().includes(q)))
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredItems.value.length / pageSize.value)))
const pagedItems = computed(() => filteredItems.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
const pageFrom = computed(() => filteredItems.value.length ? (page.value - 1) * pageSize.value + 1 : 0)
const pageTo = computed(() => Math.min(page.value * pageSize.value, filteredItems.value.length))
watch([searchQuery, pageSize], () => { page.value = 1 })
watch(pageCount, n => { if (page.value > n) page.value = n })

async function loadData () {
  loading.value = true
  try {
    const res = await authApi.get('/exchange')
    items.value = res.data?.data || []
  } catch (e) {
    console.error('Failed to load exchange:', e.message)
  } finally {
    loading.value = false
  }
}

async function updateStatus (item, field, value) {
  // Optimistic update
  const current = {
    sentToMFTS: !!item.SentToMFTS,
    sentToSupplier: !!item.SentToSupplier,
    receivedBySupplier: !!item.ReceivedBySupplier,
    failedToReceive: !!item.FailedToReceive
  }
  current[field] = value

  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/exchange/${item.Id}`, current, {
      headers: { Authorization: `Bearer ${token}` }
    })
    // Update local
    item.SentToMFTS = current.sentToMFTS
    item.SentToSupplier = current.sentToSupplier
    item.ReceivedBySupplier = current.receivedBySupplier
    item.FailedToReceive = current.failedToReceive
  } catch (e) {
    console.error('Update failed:', e.message)
    loadData() // reload on error
  }
}

function fmtDate (d) {
  if (!d) return '-'
  try { return new Date(d).toLocaleString('en-US', { month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true }) } catch { return d }
}

// Live updates (SSE) replace the old 30-second polling
onLiveChange(['exchange', 'packages'], () => loadData())

onMounted(() => {
  loadData()
})
</script>

<style scoped>
.exchange-view { display:flex; flex-direction:column; height:calc(100vh - 88px); overflow:hidden; }
.page-banner { border-radius:16px; padding:0; position:relative; overflow:hidden; flex-shrink:0; background:linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-bg { position:absolute; inset:0; pointer-events:none; }
.banner-bg::before { content:''; position:absolute; top:-60%; right:-8%; width:320px; height:320px; background:radial-gradient(circle, rgba(84,179,214,.18) 0%, transparent 70%); border-radius:50%; }
.banner-content { position:relative; z-index:1; display:flex; align-items:center; justify-content:space-between; width:100%; padding:20px 28px; }
.banner-left { display:flex; align-items:center; gap:16px; }
.banner-icon-wrap { width:44px; height:44px; border-radius:12px; background:rgba(255,255,255,.12); display:flex; align-items:center; justify-content:center; flex-shrink:0; }
.banner-text { margin-right:24px; }
.banner-title { font-size:20px; font-weight:700; color:white; }
.banner-sub { font-size:12px; color:rgba(255,255,255,.7); margin-top:2px; }
.banner-stats { display:flex; align-items:center; gap:16px; padding-left:24px; border-left:1px solid rgba(255,255,255,.15); }
.banner-stat { text-align:center; min-width:48px; }
.stat-value { font-size:20px; font-weight:800; color:white; line-height:1; }
.stat-green { color:#a5d6a7; } .stat-amber { color:#ffe082; } .stat-red { color:#ef9a9a; }
.stat-label { font-size:10px; color:rgba(255,255,255,.6); margin-top:2px; text-transform:uppercase; letter-spacing:.5px; font-weight:500; }
.banner-stat-divider { width:1px; height:28px; background:rgba(255,255,255,.12); }
.tabs-filters-row { display:flex; align-items:center; gap:8px; flex-wrap:wrap; border-bottom:1px solid #e8ecf0; padding-bottom:6px; }
.filters-bar { display:flex; align-items:center; gap:6px; flex-wrap:nowrap; margin-left:auto; }
.search-field { width:260px; }
.search-field :deep(.v-field) { font-size:11px; min-height:30px; border-radius:6px; }

/* ── Table wrapper (same layout as Packages and Supplier Inbox) ── */
.pkg-table-wrapper { flex:1; min-height:380px; display:flex; flex-direction:column; }
.pkg-table {
  flex:1; min-height:0; background:white; border-radius:14px;
  box-shadow:0 1px 6px rgba(0,0,0,0.06), 0 0 1px rgba(0,0,0,0.04);
  display:flex; flex-direction:column; overflow-x:auto; overflow-y:auto;
}
.pkg-row {
  display:grid;
  grid-template-columns: minmax(180px,1.3fr) minmax(200px,1.4fr) 150px 170px 130px 110px 130px 100px 90px;
  align-items:center; padding:0 16px; min-height:60px; min-width:1300px; gap:0 4px;
}
.pkg-header { border-bottom:1px solid #e8e8e8; min-height:42px; flex-shrink:0; background:#fafbfc; }
.pkg-header .pkg-col { font-size:10px; font-weight:700; text-transform:uppercase; letter-spacing:.8px; color:#999; }
.pkg-body { flex:1; min-height:0; }
.pkg-data-row { border-bottom:1px solid #f4f4f5; transition:background .12s; padding-top:6px; padding-bottom:6px; }
.pkg-data-row:nth-child(even) { background:#fafbfc; }
.pkg-data-row:last-child { border-bottom:none; }
.pkg-data-row:hover { background:#f0f6fb; }
.pkg-col { padding:4px 8px; font-size:12px; color:#333; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.col-package { white-space:normal; min-width:0; }
.col-file { font-size:11px; }
.col-sentby { color:#555; font-weight:500; }
.col-date { color:#999; font-size:11px; }
.col-supplier { color:#555; font-weight:500; }
.col-check { text-align:center; overflow:visible; }
.pkg-title { font-weight:600; font-size:13px; color:#005685; line-height:1.3; word-break:break-word; }
.pkg-subtitle { font-size:11px; color:#aaa; margin-top:1px; word-break:break-word; }
.pkg-empty { padding:48px 20px; text-align:center; display:flex; flex-direction:column; align-items:center; }
.pkg-footer {
  display:flex; align-items:center; justify-content:space-between; padding:10px 24px;
  border-top:1px solid #f0f0f0; flex-shrink:0; background:#fafbfc; font-size:12px;
  border-radius:14px; flex-wrap:wrap; gap:8px;
}
.pg-controls { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.page-size { width:84px; }
.page-size :deep(.v-field) { font-size:12px; }
</style>
