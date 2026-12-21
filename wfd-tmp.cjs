const { createCommentVNode as _createCommentVNode, renderList as _renderList, Fragment as _Fragment, openBlock as _openBlock, createElementBlock as _createElementBlock, createElementVNode as _createElementVNode, toDisplayString as _toDisplayString, normalizeClass as _normalizeClass, createTextVNode as _createTextVNode, createStaticVNode as _createStaticVNode } = require("vue")

const _hoisted_1 = { class: "wfd" }
const _hoisted_2 = ["viewBox", "aria-label"]
const _hoisted_3 = ["id"]
const _hoisted_4 = ["fill"]
const _hoisted_5 = ["id"]
const _hoisted_6 = ["d", "stroke", "stroke-width", "stroke-dasharray", "marker-end"]
const _hoisted_7 = ["x", "y", "fill"]
const _hoisted_8 = ["cx", "cy", "filter"]
const _hoisted_9 = ["x", "y"]
const _hoisted_10 = { key: 0 }
const _hoisted_11 = ["cx", "cy"]
const _hoisted_12 = ["d"]
const _hoisted_13 = { key: 1 }
const _hoisted_14 = ["cx", "cy"]
const _hoisted_15 = ["x", "y"]

const { computed } = require("vue")

const W = 1000, H = 250, RX = 62, RY = 24
const Y = 105

