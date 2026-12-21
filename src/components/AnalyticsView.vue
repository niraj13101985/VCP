<template>
  <div class="analytics-root">
  <div ref="pageEl" class="analytics">
    <!-- Header + filters -->
    <div class="an-head">
      <div class="d-flex align-center">
        <v-icon size="28" color="white" class="mr-3">mdi-chart-box-outline</v-icon>
        <div>
          <div class="text-h6 font-weight-bold text-white">Analytics</div>
          <div class="text-body-2 text-white" style="opacity:.8">
            {{ programName || 'Current program' }} · last {{ days }} days · aging after {{ agingDays }} days
            <span class="live-dot" title="Updates automatically when data changes in this program" /> Live<template v-if="lastLiveUpdate"> · updated {{ lastLiveUpdate.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', second: '2-digit' }) }}</template>
          </div>
        </div>
      </div>
      <div class="an-actions" data-html2canvas-ignore>
        <v-select v-model="days" :items="rangeItems" density="compact" variant="solo" hide-details flat
                  class="an-select" style="width:180px" prepend-inner-icon="mdi-calendar-range"
                  menu-icon="mdi-chevron-down" :menu-props="{ contentClass: 'an-menu' }" @update:model-value="load" />
        <v-select v-model="agingDays" :items="agingItems" density="compact" variant="solo" hide-details flat
                  class="an-select" style="width:200px" prepend-inner-icon="mdi-clock-alert-outline"
                  menu-icon="mdi-chevron-down" :menu-props="{ contentClass: 'an-menu' }" @update:model-value="load" />
        <button type="button" class="an-btn" :disabled="!data || exportingPdf" title="Export Analytics and the Packages / Supplier dashboards to PDF" @click="exportPdf">
          <v-progress-circular v-if="exportingPdf" indeterminate size="16" width="2" />
          <v-icon v-else size="18">mdi-file-pdf-box</v-icon><span>PDF</span>
        </button>
        <button type="button" class="an-btn" :disabled="!data" title="Download all tables as CSV" @click="exportCsv">
          <v-icon size="18">mdi-file-delimited-outline</v-icon><span>CSV</span>
        </button>
      </div>
    </div>

    <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mb-4">{{ error }}</v-alert>
    <v-progress-linear v-if="loading && !data" indeterminate color="primary" class="mb-4" />

    <template v-if="data">
      <!-- KPI cards -->
      <v-row dense class="mb-2">
        <v-col v-for="k in kpis" :key="k.label" cols="6" sm="4" md="3" lg="">
          <div class="kpi" :style="{ background: k.gradient }">
            <div class="kpi-val">{{ k.value ?? '–' }}</div>
            <div class="kpi-lbl">{{ k.label }}</div>
            <v-icon class="kpi-ico" size="30" color="white">{{ k.icon }}</v-icon>
          </div>
        </v-col>
      </v-row>

      <v-row dense>
        <!-- Cycle time -->
        <v-col cols="12" md="6">
          <div class="card">
            <div class="card-h"><v-icon size="18" color="primary" class="mr-2">mdi-timer-sand</v-icon>Average Days In Each State</div>
            <div class="chart-box">
              <Bar v-if="cycle.length" :data="cycleChart" :options="barOpts('Days / packages', false, true)" />
              <div v-else class="empty">No Completed State Changes In This Range.</div>
            </div>
          </div>
        </v-col>

        <!-- Throughput -->
        <v-col cols="12" md="6">
          <div class="card">
            <div class="card-h"><v-icon size="18" color="primary" class="mr-2">mdi-chart-line</v-icon>Throughput Per Month</div>
            <div class="chart-box">
              <Line v-if="data.throughput?.length" :data="throughputChart" :options="lineOpts" />
              <div v-else class="empty">No Data.</div>
            </div>
          </div>
        </v-col>

        <!-- Aging packages -->
        <v-col cols="12">
          <div class="card">
            <div class="card-h">
              <v-icon size="18" color="orange" class="mr-2">mdi-clock-alert-outline</v-icon>
              Aging Packages (Same State For {{ agingDays }}+ Days)
              <v-chip size="x-small" class="ml-2" color="orange" variant="flat">{{ aging.length }}</v-chip>
            </div>
            <v-data-table :headers="agingHeaders" :items="aging" density="compact" :items-per-page="10" class="an-table"
                          no-data-text="No aging packages.">
              <template #item.Name="{ item }">
                <a href="#" class="pkg-link" @click.prevent="$emit('open-package', item.Id)">{{ item.Name }}</a>
              </template>
              <template #item.DaysInState="{ item }">
                <v-chip size="x-small" :color="item.DaysInState >= agingDays * 2 ? 'error' : 'orange'" variant="flat">{{ item.DaysInState }} d</v-chip>
              </template>
              <template #item.InStateSince="{ item }">{{ fmtDate(item.InStateSince) }}</template>
            </v-data-table>
          </div>
        </v-col>

        <!-- Approver turnaround -->
        <v-col cols="12" lg="8" class="an-col">
          <div class="card">
            <div class="card-h"><v-icon size="18" color="green" class="mr-2">mdi-account-check</v-icon>Approver Turnaround</div>
            <v-data-table :headers="approverHeaders" :items="approvers" density="compact" :items-per-page="10" class="an-table"
                          no-data-text="No Approval Tasks In This Range.">
              <template #item.AvgHours="{ item }">{{ fmtHours(item.AvgHours) }}</template>
              <template #item.MaxHours="{ item }">{{ fmtHours(item.MaxHours) }}</template>
              <template #item.Overdue="{ item }">
                <v-chip v-if="item.Overdue" size="x-small" color="error" variant="flat">{{ item.Overdue }}</v-chip>
                <span v-else>0</span>
              </template>
            </v-data-table>
          </div>
        </v-col>

        <!-- Cron health -->
        <v-col cols="12" lg="4" class="an-col">
          <div class="card">
            <div class="card-h"><v-icon size="18" color="blue-grey" class="mr-2">mdi-calendar-sync</v-icon>Background Job Health</div>
            <div v-for="j in data.cronJobs || []" :key="j.name" class="job">
              <span class="dot" :class="healthClass(j.health)" />
              <div class="flex-grow-1">
                <div class="job-name">{{ j.label }}</div>
                <div class="job-sub">{{ j.schedule }}</div>
              </div>
              <div class="text-right">
                <div class="job-health" :class="healthClass(j.health)">{{ j.health }}</div>
                <div class="job-sub">{{ j.lastRun ? 'Last run ' + fmtDateTime(j.lastRun) : '' }}</div>
              </div>
            </div>
            <div v-if="!data.cronJobs?.length" class="empty">Not available.</div>
          </div>
        </v-col>

        <!-- Supplier review -->
        <v-col cols="12">
          <div class="card">
            <div class="card-h"><v-icon size="18" color="orange" class="mr-2">mdi-truck-delivery</v-icon>Supplier Packages: Review Time By Sender</div>
            <v-row dense>
              <v-col cols="12" class="an-col">
                <div class="chart-box chart-box-sm">
                  <Bar v-if="suppliers.length" :data="supplierChart" :options="barOpts('Days to first review', true)" />
                  <div v-else class="empty">No Supplier Packages In This Range.</div>
                </div>
              </v-col>
              <v-col cols="12" class="an-col">
                <v-data-table :headers="supplierHeaders" :items="suppliers" density="compact" :items-per-page="8" class="an-table"
                              no-data-text="No Supplier Packages In This Range.">
                  <template #item.AvgDaysToReview="{ item }">{{ item.AvgDaysToReview ?? '–' }}</template>
                  <template #item.MaxDaysToReview="{ item }">{{ item.MaxDaysToReview ?? '–' }}</template>
                </v-data-table>
              </v-col>
            </v-row>
          </div>
        </v-col>
      </v-row>
    </template>
  </div>

  <!-- Off-screen copies of the Dashboard (Packages and Supplier) for the PDF export only -->
  <div v-if="pdfDash.show" class="pdf-offscreen" aria-hidden="true">
    <div ref="dashPkgEl" class="pdf-dash">
      <DashboardHome view="packages" :packages="pdfDash.packages" :supplier-packages="pdfDash.suppliers" :exchanges="pdfDash.exchanges" />
    </div>
    <div ref="dashSupEl" class="pdf-dash">
      <DashboardHome view="supplier" :packages="pdfDash.packages" :supplier-packages="pdfDash.suppliers" :exchanges="pdfDash.exchanges" />
    </div>
  </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { Bar, Line } from 'vue-chartjs'
import { Chart as ChartJS, Tooltip, Legend, CategoryScale, LinearScale, BarElement, LineElement, PointElement, Filler } from 'chart.js'
import { authApi } from '../composables/useAuthApi.js'
import { onLiveChange, LIVE_REFRESH_MS } from '../composables/useLiveUpdates.js'
import DashboardHome from './DashboardHome.vue'

ChartJS.register(Tooltip, Legend, CategoryScale, LinearScale, BarElement, LineElement, PointElement, Filler)
defineEmits(['open-package'])

const programName = localStorage.getItem('programName') || ''
const days = ref(90)
const agingDays = ref(14)
const rangeItems = [
  { title: 'Last 30 days', value: 30 }, { title: 'Last 90 days', value: 90 },
  { title: 'Last 180 days', value: 180 }, { title: 'Last 365 days', value: 365 }
]
const agingItems = [
  { title: 'Aging after 7 days', value: 7 }, { title: 'Aging after 14 days', value: 14 },
  { title: 'Aging after 30 days', value: 30 }, { title: 'Aging after 60 days', value: 60 }
]

const data = ref(null)
const loading = ref(false)
const error = ref('')

async function load () {
  loading.value = true
  error.value = ''
  try {
    const res = await authApi.get('/analytics/overview', { params: { days: days.value, agingDays: agingDays.value } })
    data.value = res.data?.data || null
  } catch (e) {
    error.value = e.response?.data?.error || e.response?.data?.message || 'Could not load analytics.'
  } finally {
    loading.value = false
  }
}
onMounted(load)

// Live updates: reload the figures when packages, approvals, supplier packages or exchanges change in
// this program (SSE stream, or the polling fallback). Quiet reload: no loading bar, no error banner.
const lastLiveUpdate = ref(null)
async function liveReload () {
  if (exportingPdf.value || loading.value) return
  try {
    const res = await authApi.get('/analytics/overview', { params: { days: days.value, agingDays: agingDays.value } })
    if (res.data?.data) { data.value = res.data.data; lastLiveUpdate.value = new Date() }
  } catch { /* keep the figures on screen */ }
}
onLiveChange(['packages', 'approvals', 'suppliers', 'exchange'], liveReload)
// Also refresh every 15 s (job health, time-based figures such as aging); paused while the tab is hidden
let liveTimer = null
onMounted(() => { liveTimer = setInterval(() => { if (!document.hidden) liveReload() }, LIVE_REFRESH_MS) })
onUnmounted(() => clearInterval(liveTimer))

const s = computed(() => data.value?.summary || {})
const cycle = computed(() => data.value?.cycleTime || [])
const aging = computed(() => data.value?.aging || [])
const approvers = computed(() => data.value?.approvers || [])
const suppliers = computed(() => data.value?.suppliers || [])

const kpis = computed(() => [
  { label: 'Packages Created', value: s.value.packagesCreated, icon: 'mdi-package-variant-plus', gradient: 'linear-gradient(135deg,#003c5a,#005685)' },
  { label: 'Packages Released', value: s.value.packagesReleased, icon: 'mdi-check-decagram', gradient: 'linear-gradient(135deg,#1b5e20,#43a047)' },
  { label: 'Packages Obsolete', value: s.value.packagesObsolete, icon: 'mdi-archive-outline', gradient: 'linear-gradient(135deg,#4e342e,#8d6e63)' },
  { label: 'Open Packages', value: s.value.openPackages, icon: 'mdi-progress-clock', gradient: 'linear-gradient(135deg,#01579b,#0288d1)' },
  { label: 'First-Pass Approval', value: s.value.firstPassRate == null ? null : s.value.firstPassRate + '%', icon: 'mdi-thumb-up-outline', gradient: 'linear-gradient(135deg,#00695c,#00897b)' },
  { label: 'Pending Tasks', value: s.value.pendingTasks, icon: 'mdi-account-clock', gradient: 'linear-gradient(135deg,#e65100,#ff9800)' },
  { label: 'Overdue Tasks', value: s.value.overdueTasks, icon: 'mdi-alert-circle-outline', gradient: 'linear-gradient(135deg,#b71c1c,#e53935)' },
  { label: 'Supplier Packages Received', value: s.value.supplierReceived, icon: 'mdi-inbox-arrow-down', gradient: 'linear-gradient(135deg,#4a148c,#7b1fa2)' },
  { label: 'Supplier Pending Review', value: s.value.supplierPending, icon: 'mdi-eye-outline', gradient: 'linear-gradient(135deg,#37474f,#607d8b)' }
])

const stateColors = { 'Draft': '#90a4ae', 'In Work': '#0288d1', 'In Approval': '#ff9800', 'Released': '#43a047', 'Obsolete': '#8d6e63', 'Exchange': '#7b1fa2' }
const CYCLE_STATES = ['Draft', 'In Work', 'In Approval', 'Released', 'Exchange', 'Obsolete']
const cycleChart = computed(() => {
  const by = Object.fromEntries(cycle.value.map(r => [r.State, r]))
  const extra = cycle.value.map(r => r.State).filter(n => !CYCLE_STATES.includes(n))
  const labels = [...CYCLE_STATES, ...extra]
  return {
    labels,
    datasets: [
      { label: 'Avg days', data: labels.map(n => by[n]?.AvgDays ?? 0), backgroundColor: labels.map(n => stateColors[n] || '#546e7a'), borderRadius: 4 },
      { label: 'Packages', data: labels.map(n => by[n]?.Samples ?? 0), backgroundColor: '#263238', borderRadius: 4 }
    ]
  }
})
const throughputChart = computed(() => {
  const t = data.value?.throughput || []
  return {
    labels: t.map(r => r.Month),
    datasets: [
      { label: 'Created', data: t.map(r => r.Created), borderColor: '#005685', backgroundColor: 'rgba(0,86,133,.12)', fill: true, tension: .3 },
      { label: 'Released', data: t.map(r => r.Released), borderColor: '#43a047', backgroundColor: 'transparent', tension: .3 },
      { label: 'Supplier received', data: t.map(r => r.SupplierReceived), borderColor: '#ff9800', backgroundColor: 'transparent', tension: .3 }
    ]
  }
})
const supplierChart = computed(() => {
  const rows = suppliers.value.filter(r => r.AvgDaysToReview != null).slice(0, 10)
  return {
    labels: rows.map(r => r.Sender),
    datasets: [{ label: 'Avg days', data: rows.map(r => r.AvgDaysToReview), backgroundColor: '#ff9800', borderRadius: 4 }]
  }
})

function barOpts (axisTitle, horizontal = false, legend = false) {
  const valueAxis = { beginAtZero: true, title: { display: true, text: axisTitle, font: { size: 10 } }, grid: { color: 'rgba(0,0,0,.05)' }, ticks: { font: { size: 10 } } }
  const catAxis = { grid: { display: false }, ticks: { font: { size: 10 } } }
  return {
    responsive: true, maintainAspectRatio: false, indexAxis: horizontal ? 'y' : 'x',
    plugins: { legend: legend ? { position: 'bottom', labels: { boxWidth: 10, font: { size: 10 } } } : { display: false } },
    scales: horizontal ? { x: valueAxis, y: catAxis } : { x: catAxis, y: valueAxis }
  }
}
const lineOpts = {
  responsive: true, maintainAspectRatio: false,
  plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, font: { size: 10 }, usePointStyle: true } } },
  scales: { y: { beginAtZero: true, ticks: { precision: 0, font: { size: 10 } }, grid: { color: 'rgba(0,0,0,.05)' } }, x: { grid: { display: false }, ticks: { font: { size: 10 } } } }
}

