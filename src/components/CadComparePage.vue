<template>
  <div class="cmp-root">
    <!-- Toolbar -->
    <div class="cmp-toolbar d-flex align-center ga-2 px-3">
      <v-icon color="white" size="20">mdi-compare</v-icon>
      <span class="text-white text-body-2 font-weight-bold mr-2">CAD Compare</span>

      <v-btn size="small" variant="flat" color="white" rounded="lg" class="text-blue-darken-3" @click="pick('old')">
        <v-icon start size="16">mdi-file-undo-outline</v-icon>{{ oldFile ? 'Previous: ' + short(oldFile.name) : 'Previous file' }}
      </v-btn>
      <v-btn size="small" variant="flat" color="white" rounded="lg" class="text-blue-darken-3" @click="pick('new')">
        <v-icon start size="16">mdi-file-star-outline</v-icon>{{ newFile ? 'New: ' + short(newFile.name) : 'New file' }}
      </v-btn>
      <input ref="oldInput" type="file" accept=".step,.stp,.iges,.igs" hidden @change="e => onPick(e, 'old')" />
      <input ref="newInput" type="file" accept=".step,.stp,.iges,.igs" hidden @change="e => onPick(e, 'new')" />

      <v-select v-model="resolution" :items="resolutionItems" density="compact" variant="solo" hide-details flat
                style="max-width:190px" class="cmp-select" />

      <v-btn size="small" variant="flat" color="teal" rounded="lg" :disabled="!oldFile || !newFile || loading" :loading="loading" @click="runCompare">
        <v-icon start size="16">mdi-play</v-icon>Compare
      </v-btn>

      <v-spacer />

      <template v-if="result">
        <v-btn-toggle v-model="mode" mandatory density="compact" rounded="lg" class="cmp-modes" @update:model-value="applyMode">
          <v-btn value="diff" size="small">Differences</v-btn>
          <v-btn value="old" size="small">Previous</v-btn>
          <v-btn value="new" size="small">New</v-btn>
          <v-btn value="overlay" size="small">Overlay</v-btn>
        </v-btn-toggle>
        <v-btn size="small" rounded="lg" class="toolbar-btn" title="Reset camera" @click="fitCamera">
          <v-icon size="16">mdi-camera-retake</v-icon>
        </v-btn>
        <v-btn size="small" variant="flat" color="amber-darken-1" rounded="lg" :loading="reporting" @click="generateReport">
          <v-icon start size="16">mdi-file-pdf-box</v-icon>Report
        </v-btn>
      </template>
    </div>

    <div class="cmp-body">
      <!-- 3D canvas -->
      <div class="cmp-canvas">
        <div ref="mount" style="width:100%;height:100%"></div>

        <div v-if="!loading && !result" class="cmp-empty">
          <v-icon size="64" color="grey-darken-1" class="mb-3">mdi-compare</v-icon>
          <div class="text-body-1 text-grey-darken-1 mb-1 font-weight-bold">Compare two CAD files</div>
          <div class="text-body-2 text-grey">Choose the previous and the new STEP file, then press Compare.</div>
          <div class="text-caption text-grey mt-1">Both files must use the same coordinate system.</div>
        </div>

        <div v-if="loading" class="cmp-empty" style="background:rgba(240,242,245,.92)">
          <v-progress-circular indeterminate color="teal" size="48" />
          <span class="text-grey-darken-1 mt-3">{{ loadingMsg }}</span>
        </div>

        <div v-if="result" class="cmp-legend">
          <span><i style="background:#43a047" />Added</span>
          <span><i style="background:#e53935" />Removed</span>
          <span><i style="background:#b0bec5" />Unchanged</span>
        </div>
      </div>

      <!-- Side panel -->
      <aside v-if="result" class="cmp-side">
        <div class="verdict" :class="result.regions.length ? 'verdict-changed' : 'verdict-same'">
          <v-icon size="20" color="white">{{ result.regions.length ? 'mdi-alert-circle-outline' : 'mdi-check-circle-outline' }}</v-icon>
          <div>
            <div class="font-weight-bold">{{ result.regions.length ? result.regions.length + ' changed region(s)' : 'No geometric changes found' }}</div>
            <div class="text-caption" style="opacity:.9">
              {{ result.addedCount.toLocaleString() }} added · {{ result.removedCount.toLocaleString() }} removed surface cells
            </div>
          </div>
        </div>

        <div class="side-h">Model comparison</div>
        <table class="mtable">
          <thead><tr><th>Metric</th><th>Previous</th><th>New</th><th>Δ</th></tr></thead>
          <tbody>
            <tr v-for="m in result.metrics" :key="m.label">
              <td>{{ m.label }}</td><td>{{ m.old }}</td><td>{{ m.new }}</td>
              <td :class="m.cls">{{ m.delta }}</td>
            </tr>
          </tbody>
        </table>

        <div class="side-h">Changed regions</div>
        <div v-if="!result.regions.length" class="text-caption text-grey pa-2">None above the selected sensitivity.</div>
        <div v-for="r in result.regions.slice(0, 40)" :key="r.id" class="region" @click="focusRegion(r)">
          <span class="rtag" :class="r.type === 'Added' ? 'rt-add' : 'rt-rem'">{{ r.type }}</span>
          <div class="text-caption">
            <strong>#{{ r.id }}</strong> size {{ r.size }}<br />
            at {{ r.center }}
          </div>
        </div>
        <div v-if="result.regions.length > 40" class="text-caption text-grey pa-2">+ {{ result.regions.length - 40 }} more in the report.</div>

        <div class="text-caption text-grey pa-2 mt-2">
          Compared on a {{ result.res }}-cell grid; cell size {{ result.vox.toFixed(3) }} model units. Differences smaller than about two cells are ignored.
        </div>
      </aside>
    </div>

    <v-snackbar v-model="errorBar" color="error" timeout="8000">{{ errorMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, onBeforeUnmount } from 'vue'
import axios from 'axios'
import { AUTH_BASE } from '../composables/useAuthApi.js'

const oldInput = ref(null)
const newInput = ref(null)
const mount = ref(null)
const oldFile = ref(null)
const newFile = ref(null)
const loading = ref(false)
const loadingMsg = ref('')
const reporting = ref(false)
const result = ref(null)
const mode = ref('diff')
const resolution = ref(128)
const errorBar = ref(false)
const errorMsg = ref('')

const resolutionItems = [
  { title: 'Sensitivity: coarse', value: 64 },
  { title: 'Sensitivity: medium', value: 128 },
  { title: 'Sensitivity: fine', value: 256 }
]

const short = n => (n.length > 24 ? n.slice(0, 21) + '…' : n)
function pick (which) { (which === 'old' ? oldInput : newInput).value?.click() }
function onPick (ev, which) {
  const f = ev.target?.files?.[0]
  ev.target.value = ''
  if (!f) return
  if (which === 'old') oldFile.value = f; else newFile.value = f
  result.value = null
  cleanup()
}
function fail (msg) { errorMsg.value = msg; errorBar.value = true }

/* ── Three.js scene ── */
let THREE = null, renderer = null, scene = null, camera = null, controls = null, animId = null, resizeObs = null
let gOld = null, gNew = null, gDiff = null, gUnchanged = null
let unionBox = null

async function initScene () {
  if (!THREE) THREE = await import('three')
  const { OrbitControls } = await import('three/examples/jsm/controls/OrbitControls.js')
  cleanup()
  const el = mount.value
  const w = el.clientWidth || 800, h = el.clientHeight || 600
  scene = new THREE.Scene()
  scene.background = new THREE.Color(0xeaf1f7)
  camera = new THREE.PerspectiveCamera(45, w / h, 0.01, 100000)
  renderer = new THREE.WebGLRenderer({ antialias: true })
  renderer.setSize(w, h)
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
  el.appendChild(renderer.domElement)
  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  scene.add(new THREE.AmbientLight(0xffffff, 1.4))
  scene.add(new THREE.HemisphereLight(0xdde8f2, 0x8899aa, 0.9))
  const key = new THREE.DirectionalLight(0xffffff, 1.6); key.position.set(10, 15, 12); scene.add(key)
  const fill = new THREE.DirectionalLight(0xb0c4de, 0.8); fill.position.set(-8, 8, -6); scene.add(fill)
  const loop = () => { animId = requestAnimationFrame(loop); controls.update(); renderer.render(scene, camera) }
  loop()
  resizeObs = new ResizeObserver(() => {
    const nw = el.clientWidth, nh = el.clientHeight
    if (renderer && nw > 0 && nh > 0) { camera.aspect = nw / nh; camera.updateProjectionMatrix(); renderer.setSize(nw, nh) }
  })
  resizeObs.observe(el)
}

function cleanup () {
  if (animId) cancelAnimationFrame(animId)
  animId = null
  resizeObs?.disconnect(); resizeObs = null
  scene?.traverse(o => { o.geometry?.dispose?.(); if (o.material) [].concat(o.material).forEach(m => m.dispose?.()) })
  if (renderer) { renderer.dispose(); renderer.domElement.remove() }
  renderer = scene = camera = controls = null
  gOld = gNew = gDiff = gUnchanged = null
}
onBeforeUnmount(cleanup)

function fitCamera () {
  if (!unionBox || !camera) return
  const c = unionBox.getCenter(new THREE.Vector3())
  const s = unionBox.getSize(new THREE.Vector3())
  const m = Math.max(s.x, s.y, s.z, 1e-6)
  setCamera(c, m, [0.6, 0.5, 0.6])
}
function setCamera (center, maxDim, dir) {
  const d = maxDim * 1.9
  camera.position.set(center.x + d * dir[0], center.y + d * dir[1], center.z + d * dir[2])
  camera.near = maxDim * 0.001; camera.far = maxDim * 200
  camera.updateProjectionMatrix()
  controls.target.copy(center)
  controls.update()
}

/* ── Load + convert ── */
async function toMesh (file, label) {
  loadingMsg.value = `Converting ${label} file (${file.name})…`
  const fd = new FormData()
  fd.append('file', file, file.name)
  fd.append('quality', resolution.value >= 128 ? 'fine' : resolution.value >= 64 ? 'balanced' : 'fast')
  const token = localStorage.getItem('authToken')
  const res = await axios.post(`${AUTH_BASE}/files/convert-cad`, fd, {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
    responseType: 'arraybuffer', timeout: 0, validateStatus: () => true
  })
  const ct = res.headers['content-type'] || ''
  if (res.status >= 400 || ct.includes('json') || ct.includes('text/html') || !res.data || res.data.byteLength < 100) {
    let msg = 'conversion failed'
    try { const j = JSON.parse(new TextDecoder().decode(res.data)); msg = j.error || j.message || msg } catch {}
    throw new Error(`${label} file: ${msg}`)
  }
  const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
  const gltf = await new Promise((resolve, reject) => new GLTFLoader().parse(res.data, '', resolve, reject))
  gltf.scene.updateMatrixWorld(true)
  const posParts = [], idxParts = []
  let offset = 0
  gltf.scene.traverse(o => {
    if (!o.isMesh || !o.geometry?.attributes?.position) return
    const p = o.geometry.attributes.position
    const v = new THREE.Vector3()
    const arr = new Float32Array(p.count * 3)
    for (let i = 0; i < p.count; i++) {
      v.fromBufferAttribute(p, i).applyMatrix4(o.matrixWorld)
      arr[i * 3] = v.x; arr[i * 3 + 1] = v.y; arr[i * 3 + 2] = v.z
    }
    const ix = o.geometry.index
    const n = ix ? ix.count : p.count
    const idx = new Uint32Array(n)
    for (let i = 0; i < n; i++) idx[i] = (ix ? ix.getX(i) : i) + offset
    posParts.push(arr); idxParts.push(idx)
    offset += p.count
  })
  if (!posParts.length) throw new Error(`${label} file has no geometry`)
  return { pos: concat(posParts, Float32Array), idx: concat(idxParts, Uint32Array) }
}
function concat (parts, Type) {
  const len = parts.reduce((a, p) => a + p.length, 0)
  const out = new Type(len)
  let o = 0
  for (const p of parts) { out.set(p, o); o += p.length }
  return out
}

/* ── Metrics ── */
function stats (m) {
  const { pos, idx } = m
  const min = [Infinity, Infinity, Infinity], max = [-Infinity, -Infinity, -Infinity]
  for (let i = 0; i < pos.length; i += 3) for (let k = 0; k < 3; k++) {
    const v = pos[i + k]; if (v < min[k]) min[k] = v; if (v > max[k]) max[k] = v
  }
  let area = 0, vol = 0
  for (let t = 0; t < idx.length; t += 3) {
    const a = idx[t] * 3, b = idx[t + 1] * 3, c = idx[t + 2] * 3
    const ax = pos[a], ay = pos[a + 1], az = pos[a + 2]
    const bx = pos[b], by = pos[b + 1], bz = pos[b + 2]
    const cx = pos[c], cy = pos[c + 1], cz = pos[c + 2]
    const ux = bx - ax, uy = by - ay, uz = bz - az, vx = cx - ax, vy = cy - ay, vz = cz - az
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx
    area += Math.sqrt(nx * nx + ny * ny + nz * nz) / 2
    vol += (ax * (by * cz - bz * cy) + ay * (bz * cx - bx * cz) + az * (bx * cy - by * cx)) / 6
  }
  return { min, max, tris: idx.length / 3, verts: pos.length / 3, area, vol: Math.abs(vol) }
}

/* ── Voxel diff ── */
const M = 512 // must stay above the finest grid (256 cells) plus the 2-cell margin on each side
const keyOf = (x, y, z) => x + y * M + z * M * M
function voxelize (mesh, origin, vox) {
  const set = new Set()
  const { pos, idx } = mesh
  const cell = (p, k) => Math.max(1, Math.min(M - 2, Math.floor((p - origin[k]) / vox)))
  const half = vox * 0.5
  for (let t = 0; t < idx.length; t += 3) {
    const a = idx[t] * 3, b = idx[t + 1] * 3, c = idx[t + 2] * 3
    const e = Math.max(
      Math.hypot(pos[b] - pos[a], pos[b + 1] - pos[a + 1], pos[b + 2] - pos[a + 2]),
      Math.hypot(pos[c] - pos[a], pos[c + 1] - pos[a + 1], pos[c + 2] - pos[a + 2]),
      Math.hypot(pos[c] - pos[b], pos[c + 1] - pos[b + 1], pos[c + 2] - pos[b + 2]))
    const n = Math.min(40, Math.max(1, Math.ceil(e / half)))
    for (let i = 0; i <= n; i++) for (let j = 0; j <= n - i; j++) {
      const u = i / n, v = j / n, w = 1 - u - v
      const x = pos[a] * w + pos[b] * u + pos[c] * v
      const y = pos[a + 1] * w + pos[b + 1] * u + pos[c + 1] * v
      const z = pos[a + 2] * w + pos[b + 2] * u + pos[c + 2] * v
      set.add(keyOf(cell(x, 0), cell(y, 1), cell(z, 2)))
    }
  }
  return set
}
const dx = k => k % M, dy = k => Math.floor(k / M) % M, dz = k => Math.floor(k / (M * M))
function near (set, k) {
  const x = dx(k), y = dy(k), z = dz(k)
  for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) for (let c = -1; c <= 1; c++) {
    if (set.has(keyOf(x + a, y + b, z + c))) return true
  }
  return false
}
function onlyIn (src, other) {
  const out = []
  for (const k of src) if (!near(other, k)) out.push(k)
  return out
}
function cluster (keys, origin, vox, type) {
  const left = new Set(keys), out = []
  for (const k of keys) {
    if (!left.has(k)) continue
    left.delete(k)
    const q = [k]
    let n = 0
    const mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9]
    while (q.length) {
      const c = q.pop(); n++
      const p = [dx(c), dy(c), dz(c)]
      for (let i = 0; i < 3; i++) { if (p[i] < mn[i]) mn[i] = p[i]; if (p[i] > mx[i]) mx[i] = p[i] }
      for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) for (let d = -1; d <= 1; d++) {
        if (!a && !b && !d) continue
        const nk = keyOf(p[0] + a, p[1] + b, p[2] + d)
        if (left.delete(nk)) q.push(nk)
      }
    }
    const lo = mn.map((v, i) => origin[i] + v * vox)
    const hi = mx.map((v, i) => origin[i] + (v + 1) * vox)
    out.push({ type, cells: n, lo, hi })
  }
  return out
}
const f3 = v => (Math.abs(v) >= 100 ? v.toFixed(1) : v.toFixed(2))
const num = v => (Math.abs(v) >= 1000 ? Math.round(v).toLocaleString() : f3(v))
function pct (o, n) { if (!o) return n ? '+∞' : '0%'; const p = ((n - o) / o) * 100; return (p > 0 ? '+' : '') + p.toFixed(1) + '%' }

