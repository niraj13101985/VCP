<template>
  <div class="dashboard">
    <v-progress-linear v-if="loading" indeterminate color="accent" class="mb-4" height="3" rounded />

    <!-- ── Welcome Banner ── -->
    <div class="welcome-banner mb-5">
      <div class="welcome-content">
        <div class="d-flex align-center ga-3">
          <v-avatar size="48" color="rgba(255,255,255,0.15)">
            <v-icon size="28" color="white">mdi-view-dashboard-variant</v-icon>
          </v-avatar>
          <div>
            <div class="text-h6 font-weight-bold text-white">Supplier Collaboration Overview</div>
            <div class="text-body-2 text-white" style="opacity:0.8">{{ dashView === 'packages' ? 'Packages' : 'Supplier Inbox Packages' }}</div>
          </div>
        </div>
        <div class="d-flex align-center ga-4">
          <!-- Toggle -->
          <div class="dash-toggle">
            <button class="dash-toggle-btn" :class="{ active: dashView === 'packages' }" @click="dashView = 'packages'">
              <span class="mdi mdi-package-variant toggle-icon" />Packages
            </button>
            <button class="dash-toggle-btn" :class="{ active: dashView === 'supplier' }" @click="dashView = 'supplier'">
              <span class="mdi mdi-inbox-arrow-down toggle-icon" />Supplier Packages
            </button>
          </div>
        </div>
      </div>
      <!-- Stats row -->
      <div class="d-flex ga-5 mt-1 welcome-stats" v-if="dashView === 'packages'">
        <div class="welcome-stat"><div class="text-h5 font-weight-bold text-white">{{ total }}</div><div class="text-caption text-white" style="opacity:.7">Total</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#a5d6a7">{{ cnt('Draft') + cnt('In Work') }}</div><div class="text-caption text-white" style="opacity:.7">In Progress</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#ffe082">{{ cnt('In Approval') }}</div><div class="text-caption text-white" style="opacity:.7">In Review</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#80deea">{{ cnt('Released') }}</div><div class="text-caption text-white" style="opacity:.7">Ready For Exchange</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#b39ddb">{{ cnt('Exchange') }}</div><div class="text-caption text-white" style="opacity:.7">Sent (Exchanged)</div></div>
      </div>
      <div class="d-flex ga-5 mt-1 welcome-stats" v-else>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold text-white">{{ supTotal }}</div><div class="text-caption text-white" style="opacity:.7">Total</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#ffe082">{{ supCnt('Pending') }}</div><div class="text-caption text-white" style="opacity:.7">Pending</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#80deea">{{ supCnt('In Review') }}</div><div class="text-caption text-white" style="opacity:.7">In Review</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#80cbc4">{{ supCnt('Ready For Import') }}</div><div class="text-caption text-white" style="opacity:.7">Ready For Import</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#a5d6a7">{{ supCnt('Imported') }}</div><div class="text-caption text-white" style="opacity:.7">Imported</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#ef9a9a">{{ supCnt('Rejected') }}</div><div class="text-caption text-white" style="opacity:.7">Rejected</div></div>
        <div class="welcome-stat"><div class="text-h5 font-weight-bold" style="color:#ffab91">{{ supCnt('Failed') }}</div><div class="text-caption text-white" style="opacity:.7">Failed</div></div>
      </div>
    </div>

    <!-- ══════ PACKAGES DASHBOARD ══════ -->
    <template v-if="dashView === 'packages'">

    <!-- ── KPI Cards ── -->
    <v-row class="mb-5" dense>
      <v-col v-for="kpi in kpiCards" :key="kpi.label" cols="6" sm="4" md="3" lg>
        <div class="kpi-card" :style="{ background: kpi.gradient }">
          <div class="kpi-icon-bg"><v-icon size="32" color="white">{{ kpi.icon }}</v-icon></div>
          <div class="kpi-value">{{ kpi.value }}</div>
          <div class="kpi-label">{{ kpi.label }}</div>
        </div>
      </v-col>
    </v-row>

    <!-- ── Charts Row 1 ── -->
    <v-row class="mb-5">
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#005685" />
          <div class="chart-header"><v-icon size="18" color="primary" class="mr-2">mdi-chart-donut</v-icon>Status Distribution</div>
          <div class="chart-body">
            <Doughnut v-if="total > 0" :data="statusChart" :options="doughnutOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-donut</v-icon><div>No packages</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#4CAF50" />
          <div class="chart-header"><v-icon size="18" color="success" class="mr-2">mdi-file-export-outline</v-icon>Target Formats</div>
          <div class="chart-body">
            <Doughnut v-if="total > 0" :data="formatsChart" :options="doughnutOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-donut</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#54b3d6" />
          <div class="chart-header"><v-icon size="18" color="accent" class="mr-2">mdi-office-building</v-icon>By Receiver</div>
          <div class="chart-body">
            <Bar v-if="total > 0" :data="receiverChart" :options="hBarOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-bar</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
    </v-row>

    <!-- ── Charts Row 2 ── -->
    <v-row class="mb-5">
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#003c5a" />
          <div class="chart-header"><v-icon size="18" color="secondary" class="mr-2">mdi-account-group</v-icon>Packages by Owner (Top 8)</div>
          <div class="chart-body">
            <Bar v-if="total > 0" :data="ownerChart" :options="hBarOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-bar</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#9C27B0" />
          <div class="chart-header"><v-icon size="18" color="purple" class="mr-2">mdi-layers-outline</v-icon>Package Level Distribution</div>
          <div class="chart-body">
            <Doughnut v-if="total > 0" :data="levelChart" :options="doughnutOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-donut</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#2e7d32" />
          <div class="chart-header"><v-icon size="18" color="success" class="mr-2">mdi-swap-horizontal</v-icon>Exchange Status</div>
          <div class="chart-body">
            <Bar v-if="exchTotal > 0" :data="exchangeChart" :options="exchBarOpts" />
            <div v-else class="no-data">
              <v-icon size="40" color="grey-lighten-1">mdi-swap-horizontal</v-icon>
              <div>No exchanges yet</div>
            </div>
          </div>
        </div>
      </v-col>
    </v-row>

    </template><!-- end packages dashboard -->

    <!-- ══════ SUPPLIER DASHBOARD ══════ -->
    <template v-else>

    <!-- Supplier KPI Cards -->
    <v-row class="mb-5" dense>
      <v-col v-for="kpi in supKpiCards" :key="kpi.label" cols="6" sm="4" md="3" lg>
        <div class="kpi-card" :style="{ background: kpi.gradient }">
          <div class="kpi-icon-bg"><v-icon size="32" color="white">{{ kpi.icon }}</v-icon></div>
          <div class="kpi-value">{{ kpi.value }}</div>
          <div class="kpi-label">{{ kpi.label }}</div>
        </div>
      </v-col>
    </v-row>

    <!-- ── Supplier Charts ── -->
    <v-row class="mb-5">
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#00838f" />
          <div class="chart-header"><v-icon size="18" color="teal" class="mr-2">mdi-inbox-arrow-down</v-icon>Supplier Import Status</div>
          <div class="chart-body">
            <Doughnut v-if="supTotal > 0" :data="supStatusChart" :options="doughnutOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-inbox-outline</v-icon><div>No supplier data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#ff9800" />
          <div class="chart-header"><v-icon size="18" color="orange" class="mr-2">mdi-office-building</v-icon>Supplier DDPs by Sender</div>
          <div class="chart-body">
            <Bar v-if="supTotal > 0" :data="supSenderChart" :options="hBarOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-bar</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card"><div class="chart-accent" style="background:#f44336" />
          <div class="chart-header"><v-icon size="18" color="error" class="mr-2">mdi-alert-circle</v-icon>Rejected / Failed</div>
          <div class="chart-body">
            <div v-if="supCnt('Rejected') + supCnt('Failed') > 0" class="d-flex flex-column align-center justify-center" style="height:100%">
              <div class="text-h3 font-weight-bold text-error">{{ supCnt('Rejected') + supCnt('Failed') }}</div>
              <div class="text-body-2 text-grey mt-1">{{ supCnt('Rejected') }} rejected · {{ supCnt('Failed') }} failed</div>
            </div>
            <div v-else class="no-data"><v-icon size="40" color="success">mdi-check-circle</v-icon><div class="text-success">No failures</div></div>
          </div>
        </div>
      </v-col>
    </v-row>

    <!-- ── Supplier Charts Row 2 ── -->
    <v-row class="mb-5">
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#7b1fa2" />
          <div class="chart-header"><v-icon size="18" color="purple" class="mr-2">mdi-application-cog</v-icon>By Consuming Application</div>
          <div class="chart-body">
            <Doughnut v-if="supTotal > 0" :data="supConsumingAppChart" :options="doughnutOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-donut</v-icon><div>No data</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#1565c0" />
          <div class="chart-header"><v-icon size="18" color="blue" class="mr-2">mdi-account-check</v-icon>Approved By</div>
          <div class="chart-body">
            <Bar v-if="approvedSupCount > 0" :data="supApprovedByChart" :options="hBarOpts" />
            <div v-else class="no-data"><v-icon size="40" color="grey-lighten-1">mdi-chart-bar</v-icon><div>No approvals yet</div></div>
          </div>
        </div>
      </v-col>
      <v-col cols="12" md="4">
        <div class="chart-card chart-card-tall"><div class="chart-accent" style="background:#c62828" />
          <div class="chart-header"><v-icon size="18" color="error" class="mr-2">mdi-account-cancel</v-icon>Rejected By</div>
          <div class="chart-body">
            <Bar v-if="rejectedSupCount > 0" :data="supRejectedByChart" :options="hBarOpts" />
            <div v-else class="no-data"><v-icon size="40" color="success">mdi-check-circle</v-icon><div class="text-success">No rejections</div></div>
          </div>
        </div>
      </v-col>
    </v-row>

    </template><!-- end supplier dashboard -->

    <!-- ── Recent Table (changes based on toggle) ── -->
    <v-row>
      <v-col cols="12">
        <div class="chart-card chart-card-auto"><div class="chart-accent" style="background:#005685" />
          <div class="chart-header">
            <v-icon size="18" color="primary" class="mr-2">mdi-history</v-icon>
            {{ dashView === 'packages' ? 'Recent Packages' : 'Recent Supplier Packages (SDDP)' }}
            <v-spacer />
            <v-chip size="x-small" color="primary" variant="tonal">{{ dashView === 'packages' ? pkgs.length : supPkgs.length }}</v-chip>
          </div>
          <!-- DDP Packages Table -->
          <v-data-table v-if="dashView === 'packages'" :headers="tableHeaders" :items="recentPkgs" :items-per-page="10" density="compact" class="px-2 pb-2" hover>
            <template #item.Status="{ value }">
              <v-chip size="x-small" :color="stateColor(value)" variant="flat" label>{{ value }}</v-chip>
            </template>
            <template #item.routeComment="{ item }">
              <span v-if="item.routeComment" :style="{ color: routeCommentColor(item.routeStatus), fontWeight: 500, fontSize: '12px' }">
                {{ item.routeComment }}
              </span>
              <span v-else style="color:#bbb;font-size:12px">—</span>
            </template>
          </v-data-table>
          <!-- SDDP Supplier Table -->
          <v-data-table v-else :headers="supTableHeaders" :items="recentSupPkgs" :items-per-page="10" density="compact" class="px-2 pb-2" hover>
            <template #item.ImportStatus="{ value }">
              <v-chip size="x-small" :color="supStateColor(value)" variant="flat" label>{{ value }}</v-chip>
            </template>
            <template #item.RejectionComment="{ item }">
              <span v-if="item.RejectionComment" :style="{ color: commentColor(item.ImportStatus), fontWeight: 500, fontSize: '12px' }">
                {{ item.RejectionComment }}
              </span>
              <span v-else style="color:#bbb;font-size:12px">—</span>
            </template>
          </v-data-table>
        </div>
      </v-col>
    </v-row>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { Doughnut, Bar } from 'vue-chartjs'