const agingHeaders = [
  { title: 'Package', key: 'Name' }, { title: 'Title', key: 'Title' }, { title: 'State', key: 'Status' },
  { title: 'Owner', key: 'Owner' }, { title: 'In state since', key: 'InStateSince' }, { title: 'Days', key: 'DaysInState', align: 'end' }
]
const approverHeaders = [
  { title: 'Approver', key: 'Approver' }, { title: 'Done', key: 'Completed', align: 'end' },
  { title: 'Approved', key: 'Approved', align: 'end' }, { title: 'Rejected', key: 'Rejected', align: 'end' },
  { title: 'Pending', key: 'Pending', align: 'end' }, { title: 'Overdue', key: 'Overdue', align: 'end' },
  { title: 'Avg response', key: 'AvgHours', align: 'end' }, { title: 'Slowest', key: 'MaxHours', align: 'end' }
]
const supplierHeaders = [
  { title: 'Sender', key: 'Sender' }, { title: 'Received', key: 'Received', align: 'end' },
  { title: 'Pending', key: 'Pending', align: 'end' }, { title: 'In Review', key: 'InReview', align: 'end' },
  { title: 'Rejected', key: 'Rejected', align: 'end' }, { title: 'Avg days', key: 'AvgDaysToReview', align: 'end' },
  { title: 'Max days', key: 'MaxDaysToReview', align: 'end' }
]