/* ── Compare ── */
async function runCompare () {
  loading.value = true
  result.value = null
  try {
    if (!THREE) THREE = await import('three')
    const oldM = await toMesh(oldFile.value, 'previous')
    const newM = await toMesh(newFile.value, 'new')
    loadingMsg.value = 'Comparing geometry…'
    await new Promise(r => setTimeout(r, 30))

    const so = stats(oldM), sn = stats(newM)
    const lo = [0, 1, 2].map(i => Math.min(so.min[i], sn.min[i]))
    const hi = [0, 1, 2].map(i => Math.max(so.max[i], sn.max[i]))
    const maxDim = Math.max(hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2], 1e-6)
    const res = resolution.value
    const vox = maxDim / res
    const origin = lo.map(v => v - vox * 2)

    const A = voxelize(oldM, origin, vox)
    const B = voxelize(newM, origin, vox)
    const added = onlyIn(B, A)
    const removed = onlyIn(A, B)

    const minCells = 2
    const regions = [
      ...cluster(added, origin, vox, 'Added'),
      ...cluster(removed, origin, vox, 'Removed')
    ].filter(r => r.cells >= minCells).sort((a, b) => b.cells - a.cells)
    regions.forEach((r, i) => {
      r.id = i + 1
      r.size = `${f3(r.hi[0] - r.lo[0])} × ${f3(r.hi[1] - r.lo[1])} × ${f3(r.hi[2] - r.lo[2])}`
      r.centerV = [0, 1, 2].map(k => (r.lo[k] + r.hi[k]) / 2)
      r.center = `(${r.centerV.map(f3).join(', ')})`
      r.area = r.cells * vox * vox
    })

    const dim = s => `${f3(s.max[0] - s.min[0])} × ${f3(s.max[1] - s.min[1])} × ${f3(s.max[2] - s.min[2])}`
    const row = (label, o, n, fmt = num, cls = true) => ({
      label, old: fmt(o), new: fmt(n), delta: pct(o, n),
      cls: cls && n !== o ? (n > o ? 'd-up' : 'd-down') : ''
    })
    const metrics = [
      row('Triangles', so.tris, sn.tris),
      row('Vertices', so.verts, sn.verts),
      row('Surface area', so.area, sn.area),
      row('Volume (approx.)', so.vol, sn.vol),
      { label: 'Bounding box', old: dim(so), new: dim(sn), delta: '', cls: '' }
    ]

    await initScene()
    buildScene(oldM, newM, A, B, added, removed, origin, vox, lo, hi)
    result.value = {
      metrics, regions, res, vox,
      addedCount: added.length, removedCount: removed.length,
      oldStats: so, newStats: sn
    }
    mode.value = 'diff'
    applyMode()
  } catch (e) {
    console.error('CAD compare failed', e)
    fail(e.message || 'Compare failed')
  } finally {
    loading.value = false
  }
}

