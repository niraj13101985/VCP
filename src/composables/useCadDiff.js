/**
 * Geometry compare of two CAD files (STEP etc.) without a 3D scene. Same method as the CAD Compare page:
 * both files are converted to meshes by the backend, voxelised on a grid and the surface cells that exist
 * on one side only are grouped into changed regions. Used by the SDDP compare report.
 */
import axios from 'axios'
import { AUTH_BASE } from './useAuthApi.js'

const M = 512 // grid limit: must stay above the finest grid (256 cells) plus the 2-cell margin on each side
const keyOf = (x, y, z) => x + y * M + z * M * M
const dx = k => k % M
const dy = k => Math.floor(k / M) % M
const dz = k => Math.floor(k / (M * M))
const f3 = v => (Math.abs(v) >= 100 ? v.toFixed(1) : v.toFixed(2))
const num = v => (Math.abs(v) >= 1000 ? Math.round(v).toLocaleString() : f3(v))
function pct (o, n) { if (!o) return n ? '+∞' : '0%'; const p = ((n - o) / o) * 100; return (p > 0 ? '+' : '') + p.toFixed(1) + '%' }

function concat (parts, Type) {
  const len = parts.reduce((a, p) => a + p.length, 0)
  const out = new Type(len)
  let o = 0
  for (const p of parts) { out.set(p, o); o += p.length }
  return out
}

/** Convert one CAD file (a File / Blob with a name) to a merged world-space mesh through the backend converter. */
export async function toMesh (file, label, resolution) {
  const THREE = await import('three')
  const fd = new FormData()
  fd.append('file', file, file.name)
  fd.append('quality', resolution >= 128 ? 'fine' : resolution >= 64 ? 'balanced' : 'fast')
  const token = localStorage.getItem('authToken')
  const res = await axios.post(`${AUTH_BASE}/files/convert-cad`, fd, {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
    responseType: 'arraybuffer', timeout: 0, validateStatus: () => true
  })
  const ct = res.headers['content-type'] || ''
  if (res.status >= 400 || ct.includes('json') || ct.includes('text/html') || !res.data || res.data.byteLength < 100) {
    let msg = 'conversion failed'
    try { const j = JSON.parse(new TextDecoder().decode(res.data)); msg = j.error || j.message || msg } catch { /* not json */ }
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
    out.push({ type, cells: n, lo: mn.map((v, i) => origin[i] + v * vox), hi: mx.map((v, i) => origin[i] + (v + 1) * vox) })
  }
  return out
}

/** Compare two meshes. Returns the metrics table, the changed regions and the grid used. */
export function compareMeshes (oldM, newM, res) {
  const so = stats(oldM), sn = stats(newM)
  const lo = [0, 1, 2].map(i => Math.min(so.min[i], sn.min[i]))
  const hi = [0, 1, 2].map(i => Math.max(so.max[i], sn.max[i]))
  const maxDim = Math.max(hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2], 1e-6)
  const vox = maxDim / res
  const origin = lo.map(v => v - vox * 2)
  const A = voxelize(oldM, origin, vox), B = voxelize(newM, origin, vox)
  const added = onlyIn(B, A), removed = onlyIn(A, B)
  const regions = [...cluster(added, origin, vox, 'Added'), ...cluster(removed, origin, vox, 'Removed')]
    .filter(r => r.cells >= 2).sort((a, b) => b.cells - a.cells)
  regions.forEach((r, i) => {
    r.id = i + 1
    r.size = `${f3(r.hi[0] - r.lo[0])} × ${f3(r.hi[1] - r.lo[1])} × ${f3(r.hi[2] - r.lo[2])}`
    r.center = `(${[0, 1, 2].map(k => f3((r.lo[k] + r.hi[k]) / 2)).join(', ')})`
    r.area = num(r.cells * vox * vox)
    delete r.lo; delete r.hi
  })
  const dim = s => `${f3(s.max[0] - s.min[0])} × ${f3(s.max[1] - s.min[1])} × ${f3(s.max[2] - s.min[2])}`
  const row = (label, o, n) => ({ label, old: num(o), new: num(n), delta: pct(o, n) })
  return {
    res, cell: vox,
    metrics: [
      row('Triangles', so.tris, sn.tris), row('Vertices', so.verts, sn.verts),
      row('Surface area', so.area, sn.area), row('Volume (approx.)', so.vol, sn.vol),
      { label: 'Bounding box', old: dim(so), new: dim(sn), delta: '' }
    ],
    regions, addedCount: added.length, removedCount: removed.length,
    changed: regions.length > 0
  }
}
