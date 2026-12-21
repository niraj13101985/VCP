<template>
  <!-- Package lifecycle as a state diagram: main line Draft -> Obsolete, plus rework, re-route, obsolete and re-exchange paths -->
  <div class="wfd">
    <svg :viewBox="`0 0 ${W} ${H}`" class="wfd-svg" role="img" :aria-label="`Package workflow, current state ${current}`">
      <defs>
        <marker v-for="m in markers" :id="m.id" :key="m.id" viewBox="0 0 10 10" refX="9" refY="5"
                markerWidth="7" markerHeight="7" orient="auto-start-reverse">
          <path d="M0,0 L10,5 L0,10 z" :fill="m.color" />
        </marker>
        <filter :id="uid + '-glow'" x="-30%" y="-30%" width="160%" height="160%">
          <feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="#005685" flood-opacity=".35" />
        </filter>
      </defs>

      <!-- Edges -->
      <g v-for="e in edges" :key="e.id">
        <path :d="e.d" fill="none" :stroke="edgeColor(e)" :stroke-width="edgeTaken(e) ? 2.4 : 1.6"
              :stroke-dasharray="e.dashed ? '5 4' : null" :marker-end="`url(#${markerFor(e)})`" />
        <text v-if="e.label" :x="e.lx" :y="e.ly" class="wfd-edge-label" :fill="edgeTaken(e) ? edgeColor(e) : '#8a94a3'"
              text-anchor="middle">{{ e.label }}</text>
      </g>

      <!-- Nodes -->
      <g v-for="n in nodes" :key="n.state" class="wfd-node" :class="nodeClass(n.state)">
        <title>{{ tooltip(n.state) }}</title>
        <ellipse :cx="n.x" :cy="n.y" :rx="RX" :ry="RY" :filter="n.state === current ? `url(#${uid}-glow)` : null" />
        <text :x="n.x" :y="n.y + 1" text-anchor="middle" dominant-baseline="middle" class="wfd-node-label">{{ n.label }}</text>
        <g v-if="isDone(n.state)">
          <circle :cx="n.x + RX - 8" :cy="n.y - RY + 6" r="8" class="wfd-badge" />
          <path :d="`M${n.x + RX - 12} ${n.y - RY + 6} l3 3 l5 -6`" class="wfd-badge-check" />
        </g>
        <g v-if="n.count > 1">
          <circle :cx="n.x + RX - 8" :cy="n.y + RY - 6" r="8" class="wfd-count" />
          <text :x="n.x + RX - 8" :y="n.y + RY - 5" text-anchor="middle" dominant-baseline="middle" class="wfd-count-text">{{ n.count }}</text>
        </g>
      </g>
    </svg>

    <div class="wfd-legend">
      <span><i class="lg lg-done" />Completed</span>
      <span><i class="lg lg-active" />Current</span>
      <span><i class="lg lg-future" />Not reached</span>
      <span><i class="lg-line lg-taken" />Path taken</span>
      <span><i class="lg-line lg-back" />Rework / re-route</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  /** Current package state (Draft, In Work, In Approval, Released, Exchange, Obsolete) */
  current: { type: String, default: 'Draft' },
  /** PackageWorkflow rows: { FromState, ToState, Action, PerformedAt } */
  transitions: { type: Array, default: () => [] },
  /** Number of re-exchanges (from history RE_EXCHANGED) */
  reExchangeCount: { type: Number, default: 0 },
  /** Number of approval routes on the package (re-route loop on In Approval) */
  routeCount: { type: Number, default: 0 }
})

const uid = 'wfd-' + Math.random().toString(36).slice(2, 8)
const W = 1000, H = 250, RX = 62, RY = 24
const Y = 105
const xs = [75, 230, 395, 560, 725, 900]
const ORDER = ['Draft', 'In Work', 'In Approval', 'Released', 'Exchange', 'Obsolete']
const pos = Object.fromEntries(ORDER.map((s, i) => [s, { x: xs[i], y: Y }]))
pos['Re-Exchange'] = { x: xs[4], y: 210 }