function geo (m) {
  const g = new THREE.BufferGeometry()
  g.setAttribute('position', new THREE.BufferAttribute(m.pos, 3))
  g.setIndex(new THREE.BufferAttribute(m.idx, 1))
  g.computeVertexNormals()
  return g
}

function buildScene (oldM, newM, A, B, added, removed, origin, vox, lo, hi) {
  const mat = (color, opacity) => new THREE.MeshStandardMaterial({
    color, metalness: 0, roughness: 0.85, side: THREE.DoubleSide, transparent: opacity < 1, opacity, depthWrite: opacity >= 1
  })
  gOld = new THREE.Mesh(geo(oldM), mat(0xe53935, 0.45))
  gNew = new THREE.Mesh(geo(newM), mat(0x43a047, 0.45))
  gUnchanged = new THREE.Mesh(gNew.geometry, mat(0xcfd8dc, 0.4))
  scene.add(gOld, gNew, gUnchanged)

  gDiff = new THREE.Group()
  const MAXI = 60000
  const mk = (keys, color) => {
    const n = Math.min(keys.length, MAXI)
    if (!n) return
    const im = new THREE.InstancedMesh(new THREE.BoxGeometry(vox, vox, vox), new THREE.MeshStandardMaterial({ color, roughness: 0.6 }), n)
    const m4 = new THREE.Matrix4()
    for (let i = 0; i < n; i++) {
      const k = keys[i]
      m4.makeTranslation(origin[0] + (dx(k) + 0.5) * vox, origin[1] + (dy(k) + 0.5) * vox, origin[2] + (dz(k) + 0.5) * vox)
      im.setMatrixAt(i, m4)
    }
    gDiff.add(im)
  }
  mk(added, 0x2e7d32)
  mk(removed, 0xc62828)
  scene.add(gDiff)

  unionBox = new THREE.Box3(new THREE.Vector3(...lo), new THREE.Vector3(...hi))
  scene.add(new THREE.GridHelper(Math.max(hi[0] - lo[0], hi[1] - lo[1]) * 1.6 || 10, 20, 0xbbbbcc, 0xddddee).translateX((lo[0] + hi[0]) / 2).translateY(lo[1]).translateZ((lo[2] + hi[2]) / 2))
  fitCamera()
}