import { Chart as ChartJS, ArcElement, Tooltip, Legend, CategoryScale, LinearScale, BarElement, Title } from 'chart.js'
ChartJS.register(ArcElement, Tooltip, Legend, CategoryScale, LinearScale, BarElement, Title)

const props = defineProps({
  packages: { type: Array, default: () => [] },
  supplierPackages: { type: Array, default: () => [] },
  exchanges: { type: Array, default: () => [] },
  loading: Boolean,
  /** Optional fixed view ('packages' or 'supplier'), used when the dashboard is rendered for PDF export */
  view: { type: String, default: '' }
})

const pkgs = computed(() => props.packages)
const supPkgs = computed(() => props.supplierPackages)
const total = computed(() => pkgs.value.length)
const supTotal = computed(() => supPkgs.value.length)
const cnt = (s) => pkgs.value.filter(p => p.Status === s).length
const supCnt = (s) => supPkgs.value.filter(p => p.ImportStatus === s).length
const dashView = ref(props.view || 'packages')

const C = { navy:'#003c5a', blue:'#1a73e8', green:'#4CAF50', orange:'#ff9800', teal:'#00838f', indigo:'#3949ab', grey:'#9e9e9e', red:'#f44336', purple:'#9C27B0', cyan:'#0288d1' }

