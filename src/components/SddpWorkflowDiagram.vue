<template>
  <!-- SDDP review lifecycle:
       Pending -> In Review -> Ready For Import -> (Manual Import | Auto Import) -> Imported
       Auto Import failure -> Failed; In Review -> Rejected (reject) or Failed (cancel) -->
  <div class="wfd">
    <svg :viewBox="`0 0 ${W} ${H}`" class="wfd-svg" role="img" :aria-label="`Supplier package workflow, current status ${status}`">
      <defs>
        <marker v-for="m in markers" :id="m.id" :key="m.id" viewBox="0 0 10 10" refX="9" refY="5"
                markerWidth="7" markerHeight="7" orient="auto-start-reverse">
          <path d="M0,0 L10,5 L0,10 z" :fill="m.color" />
        </marker>
        <filter :id="uid + '-glow'" x="-30%" y="-30%" width="160%" height="160%">
          <feDropShadow dx="0" dy="2" stdDeviation="3" :flood-color="glowColor" flood-opacity=".35" />
        </filter>
      </defs>

      <!-- Edges -->
      <g v-for="e in edges" :key="e.id">
        <path :d="e.d" fill="none" :stroke="edgeColor(e)" :stroke-width="isTaken(e) ? 2.4 : 1.6"
              :marker-end="`url(#${markerFor(e)})`" />
        <text v-if="e.label" :x="e.lx" :y="e.ly" class="wfd-edge-label" :fill="isTaken(e) ? edgeColor(e) : '#8a94a3'"
              :text-anchor="e.anchor || 'middle'">{{ e.label }}</text>
      </g>

      <!-- Status nodes (ellipses) and import steps (rounded boxes) -->
      <g v-for="n in nodesDef" :key="n.id" class="wfd-node" :class="nodeClass(n)">
        <title>{{ tooltip(n) }}</title>
        <ellipse v-if="!n.step" :cx="n.x" :cy="n.y" :rx="n.rx" :ry="RY"
                 :filter="n.id === status ? `url(#${uid}-glow)` : null" />
        <rect v-else :x="n.x - n.rx" :y="n.y - STEP_H / 2" :width="n.rx * 2" :height="STEP_H" rx="9" />
        <text :x="n.x" :y="n.y + 1" text-anchor="middle" dominant-baseline="middle" class="wfd-node-label">{{ n.label }}</text>
        <g v-if="isDone(n)">
          <circle :cx="n.x + n.rx - 8" :cy="n.y - (n.step ? STEP_H / 2 : RY) + 6" r="8" class="wfd-badge" />
          <path :d="`M${n.x + n.rx - 12} ${n.y - (n.step ? STEP_H / 2 : RY) + 6} l3 3 l5 -6`" class="wfd-badge-check" />
        </g>
      </g>
    </svg>

    <div class="wfd-legend">
      <span><i class="lg lg-done" />Completed</span>
      <span><i class="lg lg-active" />Current</span>
      <span><i class="lg lg-end" />Closed (rejected / failed)</span>
      <span><i class="lg lg-future" />Not reached</span>
      <span><i class="lg-box" />Import step</span>
      <span><i class="lg-line lg-taken" />Path taken</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  /** Current ImportStatus: Pending, In Review, Ready For Import, Imported, Rejected, Failed */
  status: { type: String, default: 'Pending' },
  /** SupplierPackageHistory rows: { Action, Detail, CreatedAt } */
  history: { type: Array, default: () => [] },
  /** SupplierPackages.RejectionComment (holds "Import method: ..." after an import) */
  comment: { type: String, default: '' }
})

const uid = 'sddp-' + Math.random().toString(36).slice(2, 8)
const W = 1000, H = 262, RY = 24, STEP_H = 36
const Y = 88
const nodesDef = [
  { id: 'Pending', label: 'Pending', x: 85, y: Y, rx: 58 },
  { id: 'In Review', label: 'In Review', x: 290, y: Y, rx: 62 },
  { id: 'Ready For Import', label: 'Ready For Import', x: 520, y: Y, rx: 86 },
  { id: 'manual', label: 'Manual Import', x: 740, y: 34, rx: 66, step: true },
  { id: 'auto', label: 'Auto Import', x: 740, y: 142, rx: 66, step: true },
  { id: 'Imported', label: 'Imported', x: 925, y: Y, rx: 62 },
  { id: 'Rejected', label: 'Rejected', x: 250, y: 200, rx: 60 },
  { id: 'Failed', label: 'Failed', x: 925, y: 205, rx: 56 }
]
const N = Object.fromEntries(nodesDef.map(n => [n.id, n]))
const ENDS = ['Rejected', 'Failed']