function fmtDate (d) { try { return d ? new Date(d).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }) : '' } catch { return '' } }
function fmtDateTime (d) { try { return new Date(d).toLocaleString('en-US', { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) } catch { return '' } }
function fmtHours (h) {
  if (h == null) return '–'
  return h < 48 ? h + ' h' : (Math.round(h / 2.4) / 10) + ' d'
}
function healthClass (h) { return h === 'OK' ? 'ok' : h === 'Disabled' ? 'off' : 'warn' }

// ── PDF export: the page exactly as shown, A4 landscape, split over pages ──
const pageEl = ref(null)
const exportingPdf = ref(false)

async function loadLogo () {
  try {
    const img = new Image()
    await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; img.src = '/kplmLogo/kplm-logo.svg' })
    const c = document.createElement('canvas')
    c.width = 284; c.height = 65
    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height)
    return c.toDataURL('image/png')
  } catch { return null }
}

// Dashboards rendered off-screen only while exporting (same component as the Dashboard page)
const pdfDash = reactive({ show: false, packages: [], suppliers: [], exchanges: [] })
const dashPkgEl = ref(null)
const dashSupEl = ref(null)

async function loadDashboardForPdf () {
  const [p, s, e] = await Promise.allSettled([
    authApi.get('/packages'), authApi.get('/supplier-packages'), authApi.get('/exchange')
  ])
  pdfDash.packages = p.status === 'fulfilled' ? (p.value.data?.data || []) : []
  pdfDash.suppliers = s.status === 'fulfilled' ? (s.value.data?.data || []) : []
  pdfDash.exchanges = e.status === 'fulfilled' ? (e.value.data?.data || []) : []
  pdfDash.show = true
  await nextTick()
  await new Promise(r => setTimeout(r, 900)) // let Chart.js finish drawing (animations off on these copies)
}