function applyMode () {
  if (!scene) return
  const m = mode.value
  gOld.visible = m === 'old' || m === 'overlay'
  gNew.visible = m === 'new' || m === 'overlay'
  gUnchanged.visible = m === 'diff'
  gDiff.visible = m === 'diff'
  gOld.material.opacity = m === 'old' ? 1 : 0.45; gOld.material.transparent = m !== 'old'; gOld.material.depthWrite = m === 'old'
  gNew.material.opacity = m === 'new' ? 1 : 0.45; gNew.material.transparent = m !== 'new'; gNew.material.depthWrite = m === 'new'
  if (m === 'old') gOld.material.color.set(0xb0bec5)
  else gOld.material.color.set(0xe53935)
  if (m === 'new') gNew.material.color.set(0xb0bec5)
  else gNew.material.color.set(0x43a047)
}

function focusRegion (r) {
  if (!camera || !unionBox) return
  mode.value = 'diff'; applyMode()
  const c = new THREE.Vector3(...r.centerV)
  const s = unionBox.getSize(new THREE.Vector3())
  const span = Math.max(r.hi[0] - r.lo[0], r.hi[1] - r.lo[1], r.hi[2] - r.lo[2], Math.max(s.x, s.y, s.z) * 0.12)
  setCamera(c, span * 2.2, [0.6, 0.5, 0.6])
}