// ── KPI Cards ──
const kpiCards = computed(() => [
  { label: 'Total Packages',  value: total.value,          gradient: 'linear-gradient(135deg, #003c5a, #005685)', icon: 'mdi-package-variant' },
  { label: 'In Work',         value: cnt('Draft') + cnt('In Work'), gradient: 'linear-gradient(135deg, #2e7d32, #4CAF50)', icon: 'mdi-wrench' },
  { label: 'In Approval',     value: cnt('In Approval'),   gradient: 'linear-gradient(135deg, #e65100, #ff9800)', icon: 'mdi-clipboard-check' },
  { label: 'Released',        value: cnt('Released'),      gradient: 'linear-gradient(135deg, #00695c, #00838f)', icon: 'mdi-check-circle' },
  { label: 'Exchange',        value: cnt('Exchange'),      gradient: 'linear-gradient(135deg, #283593, #3949ab)', icon: 'mdi-swap-horizontal' },
  { label: 'Obsolete',        value: cnt('Obsolete'),      gradient: 'linear-gradient(135deg, #616161, #9e9e9e)', icon: 'mdi-archive' }
])

// ── Supplier KPI Cards ──
const supKpiCards = computed(() => [
  { label: 'Total Supplier Packages', value: supTotal.value,              gradient: 'linear-gradient(135deg, #003c5a, #005685)', icon: 'mdi-inbox-arrow-down' },
  { label: 'Pending',          value: supCnt('Pending'),           gradient: 'linear-gradient(135deg, #e65100, #ff9800)', icon: 'mdi-clock-outline' },
  { label: 'In Review',        value: supCnt('In Review'),         gradient: 'linear-gradient(135deg, #00695c, #00838f)', icon: 'mdi-eye' },
  { label: 'Ready For Import', value: supCnt('Ready For Import'),  gradient: 'linear-gradient(135deg, #00695c, #26a69a)', icon: 'mdi-check-circle' },
  { label: 'Imported',         value: supCnt('Imported'),          gradient: 'linear-gradient(135deg, #2e7d32, #4CAF50)', icon: 'mdi-folder-check' },
  { label: 'Rejected',         value: supCnt('Rejected'),          gradient: 'linear-gradient(135deg, #c62828, #f44336)', icon: 'mdi-close-circle' },
  { label: 'Failed',           value: supCnt('Failed'),            gradient: 'linear-gradient(135deg, #d84315, #ff7043)', icon: 'mdi-alert-circle' }
])