// ── What happened, from status, history and the saved import method ──
// Only the history after the last "Moved back to In Review" counts: a move back starts a new review round,
// so an earlier approval must not keep Ready For Import green.
const currentRound = computed(() => {
  const list = props.history
    .map((h, i) => ({ h, i, t: h.CreatedAt ? new Date(h.CreatedAt).getTime() : 0 }))
    .sort((a, b) => (a.t - b.t) || (b.i - a.i)) // oldest first (API returns newest first)
    .map(x => x.h)
  let start = 0
  list.forEach((h, i) => { if (/Moved back to In Review/i.test(h.Detail || '')) start = i + 1 })
  return list.slice(start)
})
const historyText = computed(() => currentRound.value.map(h => `${h.Action || ''} ${h.Detail || ''}`).join('\n'))
const reviewed = computed(() => props.status !== 'Pending' || /FILE_DOWNLOADED|In Review/i.test(historyText.value))
const approved = computed(() => ['Ready For Import', 'Imported'].includes(props.status) ||
  /Status changed to Ready For Import/i.test(historyText.value))
const importMethod = computed(() => {
  const m = `${props.comment}\n${historyText.value}`.match(/Import method:\s*([^\n.]+)/i)
  if (!m) return props.status === 'Imported' ? 'manual' : null // imported before methods were saved
  return /auto/i.test(m[1]) ? 'auto' : 'manual'
})
// Failed after approval with Auto Import = auto import failure; otherwise the review was cancelled
const autoFailed = computed(() => props.status === 'Failed' && approved.value)

const takenIds = computed(() => {
  const t = new Set()
  if (reviewed.value) t.add('e-review')
  if (approved.value) t.add('e-approve')
  if (props.status === 'Imported' && importMethod.value === 'manual') { t.add('e-manual-in'); t.add('e-manual-out') }
  if (props.status === 'Imported' && importMethod.value === 'auto') { t.add('e-auto-in'); t.add('e-auto-ok') }
  if (autoFailed.value) { t.add('e-auto-in'); t.add('e-auto-fail') }
  if (props.status === 'Rejected') t.add('e-reject')
  if (props.status === 'Failed' && !autoFailed.value) t.add('e-cancel')
  return t
})
const reachedIds = computed(() => {
  const r = new Set(['Pending'])
  if (reviewed.value) r.add('In Review')
  if (approved.value) r.add('Ready For Import')
  if (takenIds.value.has('e-manual-in')) r.add('manual')
  if (takenIds.value.has('e-auto-in')) r.add('auto')
  r.add(props.status)
  return r
})

const isEnd = id => ENDS.includes(id)
function isDone (n) { return n.id !== props.status && reachedIds.value.has(n.id) && !isEnd(n.id) }
function nodeClass (n) {
  const base = n.step ? 'is-step ' : ''
  if (n.id === props.status) return base + (isEnd(n.id) ? 'n-end' : 'n-active')
  if (isDone(n)) return base + 'n-done'
  return base + 'n-future'
}
const glowColor = computed(() => (isEnd(props.status) ? '#c62828' : '#005685'))
function tooltip (n) {
  const tips = {
    'Pending': 'Received from the supplier, not opened yet',
    'In Review': 'A reviewer downloaded the files',
    'Ready For Import': 'Approved by the reviewer; import manually or with Auto Import',
    'manual': 'Imported by hand (3DXML or MDZIP / other)',
    'auto': '3DXML Auto Import: success sets Imported, failure sets Failed',
    'Imported': 'Import finished',
    'Rejected': 'Rejected by the reviewer (reason required)',
    'Failed': autoFailed.value ? 'Auto Import failed' : 'Cancelled by the reviewer, or Auto Import failed'
  }
  const state = n.id === props.status ? 'current' : reachedIds.value.has(n.id) ? 'completed' : 'not reached'
  return `${n.label} (${state}): ${tips[n.id]}`
}