// Safe page-break positions (CSS px from the top of el): the bottom edge of every card / row / column,
// so a page never cuts through a card. Cards taller than a page are still split (no other choice).
const BREAK_SELECTORS = '.v-row, .v-col, [class*="v-col-"], .kpi, .card, .an-head, .welcome-banner, .kpi-card, .chart-card, .v-data-table, .v-alert'
function breakPoints (el) {
  const top = el.getBoundingClientRect().top
  const pts = new Set([0, Math.ceil(el.scrollHeight)])
  el.querySelectorAll(BREAK_SELECTORS).forEach(n => {
    const r = n.getBoundingClientRect()
    if (r.height > 0) { pts.add(Math.round(r.top - top)); pts.add(Math.round(r.bottom - top)) }
  })
  return [...pts].sort((a, b) => a - b)
}
// A break point is safe only if it does not fall inside a card (top < y < bottom of any card)
function safeBreaks (el) {
  const top = el.getBoundingClientRect().top
  const cards = [...el.querySelectorAll('.kpi, .card, .an-head, .welcome-banner, .kpi-card, .chart-card, .hero, .dash-header')]
    .map(n => { const r = n.getBoundingClientRect(); return [r.top - top, r.bottom - top] })
    .filter(([a, b]) => b - a > 0)
  return breakPoints(el).filter(y => !cards.some(([a, b]) => y > a + 1 && y < b - 1))
}