// ── Status Distribution Chart ──
const statusChart = computed(() => {
  const states = ['Draft','In Work','In Approval','Released','Exchange','Obsolete']
  const colors = [C.blue, C.green, C.orange, C.teal, C.indigo, C.grey]
  const data = []; const labels = []; const bg = []
  states.forEach((s, i) => { const n = cnt(s); if (n) { data.push(n); labels.push(s); bg.push(colors[i]) } })
  return { labels, datasets: [{ data, backgroundColor: bg, borderWidth: 0 }] }
})

// ── Formats Chart ──
const formatsChart = computed(() => {
  const fmtCount = {}
  pkgs.value.forEach(p => {
    (p.TargetFormats || '').split(',').map(f => f.trim()).filter(Boolean).forEach(f => { fmtCount[f] = (fmtCount[f] || 0) + 1 })
  })
  const palette = [C.blue, C.green, C.purple, C.teal, C.orange, C.red, C.navy, C.grey]
  const labels = Object.keys(fmtCount)
  return { labels, datasets: [{ data: labels.map(l => fmtCount[l]), backgroundColor: palette.slice(0, labels.length), borderWidth: 0 }] }
})

// ── Receiver Chart ──
const receiverChart = computed(() => {
  const rc = {}
  pkgs.value.forEach(p => { const r = p.ReceivingOrg || 'Unknown'; rc[r] = (rc[r] || 0) + 1 })
  const sorted = Object.entries(rc).sort((a, b) => b[1] - a[1])
  return { labels: sorted.map(e => e[0]), datasets: [{ data: sorted.map(e => e[1]), backgroundColor: C.cyan, borderRadius: 4 }] }
})