// ── What has happened on this package ──
// Replay the transitions oldest first. A demote (move back on the main line) starts a new round:
// the states and forward arrows beyond the target are cleared, so they no longer show as completed.
const replay = computed(() => {
  const set = new Set()
  const seen = new Set(['Draft'])
  const sorted = props.transitions
    .map((t, i) => ({ t, i, ts: t.PerformedAt ? new Date(t.PerformedAt).getTime() : 0 }))
    .sort((a, b) => (a.ts - b.ts) || (b.i - a.i)) // API returns newest first
    .map(x => x.t)
  for (const t of sorted) {
    const from = ORDER.indexOf(t.FromState), to = ORDER.indexOf(t.ToState)
    set.add(`${t.FromState}>${t.ToState}`)
    seen.add(t.FromState); seen.add(t.ToState)
    if (from >= 0 && to >= 0 && to < from) {
      for (let i = to; i < ORDER.length - 1; i++) set.delete(`${ORDER[i]}>${ORDER[i + 1]}`)
      ORDER.forEach((s, i) => { if (i > to) seen.delete(s) })
      seen.add(t.ToState)
    }
  }
  return { set, seen }
})
const taken = computed(() => {
  const set = new Set(replay.value.set)
  // Packages created before workflow logging: assume the straight line up to the current state
  const ci = ORDER.indexOf(props.current)
  for (let i = 0; i < ci && i < 4; i++) set.add(`${ORDER[i]}>${ORDER[i + 1]}`)
  if (props.reExchangeCount > 0) set.add('Exchange>Re-Exchange')
  if (props.routeCount > 1) set.add('In Approval>In Approval')
  return set
})
const visited = computed(() => {
  const s = new Set(replay.value.seen)
  s.add('Draft'); s.add(props.current)
  if (props.reExchangeCount > 0) s.add('Re-Exchange')
  return s
})
const entries = computed(() => {
  const c = {}
  for (const t of props.transitions) c[t.ToState] = (c[t.ToState] || 0) + 1
  c['Re-Exchange'] = props.reExchangeCount
  return c
})

const nodes = computed(() => [...ORDER, 'Re-Exchange'].map(state => ({
  state, label: state, ...pos[state], count: entries.value[state] || 0
})))

function isDone (s) {
  if (s === props.current) return false
  if (s === 'Re-Exchange') return props.reExchangeCount > 0
  return visited.value.has(s)
}
function nodeClass (s) {
  if (s === props.current) return 'n-active'
  if (isDone(s)) return 'n-done'
  return 'n-future'
}
function tooltip (s) {
  if (s === props.current) return `${s}: current state`
  if (s === 'Re-Exchange') return props.reExchangeCount ? `Re-exchanged ${props.reExchangeCount} time(s)` : 'Re-Exchange: send an Exchange package again'
  return isDone(s) ? `${s}: completed` : `${s}: not reached`
}