// Cut a canvas into page slices of at most maxPx, ending each slice at the lowest safe break that fits
function planSlices (canvasH, scale, breaksCss, maxPx) {
  const breaks = breaksCss.map(y => Math.round(y * scale)).filter(y => y > 0 && y <= canvasH)
  const slices = []
  let start = 0
  while (start < canvasH - 2) {
    const limit = start + maxPx
    if (limit >= canvasH) { slices.push([start, canvasH]); break }
    const fit = breaks.filter(y => y > start + maxPx * 0.25 && y <= limit)
    const end = fit.length ? fit[fit.length - 1] : limit // no safe break: hard cut (card taller than a page)
    slices.push([start, end])
    start = end
  }
  return slices
}

async function exportPdf () {
  if (!pageEl.value || !data.value) return
  exportingPdf.value = true
  try {
    const [{ jsPDF }, { default: html2canvas }] = await Promise.all([import('jspdf'), import('html2canvas')])
    const SCALE = 2
    // html2canvas lays the page out again in a clone at windowWidth, and Vuetify's responsive columns can wrap
    // differently there than on the live page. So the safe break positions are measured in that clone,
    // which is the exact layout that ends up in the image.
    const capture = async el => {
      let breaks = []
      const canvas = await html2canvas(el, {
        scale: SCALE, useCORS: true, backgroundColor: '#eef2f7', logging: false, windowWidth: el.scrollWidth,
        onclone: (_doc, cloned) => { try { breaks = safeBreaks(cloned) } catch { breaks = [] } }
      })
      return { canvas, breaks, cssW: canvas.width / SCALE }
    }

    // 1) Analytics page as shown, 2) Packages dashboard, 3) Supplier dashboard
    const sections = [{ title: 'Analytics', ...(await capture(pageEl.value)) }]
    try {
      await loadDashboardForPdf()
      if (dashPkgEl.value) sections.push({ title: 'Dashboard - Packages', ...(await capture(dashPkgEl.value)) })
      if (dashSupEl.value) sections.push({ title: 'Dashboard - Supplier Packages', ...(await capture(dashSupEl.value)) })
    } finally {
      pdfDash.show = false
    }
    const logo = await loadLogo()

    const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' })
    const pageW = pdf.internal.pageSize.getWidth()
    const pageH = pdf.internal.pageSize.getHeight()
    const margin = 8, headH = 14, footH = 10
    const contentW = pageW - margin * 2
    const contentH = pageH - headH - footH - margin
    const generated = new Date().toLocaleString('en-US')
    const prog = programName || 'Program'
    const docTitle = `Analytics & Dashboard - ${prog}`

    // Plan the pages first so the footer can say "Page x of y"; slices end on card boundaries
    const plan = []
    for (const s of sections) {
      const pxPerMm = s.canvas.width / contentW
      const maxPx = Math.floor(contentH * pxPerMm)
      const scale = s.canvas.width / s.cssW
      const slices = planSlices(s.canvas.height, scale, s.breaks, maxPx)
      slices.forEach(([y0, y1], i) => plan.push({ s, i, n: slices.length, pxPerMm, y0, y1 }))
    }

    pdf.setProperties({ title: docTitle, subject: 'PLM Analytics and Dashboard', creator: 'VCP Supplier Collaboration' })
    plan.forEach(({ s, i, n, pxPerMm, y0, y1 }, pageNo) => {
      if (pageNo > 0) pdf.addPage()
      // Header bar: "Analytics & Dashboard - JBDTA | <section>"
      pdf.setFillColor(0, 60, 90); pdf.rect(0, 0, pageW, headH - 2, 'F')
      pdf.setTextColor(255, 255, 255); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(12)
      pdf.text(docTitle, margin, 8)
      const tw = pdf.getTextWidth(docTitle)
      pdf.setFont('helvetica', 'normal'); pdf.setFontSize(10)
      pdf.text(`|  ${s.title}${n > 1 ? ` (${i + 1}/${n})` : ''}`, margin + tw + 3, 8)
      pdf.setFontSize(9)
      pdf.text(`Last ${days.value} days · aging after ${agingDays.value} days · generated ${generated}`, pageW - margin, 8, { align: 'right' })

      // Slice of the captured section (between two safe breaks)
      const h = y1 - y0
      const part = document.createElement('canvas')
      part.width = s.canvas.width; part.height = h
      part.getContext('2d').drawImage(s.canvas, 0, y0, s.canvas.width, h, 0, 0, s.canvas.width, h)
      pdf.addImage(part.toDataURL('image/jpeg', 0.92), 'JPEG', margin, headH, contentW, h / pxPerMm)

      // Footer bar
      pdf.setFillColor(0, 60, 90); pdf.rect(0, pageH - footH, pageW, footH, 'F')
      if (logo) { try { pdf.addImage(logo, 'PNG', margin, pageH - footH + 2, 26, 6) } catch { /* no logo */ } }
      pdf.setTextColor(255, 255, 255); pdf.setFontSize(8)
      pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd. All rights reserved.`, pageW / 2, pageH - 4, { align: 'center' })
      pdf.text(`Page ${pageNo + 1} of ${plan.length}`, pageW - margin, pageH - 4, { align: 'right' })
    })
    pdf.save(`analytics-dashboard-${prog.replace(/\W+/g, '_')}-${new Date().toISOString().slice(0, 10)}.pdf`)
  } catch (e) {
    error.value = 'PDF export failed: ' + (e?.message || e)
  } finally {
    exportingPdf.value = false
  }
}

// ── CSV export of all tables ──
function exportCsv () {
  const esc = v => { const t = v == null ? '' : String(v); return /[",\n]/.test(t) ? '"' + t.replace(/"/g, '""') + '"' : t }
  const section = (title, rows) => {
    if (!rows?.length) return [title, '(no data)', '']
    const cols = Object.keys(rows[0]).filter(c => c !== 'Id')
    return [title, cols.join(','), ...rows.map(r => cols.map(c => esc(r[c])).join(',')), '']
  }
  const lines = [
    `PLM Analytics,${esc(programName)},last ${days.value} days,generated ${new Date().toISOString()}`, '',
    ...section('Summary', [s.value]),
    ...section('Cycle time (days per state)', cycle.value),
    ...section('Throughput per month', data.value.throughput),
    ...section(`Aging packages (${agingDays.value}+ days)`, aging.value),
    ...section('Approver turnaround', approvers.value),
    ...section('Supplier review time', suppliers.value)
  ]
  const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = `plm-analytics-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(a.href)
}
</script>

<style scoped>
.analytics { padding-bottom: 24px; }
.live-dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #69f0ae; margin: 0 4px 1px 8px; vertical-align: middle; box-shadow: 0 0 0 0 rgba(105,240,174,.7); animation: live-pulse 2s infinite; }
@keyframes live-pulse { 0% { box-shadow: 0 0 0 0 rgba(105,240,174,.7); } 70% { box-shadow: 0 0 0 6px rgba(105,240,174,0); } 100% { box-shadow: 0 0 0 0 rgba(105,240,174,0); } }
/* Dashboard copies rendered outside the visible area while the PDF is built (same width as the page) */
.pdf-offscreen { position: fixed; left: -10000px; top: 0; width: 1280px; pointer-events: none; z-index: -1; }
.pdf-dash { width: 1280px; padding: 16px; background: #eef2f7; }
.an-head { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; padding: 16px 20px; margin-bottom: 16px; border-radius: 12px; background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); }

/* Header controls: glass-style dropdowns and buttons with hover */
.an-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.an-select :deep(.v-field) {
  border-radius: 10px; background: rgba(255,255,255,.14) !important; color: #fff;
  border: 1px solid rgba(255,255,255,.35); box-shadow: none !important;
  transition: background .2s, border-color .2s, box-shadow .2s;
}
.an-select :deep(.v-field:hover) { background: rgba(255,255,255,.24) !important; border-color: rgba(255,255,255,.7); }
.an-select :deep(.v-field--focused) { background: rgba(255,255,255,.28) !important; border-color: #fff; box-shadow: 0 0 0 3px rgba(255,255,255,.25) !important; }
.an-select :deep(.v-field__input), .an-select :deep(.v-select__selection-text) { color: #fff; font-size: 13px; font-weight: 600; }
.an-select :deep(.v-field__prepend-inner .v-icon), .an-select :deep(.v-field__append-inner .v-icon) { color: #fff; opacity: .9; }

.an-btn {
  display: inline-flex; align-items: center; gap: 6px; height: 40px; padding: 0 16px;
  border-radius: 10px; border: 1px solid rgba(255,255,255,.55); background: #fff; color: #005685;
  font-size: 13px; font-weight: 700; letter-spacing: .4px; cursor: pointer;
  box-shadow: 0 2px 6px rgba(0,0,0,.15);
  transition: background .2s, color .2s, transform .15s, box-shadow .2s;
}
.an-btn .v-icon { color: inherit; }
.an-btn:hover:not(:disabled) { background: #ffb300; color: #00344f; border-color: #ffb300; transform: translateY(-1px); box-shadow: 0 6px 14px rgba(0,0,0,.25); }
.an-btn:active:not(:disabled) { transform: translateY(0); box-shadow: 0 2px 6px rgba(0,0,0,.2); }
.an-btn:focus-visible { outline: 3px solid rgba(255,255,255,.6); outline-offset: 2px; }
.an-btn:disabled { opacity: .55; cursor: not-allowed; }
.kpi { position: relative; border-radius: 12px; padding: 14px 16px; color: #fff; min-height: 86px; overflow: hidden; box-shadow: 0 2px 8px rgba(0,0,0,.12); }
.kpi-val { font-size: 26px; font-weight: 800; line-height: 1.1; }
.kpi-lbl { font-size: 12px; opacity: .9; margin-top: 4px; }
.kpi-ico { position: absolute; right: 12px; top: 12px; opacity: .35; }
.card { background: #fff; border-radius: 12px; padding: 14px 16px; box-shadow: 0 1px 6px rgba(0,0,0,.08); height: 100%; }
.card-h { display: flex; align-items: center; font-size: 14px; font-weight: 700; color: #1a1a2e; margin-bottom: 10px; }
.chart-box { height: 260px; position: relative; width: 100%; min-width: 0; overflow: hidden; }
.chart-box-sm { height: 200px; }
.chart-box :deep(canvas) { max-width: 100% !important; }
/* Grid columns may shrink below their content (stops charts / tables pushing into the next column) */
.an-col, .analytics :deep(.v-col) { min-width: 0; }
.card { min-width: 0; overflow: hidden; }
.an-table { overflow-x: auto; }
.an-table :deep(th) { white-space: nowrap; }
.empty { display: flex; align-items: center; justify-content: center; height: 100%; min-height: 80px; color: #999; font-size: 13px; }
.an-table :deep(th) { font-size: 12px !important; font-weight: 700 !important; }
.an-table :deep(td) { font-size: 12px !important; }
.pkg-link { color: #005685; font-weight: 600; text-decoration: none; }
.pkg-link:hover { text-decoration: underline; }
.job { display: flex; align-items: center; gap: 10px; padding: 9px 0; border-bottom: 1px solid #eef1f4; }
.job:last-child { border-bottom: none; }
.job-name { font-size: 13px; font-weight: 600; }
.job-sub { font-size: 11px; color: #888; }
.job-health { font-size: 12px; font-weight: 700; }
.dot { width: 10px; height: 10px; border-radius: 50%; flex-shrink: 0; }
.dot.ok { background: #2e7d32; } .dot.warn { background: #ff9800; } .dot.off { background: #bdbdbd; }
.job-health.ok { color: #2e7d32; } .job-health.warn { color: #e65100; } .job-health.off { color: #888; }
</style>

<style>
/* Dropdown menu of the Analytics filters (rendered in an overlay, so not scoped) */
.an-menu .v-list { border-radius: 10px !important; padding: 4px !important; box-shadow: 0 8px 24px rgba(0,0,0,.18) !important; }
.an-menu .v-list-item { border-radius: 8px; min-height: 36px !important; font-size: 13px; transition: background .15s; }
.an-menu .v-list-item:hover { background: #e3f2fd; }
.an-menu .v-list-item--active { background: #005685 !important; color: #fff !important; }
.an-menu .v-list-item--active .v-list-item__overlay { opacity: 0 !important; }
</style>