/* ── Report ── */
function snap (dir) {
  const c = unionBox.getCenter(new THREE.Vector3())
  const s = unionBox.getSize(new THREE.Vector3())
  setCamera(c, Math.max(s.x, s.y, s.z, 1e-6), dir)
  renderer.render(scene, camera)
  return { url: renderer.domElement.toDataURL('image/jpeg', 0.88), w: renderer.domElement.width, h: renderer.domElement.height }
}

async function generateReport () {
  if (!result.value) return
  reporting.value = true
  try {
    const prevMode = mode.value
    const shots = []
    for (const [label, m, dir] of [
      ['Differences (isometric)', 'diff', [0.6, 0.5, 0.6]],
      ['Differences (front)', 'diff', [0, 0, 1]],
      ['Differences (top)', 'diff', [0, 1, 0.001]],
      ['Previous (red) and new (green) overlay', 'overlay', [0.6, 0.5, 0.6]]
    ]) {
      mode.value = m; applyMode()
      shots.push({ label, ...snap(dir) })
    }
    mode.value = prevMode; applyMode(); fitCamera()

    const { jsPDF } = await import('jspdf')
    const pdf = new jsPDF({ unit: 'mm', format: 'a4' })
    const W = 210, margin = 14
    let y = 0
    const program = localStorage.getItem('programName') || ''
    const user = localStorage.getItem('username') || ''
    const when = new Date().toLocaleString()

    const header = () => {
      pdf.setFillColor(0, 60, 90); pdf.rect(0, 0, W, 16, 'F')
      pdf.setTextColor(255); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(12)
      pdf.text('CAD Compare Report', margin, 10.5)
      pdf.setFont('helvetica', 'normal'); pdf.setFontSize(8)
      pdf.text(program ? 'Program ' + program : '', W - margin, 10.5, { align: 'right' })
      pdf.setTextColor(30); y = 24
    }
    const need = h => { if (y + h > 280) { pdf.addPage(); header() } }
    const h2 = t => { need(12); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(11); pdf.setTextColor(0, 86, 133); pdf.text(t, margin, y); y += 6; pdf.setTextColor(30) }
    const line = (t, size = 9) => { pdf.setFont('helvetica', 'normal'); pdf.setFontSize(size); const l = pdf.splitTextToSize(t, W - 2 * margin); need(l.length * 4.5); pdf.text(l, margin, y); y += l.length * 4.5 }

    header()
    h2('Files')
    line(`Previous: ${oldFile.value.name} (${(oldFile.value.size / 1024).toFixed(0)} KB)`)
    line(`New: ${newFile.value.name} (${(newFile.value.size / 1024).toFixed(0)} KB)`)
    line(`Generated: ${when}${user ? ' by ' + user : ''}`)
    y += 3

    h2('Result')
    const r = result.value
    line(r.regions.length
      ? `${r.regions.length} changed region(s) found: ${r.regions.filter(x => x.type === 'Added').length} added, ${r.regions.filter(x => x.type === 'Removed').length} removed.`
      : 'No geometric changes found at the selected sensitivity.', 10)
    line(`Method: both files are converted to meshes and compared on a ${r.res}-cell grid (cell size ${r.vox.toFixed(3)} model units). Differences smaller than about two cells are ignored. Files must share one coordinate system. Volume is estimated from the mesh and is only reliable for closed solids.`, 8)
    y += 3

    h2('Model comparison')
    const cols = [margin, margin + 40, margin + 95, margin + 150]
    pdf.setFont('helvetica', 'bold'); pdf.setFontSize(8.5)
    ;['Metric', 'Previous', 'New', 'Change'].forEach((t, i) => pdf.text(t, cols[i], y)); y += 1.5
    pdf.setDrawColor(180); pdf.line(margin, y, W - margin, y); y += 4
    pdf.setFont('helvetica', 'normal')
    for (const m of r.metrics) {
      need(6)
      ;[m.label, m.old, m.new, m.delta].forEach((t, i) => pdf.text(String(t), cols[i], y, { maxWidth: i === 0 ? 38 : 52 }))
      y += 5
    }
    y += 4

    h2('Changed regions')
    if (!r.regions.length) line('None.')
    else {
      const c2 = [margin, margin + 10, margin + 32, margin + 82, margin + 132]
      pdf.setFont('helvetica', 'bold'); pdf.setFontSize(8.5)
      ;['#', 'Type', 'Size (X × Y × Z)', 'Centre', 'Approx. area'].forEach((t, i) => pdf.text(t, c2[i], y)); y += 1.5
      pdf.line(margin, y, W - margin, y); y += 4
      pdf.setFont('helvetica', 'normal')
      for (const g of r.regions.slice(0, 150)) {
        need(6)
        if (g.type === 'Added') pdf.setTextColor(46, 125, 50); else pdf.setTextColor(198, 40, 40)
        pdf.text(g.type, c2[1], y); pdf.setTextColor(30)
        pdf.text(String(g.id), c2[0], y)
        pdf.text(g.size, c2[2], y, { maxWidth: 48 })
        pdf.text(g.center, c2[3], y, { maxWidth: 48 })
        pdf.text(num(g.area), c2[4], y)
        y += 5
      }
      if (r.regions.length > 150) line(`… and ${r.regions.length - 150} more.`)
    }

    pdf.addPage(); header()
    h2('Views')
    pdf.setFontSize(8)
    for (const s of shots) {
      const iw = W - 2 * margin, ih = Math.min(iw * (s.h / s.w), 100)
      need(ih + 10)
      pdf.setFont('helvetica', 'bold'); pdf.text(s.label, margin, y); y += 3
      pdf.addImage(s.url, 'JPEG', margin, y, iw * Math.min(1, ih / (iw * (s.h / s.w))), ih)
      y += ih + 6
    }

    // Footer on every page: company logo, copyright, page number
    let logo = null
    try {
      const img = new Image()
      await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; img.src = '/kplmLogo/kplm-logo.svg' })
      const c = document.createElement('canvas')
      c.width = 284; c.height = 65
      c.getContext('2d').drawImage(img, 0, 0, c.width, c.height)
      logo = c.toDataURL('image/png')
    } catch { logo = null }
    const total = pdf.getNumberOfPages()
    for (let i = 1; i <= total; i++) {
      pdf.setPage(i)
      pdf.setFillColor(0, 60, 90); pdf.rect(0, 285, W, 12, 'F')
      if (logo) { try { pdf.addImage(logo, 'PNG', margin, 287, 26, 6) } catch { /* no logo */ } }
      pdf.setTextColor(255, 255, 255); pdf.setFont('helvetica', 'normal'); pdf.setFontSize(8)
      pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd. All rights reserved.`, W / 2, 292, { align: 'center' })
      pdf.text(`Page ${i} of ${total}`, W - margin, 292, { align: 'right' })
    }
    const base = n => n.replace(/\.[^.]+$/, '')
    pdf.save(`CAD_Compare_${base(oldFile.value.name)}_vs_${base(newFile.value.name)}.pdf`)
  } catch (e) {
    console.error('Report failed', e)
    fail('Could not create the report: ' + (e.message || e))
  } finally {
    reporting.value = false
  }
}
</script>

<style scoped>
.cmp-root { display: flex; flex-direction: column; height: 100%; background: #f0f4f8; }
.cmp-toolbar { background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); min-height: 48px; flex-wrap: wrap; padding-top: 4px; padding-bottom: 4px; }
.cmp-body { flex: 1; display: flex; min-height: 0; }
.cmp-canvas { position: relative; flex: 1; min-width: 0; }
.cmp-empty { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; }
.cmp-legend { position: absolute; left: 12px; bottom: 12px; background: rgba(255,255,255,.9); border-radius: 8px; padding: 6px 12px; font-size: 12px; display: flex; gap: 14px; box-shadow: 0 1px 6px rgba(0,0,0,.15); }
.cmp-legend i { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 5px; }
.cmp-side { width: 360px; max-width: 40%; overflow-y: auto; background: #fff; border-left: 1px solid #dde3ea; padding: 12px; }
.verdict { display: flex; align-items: center; gap: 10px; color: #fff; padding: 10px 12px; border-radius: 10px; margin-bottom: 12px; }
.verdict-changed { background: linear-gradient(135deg, #e65100, #ff9800); }
.verdict-same { background: linear-gradient(135deg, #1b5e20, #43a047); }
.side-h { font-size: 12px; font-weight: 700; color: #005685; margin: 12px 0 6px; text-transform: uppercase; letter-spacing: .5px; }
.mtable { width: 100%; font-size: 11px; border-collapse: collapse; }
.mtable th { text-align: left; color: #888; font-weight: 600; padding: 3px 4px; border-bottom: 1px solid #eee; }
.mtable td { padding: 4px; border-bottom: 1px solid #f2f2f2; vertical-align: top; }
.d-up { color: #2e7d32; font-weight: 700; }
.d-down { color: #c62828; font-weight: 700; }
.region { display: flex; gap: 8px; align-items: flex-start; padding: 6px; border-radius: 8px; cursor: pointer; }
.region:hover { background: #f1f6fb; }
.rtag { font-size: 10px; font-weight: 700; color: #fff; border-radius: 4px; padding: 2px 6px; margin-top: 2px; }
.rt-add { background: #2e7d32; }
.rt-rem { background: #c62828; }
.toolbar-btn { background: rgba(255,255,255,.15) !important; color: #fff !important; }
.cmp-modes :deep(.v-btn) { color: #fff; background: rgba(255,255,255,.12); }
.cmp-modes :deep(.v-btn--active) { background: #fff; color: #005685; }
.cmp-select :deep(.v-field) { border-radius: 8px; }
</style>