// ── Owner Chart ──
const ownerChart = computed(() => {
  const oc = {}
  pkgs.value.forEach(p => { const o = p.OwnerFullName || p.Owner || 'Unknown'; oc[o] = (oc[o] || 0) + 1 })
  const sorted = Object.entries(oc).sort((a, b) => b[1] - a[1]).slice(0, 8)
  return { labels: sorted.map(e => e[0]), datasets: [{ data: sorted.map(e => e[1]), backgroundColor: C.blue, borderRadius: 4 }] }
})

// ── Package Level Chart ──
const levelChart = computed(() => {
  const lc = {}
  pkgs.value.forEach(p => { const l = p.PackageLevel || 'Not Set'; lc[l] = (lc[l] || 0) + 1 })
  const palette = [C.teal, C.blue, C.navy, C.grey]
  const labels = Object.keys(lc)
  return { labels, datasets: [{ data: labels.map(l => lc[l]), backgroundColor: palette.slice(0, labels.length), borderWidth: 0 }] }
})

// ── Exchange Status Chart — bar chart grouped by receiver ──
const exchItems = computed(() => props.exchanges)
const exchTotal = computed(() => exchItems.value.length)
const exchangeChart = computed(() => {
  const byReceiver = {}
  exchItems.value.forEach(e => {
    const receiver = e.ReceivingOrg || 'Unknown'
    if (!byReceiver[receiver]) byReceiver[receiver] = { exchanged: 0, failed: 0, pending: 0 }
    if (e.FailedToReceive) byReceiver[receiver].failed++
    else if (e.ReceivedBySupplier || e.SentToSupplier) byReceiver[receiver].exchanged++
    else byReceiver[receiver].pending++
  })
  const labels = Object.keys(byReceiver).sort()
  return {
    labels,
    datasets: [
      { label: 'Exchanged', data: labels.map(l => byReceiver[l].exchanged), backgroundColor: C.green, borderRadius: 4 },
      { label: 'Failed', data: labels.map(l => byReceiver[l].failed), backgroundColor: C.red, borderRadius: 4 },
      { label: 'Pending', data: labels.map(l => byReceiver[l].pending), backgroundColor: C.orange, borderRadius: 4 }
    ]
  }
})
const exchBarOpts = { ...(props.view ? { animation: false } : {}), responsive: true, maintainAspectRatio: false, indexAxis: 'y', plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, font: { size: 10 }, padding: 8, usePointStyle: true, pointStyle: 'circle' } } }, scales: { x: { beginAtZero: true, stacked: true, grid: { color: 'rgba(0,0,0,0.04)' }, ticks: { stepSize: 1, font: { size: 10 } } }, y: { stacked: true, grid: { display: false }, ticks: { font: { size: 10 } } } } }