module.exports = {
  props: {
  /** Current package state (Draft, In Work, In Approval, Released, Exchange, Obsolete) */
  current: { type: String, default: 'Draft' },
  /** PackageWorkflow rows: { FromState, ToState, Action, PerformedAt } */
  transitions: { type: Array, default: () => [] },
  /** Number of re-exchanges (from history RE_EXCHANGED) */
  reExchangeCount: { type: Number, default: 0 },
  /** Number of approval routes on the package (re-route loop on In Approval) */
  routeCount: { type: Number, default: 0 }
},
  setup(__props) {

const props = __props

const uid = 'wfd-' + Math.random().toString(36).slice(2, 8)
const xs = [75, 230, 395, 560, 725, 900]
const ORDER = ['Draft', 'In Work', 'In Approval', 'Released', 'Exchange', 'Obsolete']
const pos = Object.fromEntries(ORDER.map((s, i) => [s, { x: xs[i], y: Y }]))
pos['Re-Exchange'] = { x: xs[4], y: 210 }

// ── What has happened on this package ──
const taken = computed(() => {
  const set = new Set()
  for (const t of props.transitions) set.add(`${t.FromState}>${t.ToState}`)
  // Packages created before workflow logging: assume the straight line up to the current state
  const ci = ORDER.indexOf(props.current)
  for (let i = 0; i < ci && i < 4; i++) set.add(`${ORDER[i]}>${ORDER[i + 1]}`)
  if (props.reExchangeCount > 0) set.add('Exchange>Re-Exchange')
  if (props.routeCount > 1) set.add('In Approval>In Approval')
  return set
})
const visited = computed(() => {
  const s = new Set(['Draft', props.current])
  for (const t of props.transitions) { s.add(t.FromState); s.add(t.ToState) }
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

return (_ctx, _cache) => {
  return (_openBlock(), _createElementBlock(_Fragment, null, [
    _createCommentVNode(" Package lifecycle as a state diagram: main line Draft -> Obsolete, plus rework, re-route, obsolete and re-exchange paths "),
    _createElementVNode("div", _hoisted_1, [
      (_openBlock(), _createElementBlock("svg", {
        viewBox: `0 0 ${W} ${H}`,
        class: "wfd-svg",
        role: "img",
        "aria-label": `Package workflow, current state ${__props.current}`
      }, [
        _createElementVNode("defs", null, [
          (_openBlock(), _createElementBlock(_Fragment, null, _renderList(markers, (m) => {
            return _createElementVNode("marker", {
              id: m.id,
              key: m.id,
              viewBox: "0 0 10 10",
              refX: "9",
              refY: "5",
              markerWidth: "7",
              markerHeight: "7",
              orient: "auto-start-reverse"
            }, [
              _createElementVNode("path", {
                d: "M0,0 L10,5 L0,10 z",
                fill: m.color
              }, null, 8 /* PROPS */, _hoisted_4)
            ], 8 /* PROPS */, _hoisted_3)
          }), 64 /* STABLE_FRAGMENT */)),
          _createElementVNode("filter", {
            id: uid + '-glow',
            x: "-30%",
            y: "-30%",
            width: "160%",
            height: "160%"
          }, [...(_cache[0] || (_cache[0] = [
            _createElementVNode("feDropShadow", {
              dx: "0",
              dy: "2",
              stdDeviation: "3",
              "flood-color": "#005685",
              "flood-opacity": ".35"
            }, null, -1 /* CACHED */)
          ]))], 8 /* PROPS */, _hoisted_5)
        ]),
        _createCommentVNode(" Edges "),
        (_openBlock(), _createElementBlock(_Fragment, null, _renderList(edges, (e) => {
          return _createElementVNode("g", {
            key: e.id
          }, [
            _createElementVNode("path", {
              d: e.d,
              fill: "none",
              stroke: edgeColor(e),
              "stroke-width": edgeTaken(e) ? 2.4 : 1.6,
              "stroke-dasharray": e.dashed ? '5 4' : null,
              "marker-end": `url(#${markerFor(e)})`
            }, null, 8 /* PROPS */, _hoisted_6),
            (e.label)
              ? (_openBlock(), _createElementBlock("text", {
                  key: 0,
                  x: e.lx,
                  y: e.ly,
                  class: "wfd-edge-label",
                  fill: edgeTaken(e) ? edgeColor(e) : '#8a94a3',
                  "text-anchor": "middle"
                }, _toDisplayString(e.label), 9 /* TEXT, PROPS */, _hoisted_7))
              : _createCommentVNode("v-if", true)
          ])
        }), 64 /* STABLE_FRAGMENT */)),
        _createCommentVNode(" Nodes "),
        (_openBlock(true), _createElementBlock(_Fragment, null, _renderList(nodes.value, (n) => {
          return (_openBlock(), _createElementBlock("g", {
            key: n.state,
            class: _normalizeClass(["wfd-node", nodeClass(n.state)])
          }, [
            _createElementVNode("title", null, _toDisplayString(tooltip(n.state)), 1 /* TEXT */),
            _createElementVNode("ellipse", {
              cx: n.x,
              cy: n.y,
              rx: RX,
              ry: RY,
              filter: n.state === __props.current ? `url(#${uid}-glow)` : null
            }, null, 8 /* PROPS */, _hoisted_8),
            _createElementVNode("text", {
              x: n.x,
              y: n.y + 1,
              "text-anchor": "middle",
              "dominant-baseline": "middle",
              class: "wfd-node-label"
            }, _toDisplayString(n.label), 9 /* TEXT, PROPS */, _hoisted_9),
            (isDone(n.state))
              ? (_openBlock(), _createElementBlock("g", _hoisted_10, [
                  _createElementVNode("circle", {
                    cx: n.x + RX - 8,
                    cy: n.y - RY + 6,
                    r: "8",
                    class: "wfd-badge"
                  }, null, 8 /* PROPS */, _hoisted_11),
                  _createElementVNode("path", {
                    d: `M${n.x + RX - 12} ${n.y - RY + 6} l3 3 l5 -6`,
                    class: "wfd-badge-check"
                  }, null, 8 /* PROPS */, _hoisted_12)
                ]))
              : _createCommentVNode("v-if", true),
            (n.count > 1)
              ? (_openBlock(), _createElementBlock("g", _hoisted_13, [
                  _createElementVNode("circle", {
                    cx: n.x + RX - 8,
                    cy: n.y + RY - 6,
                    r: "8",
                    class: "wfd-count"
                  }, null, 8 /* PROPS */, _hoisted_14),
                  _createElementVNode("text", {
                    x: n.x + RX - 8,
                    y: n.y + RY - 5,
                    "text-anchor": "middle",
                    "dominant-baseline": "middle",
                    class: "wfd-count-text"
                  }, _toDisplayString(n.count), 9 /* TEXT, PROPS */, _hoisted_15)
                ]))
              : _createCommentVNode("v-if", true)
          ], 2 /* CLASS */))
        }), 128 /* KEYED_FRAGMENT */))
      ], 8 /* PROPS */, _hoisted_2)),
      _cache[1] || (_cache[1] = _createStaticVNode("<div class=\"wfd-legend\" data-v-wfd><span data-v-wfd><i class=\"lg lg-done\" data-v-wfd></i>Completed</span><span data-v-wfd><i class=\"lg lg-active\" data-v-wfd></i>Current</span><span data-v-wfd><i class=\"lg lg-future\" data-v-wfd></i>Not reached</span><span data-v-wfd><i class=\"lg-line lg-taken\" data-v-wfd></i>Path taken</span><span data-v-wfd><i class=\"lg-line lg-back\" data-v-wfd></i>Rework / re-route</span></div>", 1))
    ])
  ], 2112 /* STABLE_FRAGMENT, DEV_ROOT_FRAGMENT */))
}
}

}