// ── Edges ──
const R = id => N[id].x + N[id].rx
const L = id => N[id].x - N[id].rx
const edges = [
  { id: 'e-review', kind: 'main', label: 'Download files', lx: (R('Pending') + L('In Review')) / 2, ly: Y - 10,
    d: `M${R('Pending')} ${Y} L${L('In Review') - 2} ${Y}` },
  { id: 'e-approve', kind: 'main', label: 'Approve', lx: (R('In Review') + L('Ready For Import')) / 2, ly: Y - 10,
    d: `M${R('In Review')} ${Y} L${L('Ready For Import') - 2} ${Y}` },
  { id: 'e-manual-in', kind: 'main', label: 'Manually', lx: 640, ly: 46, anchor: 'end',
    d: `M${R('Ready For Import') - 6} ${Y - 10} C 640 ${Y - 10}, 640 34, ${L('manual') - 2} 34` },
  { id: 'e-auto-in', kind: 'main', label: 'Auto', lx: 636, ly: 136, anchor: 'end',
    d: `M${R('Ready For Import') - 6} ${Y + 10} C 640 ${Y + 10}, 640 142, ${L('auto') - 2} 142` },
  { id: 'e-manual-out', kind: 'main', label: '',
    d: `M${R('manual')} 34 C 840 34, 850 ${Y - 14}, ${L('Imported') + 6} ${Y - 12}` },
  { id: 'e-auto-ok', kind: 'main', label: 'Succeeded', lx: 846, ly: 118, anchor: 'start',
    d: `M${R('auto')} 136 C 840 136, 850 ${Y + 14}, ${L('Imported') + 6} ${Y + 12}` },
  { id: 'e-auto-fail', kind: 'end', label: 'Failed', lx: 834, ly: 190, anchor: 'end',
    d: `M${R('auto')} 150 C 840 150, 850 ${205 - 10}, ${L('Failed') + 2} 203` },
  { id: 'e-reject', kind: 'end', label: 'Reject', lx: 282, ly: 148, anchor: 'start',
    d: `M270 ${Y + RY} L270 ${200 - RY - 2}` },
  { id: 'e-cancel', kind: 'end', label: 'Cancel review', lx: 620, ly: 244,
    d: `M330 ${Y + RY - 2} L330 250 L${N.Failed.x} 250 L${N.Failed.x} ${205 + RY + 2}` }
]

const COLORS = { main: '#43a047', end: '#c62828', idle: '#c3cad4' }
const isTaken = e => takenIds.value.has(e.id)
const edgeColor = e => isTaken(e) ? COLORS[e.kind] : COLORS.idle
const markers = [
  { id: `${uid}-main`, color: COLORS.main }, { id: `${uid}-end`, color: COLORS.end }, { id: `${uid}-idle`, color: COLORS.idle }
]
const markerFor = e => `${uid}-${isTaken(e) ? e.kind : 'idle'}`
</script>

<style scoped>
.wfd { width: 100%; }
.wfd-svg { width: 100%; height: auto; max-height: 270px; display: block; }
.wfd-node ellipse, .wfd-node rect { stroke-width: 2; transition: fill .2s, stroke .2s; }
.wfd-node-label { font: 600 13px 'Segoe UI', Roboto, Arial, sans-serif; pointer-events: none; }
.is-step .wfd-node-label { font-size: 12px; }
.is-step rect { stroke-dasharray: 4 3; }
.n-done ellipse, .n-done rect { fill: #e8f5e9; stroke: #43a047; }
.n-done .wfd-node-label { fill: #2e7d32; }
.is-step.n-done rect { stroke-dasharray: none; }
.n-active ellipse { fill: #005685; stroke: #003c5a; }
.n-active .wfd-node-label { fill: #fff; font-weight: 700; }
.n-end ellipse { fill: #c62828; stroke: #8e0000; }
.n-end .wfd-node-label { fill: #fff; font-weight: 700; }
.n-future ellipse, .n-future rect { fill: #fff; stroke: #c3cad4; }
.n-future .wfd-node-label { fill: #8a94a3; }
.wfd-node:hover ellipse, .wfd-node:hover rect { stroke-width: 3; }
.wfd-badge { fill: #43a047; stroke: #fff; stroke-width: 1.5; }
.wfd-badge-check { fill: none; stroke: #fff; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }
.wfd-edge-label { font: 600 10.5px 'Segoe UI', Arial, sans-serif; }
.wfd-legend { display: flex; flex-wrap: wrap; justify-content: center; gap: 6px 18px; font-size: 11px; color: #5f6b7a; margin-top: 2px; }
.wfd-legend span { display: inline-flex; align-items: center; gap: 6px; }
.lg { width: 14px; height: 10px; border-radius: 50%; border: 2px solid; display: inline-block; }
.lg-done { background: #e8f5e9; border-color: #43a047; }
.lg-active { background: #005685; border-color: #003c5a; }
.lg-end { background: #c62828; border-color: #8e0000; }
.lg-future { background: #fff; border-color: #c3cad4; }
.lg-box { width: 16px; height: 10px; border-radius: 3px; border: 2px dashed #8a94a3; display: inline-block; }
.lg-line { width: 20px; height: 0; border-top: 2.5px solid; display: inline-block; }
.lg-taken { border-color: #43a047; }
</style>