// ── Supplier Charts ──
const supStatusChart = computed(() => {
  const states = ['Pending','In Review','Ready For Import','Imported','Rejected','Failed']
  const colors = [C.orange, C.cyan, C.teal, C.green, C.red, '#ff9800']
  const data = []; const labels = []; const bg = []
  states.forEach((s, i) => { const n = supCnt(s); if (n) { data.push(n); labels.push(s); bg.push(colors[i]) } })
  return { labels, datasets: [{ data, backgroundColor: bg, borderWidth: 0 }] }
})

const supSenderChart = computed(() => {
  const sc = {}
  supPkgs.value.forEach(p => { const s = p.Sender || 'Unknown'; sc[s] = (sc[s] || 0) + 1 })
  const sorted = Object.entries(sc).sort((a, b) => b[1] - a[1])
  return { labels: sorted.map(e => e[0]), datasets: [{ data: sorted.map(e => e[1]), backgroundColor: C.teal, borderRadius: 4 }] }
})

// ── Consuming Application Chart ──
const supConsumingAppChart = computed(() => {
  const ac = {}
  supPkgs.value.forEach(p => {
    (p.ConsumingApp || '').split(',').map(a => a.trim()).filter(Boolean).forEach(a => { ac[a] = (ac[a] || 0) + 1 })
  })
  const palette = [C.purple, C.blue, C.teal, C.orange, C.green, C.red, C.navy, C.cyan, C.grey]
  const labels = Object.keys(ac)
  return { labels, datasets: [{ data: labels.map(l => ac[l]), backgroundColor: palette.slice(0, labels.length), borderWidth: 0 }] }
})

// ── Approved By Chart ──
const approvedSupCount = computed(() => supPkgs.value.filter(p => p.ImportStatus === 'Imported' || p.ImportStatus === 'Ready For Import').length)
const supApprovedByChart = computed(() => {
  const ab = {}
  supPkgs.value.forEach(p => {
    if (p.ImportStatus === 'Imported' || p.ImportStatus === 'Ready For Import') {
      const approver = p.OwnerFullName || p.Owner || 'Unknown'
      ab[approver] = (ab[approver] || 0) + 1
    }
  })
  const sorted = Object.entries(ab).sort((a, b) => b[1] - a[1]).slice(0, 8)
  return { labels: sorted.map(e => e[0]), datasets: [{ data: sorted.map(e => e[1]), backgroundColor: C.blue, borderRadius: 4 }] }
})

// ── Rejected By Chart ──
const rejectedSupCount = computed(() => supPkgs.value.filter(p => p.ImportStatus === 'Rejected').length)
const supRejectedByChart = computed(() => {
  const rb = {}
  supPkgs.value.forEach(p => {
    if (p.ImportStatus === 'Rejected') {
      const rejector = p.OwnerFullName || p.Owner || 'Unknown'
      rb[rejector] = (rb[rejector] || 0) + 1
    }
  })
  const sorted = Object.entries(rb).sort((a, b) => b[1] - a[1]).slice(0, 8)
  return { labels: sorted.map(e => e[0]), datasets: [{ data: sorted.map(e => e[1]), backgroundColor: C.red, borderRadius: 4 }] }
})