// ── Edges (paths drawn between ellipse borders) ──
const r = s => pos[s].x + RX
const l = s => pos[s].x - RX
const edges = [
  ...[0, 1, 2, 3, 4].map(i => ({
    id: `m${i}`, from: ORDER[i], to: ORDER[i + 1], kind: 'main',
    d: `M${r(ORDER[i])} ${Y} L${l(ORDER[i + 1]) - 2} ${Y}`
  })),
  { id: 'demote', from: 'In Approval', to: 'In Work', kind: 'back', label: 'Rejected / Demote',
    d: `M${pos['In Approval'].x} ${Y - RY} L${pos['In Approval'].x} 40 L${pos['In Work'].x} 40 L${pos['In Work'].x} ${Y - RY - 2}`,
    lx: (pos['In Approval'].x + pos['In Work'].x) / 2, ly: 33 },
  { id: 'reroute', from: 'In Approval', to: 'In Approval', kind: 'back', label: 'New route',
    d: `M${pos['In Approval'].x - 18} ${Y + RY - 1} L${pos['In Approval'].x - 18} 165 L${pos['In Approval'].x + 18} 165 L${pos['In Approval'].x + 18} ${Y + RY + 2}`,
    lx: pos['In Approval'].x, ly: 182 },
  { id: 'obs', from: 'Released', to: 'Obsolete', kind: 'side', label: 'Obsolete without Exchange (Leader / Admin, reason required)', dashed: true,
    d: `M${pos.Released.x} ${Y - RY} L${pos.Released.x} 18 L${pos.Obsolete.x} 18 L${pos.Obsolete.x} ${Y - RY - 2}`,
    lx: (pos.Released.x + pos.Obsolete.x) / 2 + 60, ly: 12 },
  { id: 'rex', from: 'Exchange', to: 'Re-Exchange', kind: 'side', label: 'Re-Exchange',
    d: `M${pos.Exchange.x} ${Y + RY} L${pos.Exchange.x} ${210 - RY - 2}`, lx: pos.Exchange.x + 48, ly: 162 }
]

const COLORS = { main: '#43a047', back: '#ef6c00', side: '#7b1fa2', idle: '#c3cad4' }
const edgeTaken = e => taken.value.has(`${e.from}>${e.to}`)
const edgeColor = e => edgeTaken(e) ? COLORS[e.kind] : COLORS.idle
const markers = [
  { id: `${uid}-main`, color: COLORS.main }, { id: `${uid}-back`, color: COLORS.back },
  { id: `${uid}-side`, color: COLORS.side }, { id: `${uid}-idle`, color: COLORS.idle }
]
const markerFor = e => `${uid}-${edgeTaken(e) ? e.kind : 'idle'}`
</script>

<style scoped>
.wfd { width: 100%; }
.wfd-svg { width: 100%; height: auto; max-height: 260px; display: block; }
.wfd-node ellipse { stroke-width: 2; transition: fill .2s, stroke .2s; }
.wfd-node-label { font: 600 13px 'Segoe UI', Roboto, Arial, sans-serif; pointer-events: none; }
.n-done ellipse { fill: #e8f5e9; stroke: #43a047; }
.n-done .wfd-node-label { fill: #2e7d32; }
.n-active ellipse { fill: #005685; stroke: #003c5a; }
.n-active .wfd-node-label { fill: #fff; font-weight: 700; }
.n-future ellipse { fill: #fff; stroke: #c3cad4; }
.n-future .wfd-node-label { fill: #8a94a3; }
.wfd-node:hover ellipse { stroke-width: 3; }
.wfd-badge { fill: #43a047; stroke: #fff; stroke-width: 1.5; }
.wfd-badge-check { fill: none; stroke: #fff; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }
.wfd-count { fill: #ef6c00; stroke: #fff; stroke-width: 1.5; }
.wfd-count-text { font: 700 9px 'Segoe UI', Arial, sans-serif; fill: #fff; }
.wfd-edge-label { font: 600 10.5px 'Segoe UI', Arial, sans-serif; }
.wfd-legend { display: flex; flex-wrap: wrap; justify-content: center; gap: 6px 18px; font-size: 11px; color: #5f6b7a; margin-top: 2px; }
.wfd-legend span { display: inline-flex; align-items: center; gap: 6px; }
.lg { width: 14px; height: 10px; border-radius: 50%; border: 2px solid; display: inline-block; }
.lg-done { background: #e8f5e9; border-color: #43a047; }
.lg-active { background: #005685; border-color: #003c5a; }
.lg-future { background: #fff; border-color: #c3cad4; }
.lg-line { width: 20px; height: 0; border-top: 2.5px solid; display: inline-block; }
.lg-taken { border-color: #43a047; }
.lg-back { border-color: #ef6c00; }
</style>