// ── Recent Packages Table ──
const tableHeaders = [
  { title: 'Name', key: 'Name' }, { title: 'Title', key: 'Title' },
  { title: 'Status', key: 'Status' }, { title: 'Owner', key: 'OwnerFullName' },
  { title: 'Receiver', key: 'ReceivingOrg' }, { title: 'Format', key: 'TargetFormats' },
  { title: 'Route Task Comment', key: 'routeComment' },
  { title: 'Modified', key: 'modifiedFormatted' }
]
const recentPkgs = computed(() => {
  return [...pkgs.value]
    .sort((a, b) => new Date(b.UpdatedAt || b.CreatedAt || 0) - new Date(a.UpdatedAt || a.CreatedAt || 0))
    .slice(0, 10)
    .map(p => {
      let routeComment = ''
      if (p.LastRouteName && p.LastTaskStatus) {
        const parts = [`[${p.LastRouteName}]`, p.LastTaskApprover || '', `(${p.LastTaskStatus})`]
        if (p.LastTaskComments) parts.push(`— ${p.LastTaskComments}`)
        routeComment = parts.filter(Boolean).join(' ')
      }
      return {
        ...p,
        OwnerFullName: p.OwnerFullName || p.Owner || '-',
        routeComment,
        routeStatus: p.LastTaskStatus || '',
        modifiedFormatted: fmtDate(p.UpdatedAt || p.CreatedAt)
      }
    })
})

// ── Recent Supplier Packages Table ──
const supTableHeaders = [
  { title: 'Name', key: 'Name' }, { title: 'Title', key: 'Title' },
  { title: 'Status', key: 'ImportStatus' }, { title: 'Owner', key: 'OwnerFullName' },
  { title: 'Sender', key: 'Sender' }, { title: 'Consuming App', key: 'ConsumingApp' },
  { title: 'Comments', key: 'RejectionComment' },
  { title: 'Modified', key: 'modifiedFormatted' }
]
const recentSupPkgs = computed(() => {
  return [...supPkgs.value]
    .sort((a, b) => new Date(b.UpdatedAt || b.CreatedAt || 0) - new Date(a.UpdatedAt || a.CreatedAt || 0))
    .slice(0, 10)
    .map(p => ({
      ...p,
      OwnerFullName: p.OwnerFullName || p.Owner || '-',
      modifiedFormatted: fmtDate(p.UpdatedAt || p.CreatedAt)
    }))
})

function fmtDate (d) {
  if (!d) return '-'
  try { return new Date(d).toLocaleString('en-US', { month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true }) } catch { return d }
}

function stateColor (s) {
  return { Draft: 'blue', 'In Work': 'green', 'In Approval': 'orange', Released: 'teal', Exchange: 'indigo', Obsolete: 'grey' }[s] || 'grey'
}

function supStateColor (s) {
  return { Pending: 'orange', 'In Review': 'cyan', 'Ready For Import': 'teal', Imported: 'green', Rejected: 'red', Failed: 'deep-orange' }[s] || 'grey'
}

function commentColor (status) {
  if (status === 'Rejected' || status === 'Failed') return '#d32f2f'
  if (status === 'Imported' || status === 'Ready For Import') return '#2e7d32'
  if (status === 'Cancelled') return '#9e9e9e'
  return '#555'
}

function routeCommentColor (taskStatus) {
  if (taskStatus === 'Rejected') return '#d32f2f'
  if (taskStatus === 'Approved') return '#2e7d32'
  if (taskStatus === 'Cancelled') return '#9e9e9e'
  return '#555'
}

// ── Chart Options ──
const legendBottom = { position: 'bottom', labels: { boxWidth: 10, font: { size: 10 }, padding: 8, usePointStyle: true, pointStyle: 'circle' } }
// No animation when rendered for PDF export (charts must be fully drawn when captured)
const anim = props.view ? { animation: false } : {}
const doughnutOpts = { ...anim, responsive: true, maintainAspectRatio: false, cutout: '65%', plugins: { legend: legendBottom } }
const hBarOpts = { ...anim, responsive: true, maintainAspectRatio: false, indexAxis: 'y', plugins: { legend: { display: false } }, scales: { x: { beginAtZero: true, grid: { color: 'rgba(0,0,0,0.04)' }, ticks: { stepSize: 1, font: { size: 10 } } }, y: { grid: { display: false }, ticks: { font: { size: 10 } } } } }
</script>

<style scoped>
.dashboard { padding-bottom: 24px; }
.welcome-banner { background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); border-radius: 16px; padding: 20px 28px; position: relative; overflow: hidden; box-shadow: 0 4px 24px rgba(0,56,90,.25); }
.welcome-banner::before { content:''; position:absolute; top:-40%; right:-10%; width:350px; height:350px; background:radial-gradient(circle, rgba(84,179,214,0.2) 0%, transparent 70%); border-radius:50%; }
.welcome-banner::after { content:''; position:absolute; bottom:-30%; left:20%; width:200px; height:200px; background:radial-gradient(circle, rgba(255,255,255,0.06) 0%, transparent 70%); border-radius:50%; }
.welcome-content { position:relative; z-index:1; display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:16px; }
.welcome-stats { display:flex; gap:28px; margin-top:8px; padding:8px 0 2px; }
.welcome-stat { text-align:center; min-width:65px; }
.welcome-stat .text-h5 { text-shadow: 0 1px 3px rgba(0,0,0,.2); }
.dash-toggle { display:flex; gap:4px; background:rgba(255,255,255,.12); backdrop-filter:blur(8px); border-radius:12px; padding:4px; border:1px solid rgba(255,255,255,.1); }
.dash-toggle-btn { display:flex; align-items:center; gap:6px; padding:8px 20px; border:none; border-radius:10px; font-size:13px; font-weight:600; font-family:inherit; cursor:pointer; transition:all .2s; background:transparent; color:rgba(255,255,255,.5); white-space:nowrap; }
.dash-toggle-btn:hover { background:rgba(255,255,255,.12); color:rgba(255,255,255,.85); }
.dash-toggle-btn.active { color:#003c5a; background:rgba(255,255,255,.95); box-shadow:0 2px 8px rgba(0,0,0,.15); }
.toggle-icon { font-size:16px; }

.kpi-card { border-radius:14px; padding:18px 20px; color:white; position:relative; overflow:hidden; min-height:92px; display:flex; flex-direction:column; justify-content:center; transition:transform .25s cubic-bezier(.4,0,.2,1),box-shadow .25s; box-shadow:0 2px 12px rgba(0,0,0,.12); cursor:default; }
.kpi-card:hover { transform:translateY(-4px); box-shadow:0 8px 28px rgba(0,0,0,.2); }
.kpi-card::after { content:''; position:absolute; top:0; right:0; bottom:0; left:60%; background:linear-gradient(135deg, transparent, rgba(255,255,255,.08)); }
.kpi-icon-bg { position:absolute; top:-6px; right:-6px; width:60px; height:60px; border-radius:50%; background:rgba(255,255,255,.12); display:flex; align-items:center; justify-content:center; }
.kpi-value { font-size:30px; font-weight:800; line-height:1; letter-spacing:-.5px; text-shadow:0 1px 2px rgba(0,0,0,.15); }
.kpi-label { font-size:11px; font-weight:500; opacity:.85; margin-top:5px; line-height:1.2; letter-spacing:.3px; }

.chart-card { background:white; border-radius:14px; box-shadow:0 1px 8px rgba(0,0,0,.06),0 2px 4px rgba(0,0,0,.04); height:270px; display:flex; flex-direction:column; overflow:hidden; position:relative; transition:box-shadow .25s,transform .25s; border:1px solid rgba(0,0,0,.04); }
.chart-card:hover { box-shadow:0 6px 24px rgba(0,0,0,.1),0 2px 6px rgba(0,0,0,.06); transform:translateY(-2px); }
.chart-card-tall { height:290px; }
.chart-card-auto { height:auto; }
.chart-accent { height:3px; flex-shrink:0; }
.chart-header { display:flex; align-items:center; padding:14px 18px 8px; font-size:13px; font-weight:700; color:#1a1a2e; flex-shrink:0; letter-spacing:.2px; }
.chart-body { flex:1; padding:8px 18px 14px; min-height:0; position:relative; }
.no-data { height:100%; display:flex; flex-direction:column; align-items:center; justify-content:center; color:#bdbdbd; font-size:12px; gap:6px; }

@media (max-width:960px) { .welcome-content { flex-direction:column; align-items:flex-start; } .welcome-stats { margin-top:12px; flex-wrap:wrap; } }
</style>
