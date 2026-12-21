<template>
  <div class="cad-root">
    <!-- Toolbar -->
    <div class="cad-toolbar d-flex align-center ga-2 px-3">
      <v-btn size="small" variant="flat" color="white" rounded="lg" class="text-blue-darken-3" @click="triggerUpload">
        <v-icon start size="16">mdi-upload</v-icon>Upload CAD File
      </v-btn>
      <input ref="uploadInput" type="file" accept=".step,.stp,.stl,.obj" hidden @change="onUploadFile" />

      <v-select v-model="quality" :items="qualityItems" density="compact" variant="solo" hide-details flat
                style="max-width:170px" title="Mesh quality used for the next file. Fast loads large files much sooner." />

      <v-chip v-if="loadedFileName" size="small" color="white" variant="flat" class="text-blue-darken-3" closable @click:close="clearViewer">
        <v-icon start size="14">mdi-cube-outline</v-icon>{{ loadedFileName }}
      </v-chip>

      <v-spacer />

      <template v-if="sceneReady">
        <v-btn size="small" rounded="lg" class="mr-1 toolbar-btn" :class="{ active: wireframe }" title="Wireframe" @click="toggleWireframe">
          <v-icon size="16">mdi-grid</v-icon>
        </v-btn>
        <v-btn size="small" rounded="lg" class="mr-1 toolbar-btn" :class="{ active: showEdges }" title="Edges" @click="toggleEdges">
          <v-icon size="16">mdi-vector-polyline</v-icon>
        </v-btn>
        <v-btn size="small" rounded="lg" class="mr-1 toolbar-btn" title="Reset Camera" @click="resetCamera">
          <v-icon size="16">mdi-camera-retake</v-icon>
        </v-btn>
        <v-btn size="small" rounded="lg" class="mr-1 toolbar-btn" title="Export 3D PDF" @click="exportToPdf" :loading="exporting">
          <v-icon size="16">mdi-file-pdf-box</v-icon>
        </v-btn>
        <v-divider vertical class="mx-1" style="border-color:rgba(255,255,255,.25)" />
        <div class="d-flex toolbar-btn-group">
          <v-btn size="small" rounded="lg" class="mr-1" title="Front" @click="setView('front')">F</v-btn>
          <v-btn size="small" rounded="lg" class="mr-1" title="Top" @click="setView('top')">T</v-btn>
          <v-btn size="small" rounded="lg" class="mr-1" title="Right" @click="setView('right')">R</v-btn>
          <v-btn size="small" rounded="lg" title="Isometric" @click="setView('iso')">ISO</v-btn>
        </div>
      </template>
    </div>

    <!-- 3D Canvas -->
    <div ref="canvasContainer" class="cad-canvas" :style="{ minHeight: canvasMinHeight + 'px' }">
      <div ref="threeMount" style="width:100%;height:100%"></div>

      <!-- Empty state -->
      <div v-if="!loading && !sceneReady" class="cad-empty">
        <v-icon size="64" color="grey-darken-1" class="mb-3">mdi-cube-scan</v-icon>
        <div class="text-body-1 text-grey-darken-1 mb-1 font-weight-bold">No CAD File Loaded</div>
        <div class="text-body-2 text-grey mb-2">Upload a .STEP, .STP, .STL, .OBJ file.</div>
        <div class="text-caption text-grey mb-4">Supported: STEP (ISO 10303), STL, OBJ</div>
        <v-btn color="teal" variant="flat" rounded="lg" size="small" @click="triggerUpload">
          <v-icon start size="16">mdi-upload</v-icon>Upload CAD File
        </v-btn>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="cad-empty" style="background:rgba(240,242,245,.92)">
        <v-progress-circular indeterminate color="teal" size="48" />
        <span class="text-grey-darken-1 mt-3">{{ loadingMsg }}</span>
      </div>

      <!-- Product Info panel (for 3DXML) -->
      <v-card v-if="productInfo" class="cad-info" elevation="8" max-width="320">
        <v-card-text class="pa-3" style="color:#333;background:#fff">
          <div class="text-caption font-weight-bold text-teal mb-1">Product Info</div>
          <div v-for="(val, key) in productInfo" :key="key" class="text-caption" style="color:#555">
            <strong>{{ key }}:</strong> {{ val }}
          </div>
        </v-card-text>
      </v-card>

      <!-- Stats -->
      <div v-if="sceneReady" class="cad-stats">
        <span>{{ statsText }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import axios from 'axios'

/* ── State ── */
const loading = ref(false)
const loadingMsg = ref('Loading...')
const loadedFileName = ref('')
const sceneReady = ref(false)
const wireframe = ref(false)
const showEdges = ref(true)
const quality = ref('balanced')
const qualityItems = [
  { title: 'Fast (coarse)', value: 'fast' },
  { title: 'Balanced', value: 'balanced' },
  { title: 'Fine (slow)', value: 'fine' }
]
const productInfo = ref(null)
const statsText = ref('')
const exporting = ref(false)
const uploadInput = ref(null)
const canvasContainer = ref(null)
const threeMount = ref(null)
const canvasMinHeight = ref(500)

let lastUploadedFile = null  // Cache the uploaded file blob for PDF export

let THREE = null
let OrbitControls = null
let renderer = null, scene = null, camera = null, controls = null, animId = null
let resizeObs = null
let modelGroup = null

function updateCanvasHeight () {
  canvasMinHeight.value = Math.max(window.innerHeight - 175, 400)
}

/* ── Upload ── */
function triggerUpload () { uploadInput.value?.click() }

function clearViewer () {
  cleanup()
  if (loadedFileName.value) {
    const fname = loadedFileName.value
    axios.delete(`/api/local-auth/files/cameo-data/${encodeURIComponent(fname)}`).catch(() => {})
  }
  loadedFileName.value = ''
  lastUploadedFile = null
  sceneReady.value = false
  productInfo.value = null
  statsText.value = ''
}

async function onUploadFile (ev) {
  const file = ev.target?.files?.[0]
  if (!file) return
  ev.target.value = ''
  loadedFileName.value = file.name
  lastUploadedFile = file  // Cache for PDF export
  loading.value = true
  loadingMsg.value = 'Parsing ' + file.name + '...'
  productInfo.value = null
  sceneReady.value = false

  await nextTick()

  try {
    const ext = file.name.toLowerCase()

    if (ext.endsWith('.stl')) {
      await loadSTL(file)
    } else if (ext.endsWith('.obj')) {
      await loadOBJ(file)
    } else if (ext.endsWith('.step') || ext.endsWith('.stp')) {
      await loadSTEP(file)
    } else {
      throw new Error('Unsupported file format. Only .STEP, .STP, .STL and .OBJ files can be viewed (3DXML is not supported).')
    }
  } catch (e) {
    console.error('CAD load failed:', e)
    // Show placeholder
    await initScene()
    await addPlaceholder(file.name, 'Could not parse geometry: ' + (e.message || 'Unknown error'))
    sceneReady.value = true
  } finally {
    loading.value = false
  }
}

/* ── Three.js Init ── */
async function ensureThree () {
  if (!THREE) {
    THREE = await import('three')
    const oc = await import('three/examples/jsm/controls/OrbitControls.js')
    OrbitControls = oc.OrbitControls
  }
}

async function initScene () {
  await ensureThree()
  cleanup()

  const container = threeMount.value
  if (!container) return

  const w = container.clientWidth || 800
  const h = container.clientHeight || Math.max(window.innerHeight - 130, 400)

  scene = new THREE.Scene()
  scene.background = new THREE.Color(0xeaf1f7)

  camera = new THREE.PerspectiveCamera(45, w / h, 0.01, 50000)
  camera.position.set(5, 5, 5)

  renderer = new THREE.WebGLRenderer({ antialias: true })
  renderer.setSize(w, h)
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
  renderer.shadowMap.enabled = true
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  renderer.toneMappingExposure = 1.2
  renderer.outputColorSpace = THREE.SRGBColorSpace
  container.appendChild(renderer.domElement)

  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  controls.dampingFactor = 0.08

  // Lights — studio-style setup for clean CAD rendering
  const ambientLight = new THREE.AmbientLight(0xdde4ee, 1.5)
  scene.add(ambientLight)

  // Hemisphere light for soft sky/ground gradient
  const hemiLight = new THREE.HemisphereLight(0xc8d8e8, 0x8899aa, 1.2)
  scene.add(hemiLight)

  // Key light (main light from upper-right-front)
  const keyLight = new THREE.DirectionalLight(0xffffff, 2.0)
  keyLight.position.set(10, 15, 12)
  keyLight.castShadow = true
  scene.add(keyLight)

  // Fill light (softer, from left-back)
  const fillLight = new THREE.DirectionalLight(0xb0c4de, 1.0)
  fillLight.position.set(-8, 8, -6)
  scene.add(fillLight)

  // Rim/back light for edge highlights
  const rimLight = new THREE.DirectionalLight(0xffffff, 0.6)
  rimLight.position.set(0, -5, -15)
  scene.add(rimLight)

  // Grid
  scene.add(new THREE.GridHelper(20, 20, 0xbbbbcc, 0xddddee))
  scene.add(new THREE.AxesHelper(2))

  modelGroup = new THREE.Group()
  modelGroup.name = 'model'
  scene.add(modelGroup)

  // Animation loop
  function animate () {
    animId = requestAnimationFrame(animate)
    controls.update()
    renderer.render(scene, camera)
  }
  animate()

  // Resize
  resizeObs = new ResizeObserver(() => {
    if (!renderer || !camera || !container) return
    const nw = container.clientWidth; const nh = container.clientHeight
    if (nw > 0 && nh > 0) { camera.aspect = nw / nh; camera.updateProjectionMatrix(); renderer.setSize(nw, nh) }
  })
  resizeObs.observe(container)
}

function fitCameraToModel () {
  if (!modelGroup || !camera || !controls) return
  const box = new THREE.Box3().setFromObject(modelGroup)
  if (box.isEmpty()) return
  const center = box.getCenter(new THREE.Vector3())
  const size = box.getSize(new THREE.Vector3())
  const maxDim = Math.max(size.x, size.y, size.z)
  const dist = maxDim * 1.8
  camera.position.set(center.x + dist * 0.6, center.y + dist * 0.5, center.z + dist * 0.6)
  controls.target.copy(center)
  camera.near = maxDim * 0.001
  camera.far = maxDim * 100
  camera.updateProjectionMatrix()
  controls.update()
}

/* ── STL Loader ── */
async function loadSTL (file) {
  await ensureThree()
  const { STLLoader } = await import('three/examples/jsm/loaders/STLLoader.js')
  
  // Read file into memory before DOM changes
  const buffer = await file.arrayBuffer()
  if (buffer.byteLength === 0) throw new Error('File is empty')
  
  await initScene()

  loadingMsg.value = 'Parsing STL geometry...'
  const loader = new STLLoader()
  const geometry = loader.parse(buffer)
  geometry.computeVertexNormals()

  const material = new THREE.MeshStandardMaterial({ color: 0xb0bec5, metalness: 0.15, roughness: 0.55, side: THREE.DoubleSide })
  const mesh = new THREE.Mesh(geometry, material)
  mesh.name = 'stlMesh'
  modelGroup.add(mesh)

  // Edges
  const edges = new THREE.EdgesGeometry(geometry, 30)
  const edgeMesh = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: 0x4FC3F7, transparent: true, opacity: 0.5 }))
  edgeMesh.name = 'stlEdges'
  edgeMesh.visible = showEdges.value
  modelGroup.add(edgeMesh)

  fitCameraToModel()
  updateStats(geometry)
  sceneReady.value = true
}

/* ── OBJ Loader ── */
async function loadOBJ (file) {
  await ensureThree()
  const { OBJLoader } = await import('three/examples/jsm/loaders/OBJLoader.js')
  
  // Read file into memory before DOM changes
  const text = await file.text()
  if (!text || text.length === 0) throw new Error('File is empty')
  
  await initScene()

  loadingMsg.value = 'Parsing OBJ geometry...'
  const loader = new OBJLoader()
  const obj = loader.parse(text)

  obj.traverse(child => {
    if (child.isMesh) {
      child.material = new THREE.MeshPhongMaterial({ color: 0x4CAF50, side: THREE.DoubleSide })
    }
  })
  modelGroup.add(obj)

  fitCameraToModel()
  statsText.value = 'OBJ model loaded'
  sceneReady.value = true
}

/* ── STEP Loader — server-side OCP conversion to glTF ── */
async function loadSTEP (file) {
  await ensureThree()
  loadingMsg.value = 'Uploading to server for OpenCascade conversion...'

  // Read the file into memory FIRST before any DOM changes
  const fileBlob = new Blob([await file.arrayBuffer()], { type: file.type || 'application/octet-stream' })
  const fileSize = fileBlob.size
  
  if (fileSize === 0) {
    throw new Error('File is empty (0 bytes). Please select a valid STEP file.')
  }

  await initScene()

  try {
    const token = localStorage.getItem('authToken')
    const fd = new FormData()
    fd.append('file', fileBlob, file.name)
    fd.append('quality', quality.value)
    const { AUTH_BASE } = await import('../composables/useAuthApi.js')

    console.log('[STEP] Sending to server:', AUTH_BASE + '/files/convert-cad', 'size:', fileSize, 'name:', file.name, 'token:', token ? 'present' : 'MISSING')

    loadingMsg.value = `Converting STEP → glTF (${formatSize(fileSize)})...`
    const res = await axios.post(`${AUTH_BASE}/files/convert-cad`, fd, {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
      responseType: 'arraybuffer',
      timeout: 0,
      validateStatus: () => true
    })

    console.log('[STEP] Server response:', res.status, 'content-type:', res.headers['content-type'], 'size:', res.data?.byteLength)

    // Check if response is an error
    const contentType = res.headers['content-type'] || ''
    if (res.status >= 400 || contentType.includes('json') || contentType.includes('text/html')) {
      const errText = new TextDecoder().decode(res.data)
      let errMsg = errText.substring(0, 200)
      try { errMsg = JSON.parse(errText).error || JSON.parse(errText).message || errMsg } catch {}
      console.error('[STEP] Server error:', res.status, errMsg)
      throw new Error('Server (' + res.status + '): ' + errMsg)
    }
    
    if (!res.data || res.data.byteLength < 100) {
      throw new Error('Server returned empty or invalid glTF data (' + (res.data?.byteLength || 0) + ' bytes)')
    }

    loadingMsg.value = 'Loading 3D model...'

    // Load glTF binary with Three.js
    const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
    const loader = new GLTFLoader()
    const blob = new Blob([res.data], { type: 'model/gltf-binary' })
    const url = URL.createObjectURL(blob)

    await new Promise((resolve, reject) => {
      loader.load(url, (gltf) => {
        modelGroup.add(gltf.scene)
        URL.revokeObjectURL(url)

        // Count stats
        let faces = 0, verts = 0
        gltf.scene.traverse(child => {
          if (child.isMesh && child.geometry) {
            const geo = child.geometry
            verts += geo.attributes.position ? geo.attributes.position.count : 0
            faces += geo.index ? geo.index.count / 3 : (geo.attributes.position ? geo.attributes.position.count / 3 : 0)
            // Apply nicer material — light silver-blue matching CAD studio look
            child.material = new THREE.MeshStandardMaterial({
              color: 0xb0bec5,
              metalness: 0.15,
              roughness: 0.55,
              side: THREE.DoubleSide,
              wireframe: wireframe.value
            })
            // Add edges
            const edgeGeo = new THREE.EdgesGeometry(geo, 20)
            const edgeMesh = new THREE.LineSegments(edgeGeo, new THREE.LineBasicMaterial({ color: 0x222233, transparent: true, opacity: 0.3 }))
            edgeMesh.name = 'edges'
            edgeMesh.visible = showEdges.value
            child.parent.add(edgeMesh)
          }
        })

        fitCameraToModel()
        statsText.value = `${Math.round(faces).toLocaleString()} faces · ${verts.toLocaleString()} vertices`
        sceneReady.value = true
        resolve()
      }, undefined, (err) => { reject(err) })
    })

  } catch (e) {
    console.error('Server-side STEP conversion failed:', e)

    // Fallback: try client-side occt-import-js
    loadingMsg.value = 'Server failed (' + (e.message || '').substring(0, 80) + '). Trying browser WASM...'
    console.warn('[STEP] Server-side failed, trying WASM fallback:', e.message)
    try {
      await loadSTEPClientSide(file)
    } catch (e2) {
      console.error('[STEP] Client-side WASM also failed:', e2)
      await addPlaceholder(file.name, 'STEP conversion failed.\nServer: ' + (e.message || '').substring(0, 100) + '\nWASM: ' + (e2?.message || '').substring(0, 100))
      statsText.value = file.name + ' (' + formatSize(fileSize || file.size) + ') — conversion failed'
      sceneReady.value = true
    }
  }
}

/* ── STEP Client-side fallback with occt-import-js ── */
async function loadSTEPClientSide (file) {
  await ensureThree()
  loadingMsg.value = 'Parsing STEP in browser with WASM...'

  const occtModule = await import('occt-import-js')
  const occt = await occtModule.default()
  const buffer = await file.arrayBuffer()
  const result = occt.ReadStepFile(new Uint8Array(buffer), null)

  if (!result.success || !result.meshes || result.meshes.length === 0) {
    throw new Error('No meshes from client-side OCCT')
  }

  const colors = [0x6688aa, 0x4CAF50, 0xFF9800, 0x9C27B0, 0x00BCD4, 0xF44336]
  let totalFaces = 0, totalVerts = 0

  result.meshes.forEach((md, idx) => {
    if (!md.index || !md.attributes?.position) return
    const geo = new THREE.BufferGeometry()
    geo.setAttribute('position', new THREE.Float32BufferAttribute(md.attributes.position.array, 3))
    if (md.attributes.normal) geo.setAttribute('normal', new THREE.Float32BufferAttribute(md.attributes.normal.array, 3))
    geo.setIndex(new THREE.BufferAttribute(md.index.array, 1))
    if (!md.attributes.normal) geo.computeVertexNormals()

    let col = 0xb0bec5  // light silver-blue default
    if (md.color) col = new THREE.Color(md.color[0] / 255, md.color[1] / 255, md.color[2] / 255)

    modelGroup.add(new THREE.Mesh(geo, new THREE.MeshStandardMaterial({ color: col, metalness: 0.15, roughness: 0.55, side: THREE.DoubleSide, wireframe: wireframe.value })))
    const edges = new THREE.EdgesGeometry(geo, 15)
    const em = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: 0x222233, transparent: true, opacity: 0.3 }))
    em.visible = showEdges.value
    modelGroup.add(em)
    totalFaces += md.index.array.length / 3
    totalVerts += md.attributes.position.array.length / 3
  })

  fitCameraToModel()
  statsText.value = `${result.meshes.length} bodies · ${Math.round(totalFaces).toLocaleString()} faces`
  sceneReady.value = true
}

/* ── 3DXML ── */
async function load3DXML (file) {
  await ensureThree()
  loadingMsg.value = 'Parsing 3DXML structure...'

  // Read file into memory before DOM changes
  const fileBlob = new Blob([await file.arrayBuffer()], { type: file.type || 'application/octet-stream' })
  
  await initScene()

  try {
    const token = localStorage.getItem('authToken')
    const sessionId = localStorage.getItem('sessionId') || ''
    const serverUrl = localStorage.getItem('spaceUrl') || ''
    const securityContext = localStorage.getItem('securityContext') || ''
    const fd = new FormData()
    fd.append('file', fileBlob, file.name)
    const { AUTH_BASE } = await import('../composables/useAuthApi.js')
    const axios = (await import('axios')).default

    loadingMsg.value = 'Extracting 3DXML geometry...'
    const res = await axios.post(
      `${AUTH_BASE}/files/3dxml-to-geometry?sessionId=${encodeURIComponent(sessionId)}&serverUrl=${encodeURIComponent(serverUrl)}&securityContext=${encodeURIComponent(securityContext)}`,
      fd,
      {
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
        timeout: 0
      }
    )

    const data = res.data
    productInfo.value = data.productInfo || null

    if (data.source === 'local-3dxml' && data.vertices && data.vertices.length > 0) {
      // Render extracted geometry
      loadingMsg.value = 'Rendering 3D geometry...'
      const geo = new THREE.BufferGeometry()
      const vertices = new Float32Array(data.vertices)
      geo.setAttribute('position', new THREE.Float32BufferAttribute(vertices, 3))

      if (data.normals && data.normals.length > 0) {
        geo.setAttribute('normal', new THREE.Float32BufferAttribute(new Float32Array(data.normals), 3))
      } else {
        geo.computeVertexNormals()
      }

      if (data.indices && data.indices.length > 0) {
        geo.setIndex(new THREE.BufferAttribute(new Uint32Array(data.indices), 1))
      }

      const mat = new THREE.MeshStandardMaterial({
        color: 0xb0bec5,
        metalness: 0.15,
        roughness: 0.55,
        side: THREE.DoubleSide,
        wireframe: wireframe.value
      })
      const mesh = new THREE.Mesh(geo, mat)
      modelGroup.add(mesh)

      // Edges
      const edgeGeo = new THREE.EdgesGeometry(geo, 20)
      const edgeMesh = new THREE.LineSegments(edgeGeo, new THREE.LineBasicMaterial({ color: 0x222233, transparent: true, opacity: 0.3 }))
      edgeMesh.visible = showEdges.value
      modelGroup.add(edgeMesh)

      fitCameraToModel()
      statsText.value = `${(data.faceCount || 0).toLocaleString()} faces · ${(data.vertexCount || 0).toLocaleString()} vertices`
      sceneReady.value = true
    } else if (data.source === '3dx-step-converted' && data.glbBase64) {
      // Render glTF from 3DX STEP conversion
      loadingMsg.value = 'Loading 3D model from 3DX server...'
      const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
      const loader = new GLTFLoader()

      // Decode base64 to binary
      const binaryStr = atob(data.glbBase64)
      const bytes = new Uint8Array(binaryStr.length)
      for (let i = 0; i < binaryStr.length; i++) bytes[i] = binaryStr.charCodeAt(i)
      const blob = new Blob([bytes], { type: 'model/gltf-binary' })
      const url = URL.createObjectURL(blob)

      await new Promise((resolve, reject) => {
        loader.load(url, (gltf) => {
          modelGroup.add(gltf.scene)
          URL.revokeObjectURL(url)

          let faces = 0, verts = 0
          gltf.scene.traverse(child => {
            if (child.isMesh && child.geometry) {
              const geo = child.geometry
              verts += geo.attributes.position ? geo.attributes.position.count : 0
              faces += geo.index ? geo.index.count / 3 : (geo.attributes.position ? geo.attributes.position.count / 3 : 0)
              child.material = new THREE.MeshStandardMaterial({
                color: 0xb0bec5, metalness: 0.15, roughness: 0.55,
                side: THREE.DoubleSide, wireframe: wireframe.value
              })
              const edgeGeo = new THREE.EdgesGeometry(geo, 20)
              const em = new THREE.LineSegments(edgeGeo, new THREE.LineBasicMaterial({ color: 0x222233, transparent: true, opacity: 0.3 }))
              em.visible = showEdges.value
              child.parent.add(em)
            }
          })

          fitCameraToModel()
          statsText.value = `${Math.round(faces).toLocaleString()} faces · ${verts.toLocaleString()} vertices (via 3DX)`
          sceneReady.value = true
          resolve()
        }, undefined, (err) => reject(err))
      })
    } else {
      // Metadata only — binary UVR format, can't render without DS native engine
      console.log('[3DXML] Binary UVR format — showing product info only')

      // Ensure Three.js scene is ready for placeholder
      if (!scene || !modelGroup) {
        await initScene()
      }
      await addPlaceholder(file.name, '3DXML contains binary UVR geometry — requires DS native engine for rendering')

      // Show detailed product info panel
      if (data.references && data.references.length > 0) {
        const info = { ...(productInfo.value || {}) }
        data.references.forEach((ref, i) => {
          if (ref.V_Name) info[`Part ${i + 1}`] = `${ref.V_Name} (${ref.PLM_ExternalID || ''})`
        })
        if (data.representations) {
          data.representations.forEach((rep) => {
            if (rep.format) info['3D Format'] = rep.format
            if (rep.V_discipline) info['Discipline'] = rep.V_discipline
          })
        }
        productInfo.value = info
      }

      statsText.value = '3DXML: ' + formatSize(file.size)
      sceneReady.value = true
    }
  } catch (e) {
    console.error('3DXML parsing failed:', e)
    // Fallback: show placeholder with basic info
    productInfo.value = { File: file.name, Size: formatSize(file.size) }
    await addPlaceholder(file.name, '3DXML parsing failed: ' + (e.message || 'Unknown error'))
    statsText.value = '3DXML: ' + formatSize(file.size)
    sceneReady.value = true
  }
}

/* ── xeokit 3DXML Rendering Attempt ── */
let xeokitViewer = null

async function tryXeokitRender (fileBlob, fileName) {
  try {
    const { Viewer } = await import('@xeokit/xeokit-sdk')
    const { XML3DLoaderPlugin } = await import('@xeokit/xeokit-sdk/src/plugins/XML3DLoaderPlugin/index.js')

    // Clean up any existing Three.js scene first
    cleanup()

    const container = threeMount.value
    if (!container) return false

    // Create a canvas for xeokit
    const canvasId = 'xeokit-canvas-' + Date.now()
    const canvas = document.createElement('canvas')
    canvas.id = canvasId
    canvas.style.width = '100%'
    canvas.style.height = '100%'
    container.appendChild(canvas)

    // Create xeokit Viewer
    xeokitViewer = new Viewer({
      canvasId: canvasId,
      transparent: true
    })

    // Set initial camera
    xeokitViewer.camera.eye = [10, 10, 10]
    xeokitViewer.camera.look = [0, 0, 0]
    xeokitViewer.camera.up = [0, 1, 0]

    // Create XML3D loader plugin with worker scripts path
    const xml3dLoader = new XML3DLoaderPlugin(xeokitViewer, {
      workerScriptsPath: '/libs/zipjs/'
    })

    // Create object URL from blob for loading
    const url = URL.createObjectURL(fileBlob)

    console.log('[xeokit] Loading 3DXML from blob URL:', url)

    // Load the 3DXML
    const model = xml3dLoader.load({
      id: 'my3dxml',
      src: url,
      edges: true
    })

    // Wait for load with timeout
    await new Promise((resolve, reject) => {
      let resolved = false

      model.on('loaded', () => {
        if (resolved) return
        resolved = true
        URL.revokeObjectURL(url)
        console.log('[xeokit] 3DXML loaded successfully!')
        // Fit view to model
        xeokitViewer.cameraFlight.flyTo(model)
        resolve()
      })

      model.on('error', (err) => {
        if (resolved) return
        resolved = true
        URL.revokeObjectURL(url)
        console.error('[xeokit] Load error:', err)
        reject(new Error('xeokit: ' + (err || 'load failed')))
      })

      // Timeout after 20 seconds
      setTimeout(() => {
        if (resolved) return
        resolved = true
        URL.revokeObjectURL(url)
        // Check if anything was actually loaded
        const numObjects = Object.keys(xeokitViewer.scene.objects).length
        if (numObjects > 0) {
          console.log('[xeokit] Loaded', numObjects, 'objects (timeout but have geometry)')
          xeokitViewer.cameraFlight.flyTo(xeokitViewer.scene)
          resolve()
        } else {
          reject(new Error('xeokit: timeout with no geometry loaded'))
        }
      }, 20000)
    })

    statsText.value = `${fileName} (xeokit — ${Object.keys(xeokitViewer.scene.objects).length} objects)`
    return true

  } catch (e) {
    console.warn('[xeokit] 3DXML rendering failed:', e.message)
    // Clean up xeokit viewer on failure
    if (xeokitViewer) {
      try { xeokitViewer.destroy() } catch {}
      xeokitViewer = null
    }
    // Remove any xeokit canvas elements
    const container = threeMount.value
    if (container) {
      const xeokitCanvases = container.querySelectorAll('canvas[id^="xeokit-canvas"]')
      xeokitCanvases.forEach(c => c.remove())
    }
    // Re-init Three.js scene for placeholder
    await initScene()
    return false
  }
}

/* ── Placeholder geometry ── */
async function addPlaceholder (fileName, subtitle) {
  await ensureThree()
  if (!modelGroup) return

  // Main box
  const geo = new THREE.BoxGeometry(3, 2, 4)
  const mat = new THREE.MeshPhongMaterial({ color: 0x2196F3, transparent: true, opacity: 0.6, wireframe: wireframe.value })
  const mesh = new THREE.Mesh(geo, mat)
  mesh.name = 'cadModel'
  modelGroup.add(mesh)

  // Edges
  const edges = new THREE.EdgesGeometry(geo)
  const edgeMesh = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: 0x4FC3F7 }))
  edgeMesh.name = 'cadEdges'
  edgeMesh.visible = showEdges.value
  modelGroup.add(edgeMesh)

  // A second smaller box to give it a more "mechanical" feel
  const geo2 = new THREE.CylinderGeometry(0.6, 0.6, 2.5, 16)
  const mat2 = new THREE.MeshPhongMaterial({ color: 0x009688, transparent: true, opacity: 0.5, wireframe: wireframe.value })
  const mesh2 = new THREE.Mesh(geo2, mat2)
  mesh2.position.set(0, 0, 2.5)
  mesh2.rotation.x = Math.PI / 2
  mesh2.name = 'cadModel'
  modelGroup.add(mesh2)

  // Label
  const canvas = document.createElement('canvas')
  canvas.width = 1024; canvas.height = 128
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#e8ecf0'; ctx.fillRect(0, 0, 1024, 128)
  ctx.fillStyle = '#1565C0'; ctx.font = 'bold 28px Arial'; ctx.textAlign = 'center'
  ctx.fillText(fileName, 512, 40)
  if (subtitle) { ctx.fillStyle = '#666'; ctx.font = '18px Arial'; ctx.fillText(subtitle, 512, 80) }

  const tex = new THREE.CanvasTexture(canvas)
  const spriteMat = new THREE.SpriteMaterial({ map: tex })
  const sprite = new THREE.Sprite(spriteMat)
  sprite.position.set(0, 3, 0)
  sprite.scale.set(8, 1, 1)
  modelGroup.add(sprite)

  fitCameraToModel()
  statsText.value = 'Placeholder geometry'
}

/* ── View controls ── */
function toggleWireframe () {
  wireframe.value = !wireframe.value
  if (!scene) return
  scene.traverse(c => { if (c.isMesh && c.material) c.material.wireframe = wireframe.value })
}

function toggleEdges () {
  showEdges.value = !showEdges.value
  if (!scene) return
  scene.traverse(c => { if (c.isLineSegments) c.visible = showEdges.value })
}

function resetCamera () {
  if (!camera || !controls) return
  fitCameraToModel()
}

function setView (view) {
  if (!modelGroup || !camera || !controls) return
  const box = new THREE.Box3().setFromObject(modelGroup)
  const center = box.getCenter(new THREE.Vector3())
  const size = box.getSize(new THREE.Vector3())
  const dist = Math.max(size.x, size.y, size.z) * 2

  const positions = {
    front: [center.x, center.y, center.z + dist],
    top: [center.x, center.y + dist, center.z],
    right: [center.x + dist, center.y, center.z],
    iso: [center.x + dist * 0.6, center.y + dist * 0.5, center.z + dist * 0.6]
  }
  const pos = positions[view] || positions.iso
  camera.position.set(pos[0], pos[1], pos[2])
  controls.target.copy(center)
  camera.updateProjectionMatrix()
  controls.update()
}

/* ── Export to 3D PDF ── */
async function exportToPdf () {
  if (!renderer || !scene || !camera) return
  exporting.value = true
  try {
    await exportMultiViewPdf()
  } catch (e) {
    console.error('[PDF Export] Failed:', e)
  } finally {
    exporting.value = false
  }
}

async function exportMultiViewPdf () {
  if (!renderer || !scene || !camera) return
  const { jsPDF } = await import('jspdf')

  // Load company logo for PDF footer
  let logoDataUrl = null
  try {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    await new Promise((resolve, reject) => {
      img.onload = resolve
      img.onerror = reject
      img.src = '/kplmLogo/kplm-logo.svg'
    })
    const c = document.createElement('canvas')
    c.width = img.naturalWidth || 200
    c.height = img.naturalHeight || 60
    const ctx = c.getContext('2d')
    // Dark background for white logo
    ctx.fillStyle = '#003c5a'
    ctx.fillRect(0, 0, c.width, c.height)
    ctx.drawImage(img, 0, 0, c.width, c.height)
    logoDataUrl = c.toDataURL('image/png')
  } catch { logoDataUrl = null }

  // Capture multiple views
  const views = [
    { name: 'Isometric', fn: () => setView('iso') },
    { name: 'Front', fn: () => setView('front') },
    { name: 'Top', fn: () => setView('top') },
    { name: 'Right', fn: () => setView('right') }
  ]

  const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' })
  const pageW = pdf.internal.pageSize.getWidth()
  const pageH = pdf.internal.pageSize.getHeight()

  // Header
  pdf.setFillColor(0, 60, 90)
  pdf.rect(0, 0, pageW, 18, 'F')
  pdf.setTextColor(255, 255, 255)
  pdf.setFontSize(14)
  pdf.setFont('helvetica', 'bold')
  pdf.text('3D CAD Export — ' + (loadedFileName.value || 'Untitled'), 10, 12)
  pdf.setFontSize(8)
  pdf.text('Generated: ' + new Date().toLocaleString(), pageW - 10, 12, { align: 'right' })

  // Product info
  let yPos = 25
  if (productInfo.value) {
    pdf.setTextColor(0, 86, 133)
    pdf.setFontSize(10)
    pdf.setFont('helvetica', 'bold')
    pdf.text('Product Information', 10, yPos)
    yPos += 6
    pdf.setTextColor(50, 50, 50)
    pdf.setFontSize(8)
    pdf.setFont('helvetica', 'normal')
    for (const [key, val] of Object.entries(productInfo.value)) {
      pdf.text(`${key}: ${val}`, 12, yPos)
      yPos += 4
      if (yPos > pageH - 20) break
    }
    yPos += 4
  }

  // Isometric view on first page
  setView('iso')
  await new Promise(r => setTimeout(r, 300))
  renderer.render(scene, camera)
  const isoImg = renderer.domElement.toDataURL('image/png', 1.0)
  const imgY = Math.max(yPos, 30)
  const imgH = pageH - imgY - 15
  const imgW = imgH * (renderer.domElement.width / renderer.domElement.height)
  pdf.addImage(isoImg, 'PNG', (pageW - imgW) / 2, imgY, imgW, imgH)

  // Footer with company logo
  pdf.setFillColor(0, 60, 90)
  pdf.rect(0, pageH - 12, pageW, 12, 'F')
  if (logoDataUrl) {
    try { pdf.addImage(logoDataUrl, 'PNG', 6, pageH - 11, 22, 10) } catch {}
  }
  pdf.setTextColor(255, 255, 255)
  pdf.setFontSize(7)
  pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd. All rights reserved.`, 32, pageH - 4)
  pdf.text(statsText.value || '', pageW - 10, pageH - 4, { align: 'right' })

  // Additional views
  for (let i = 1; i < views.length; i++) {
    pdf.addPage()
    pdf.setFillColor(0, 60, 90)
    pdf.rect(0, 0, pageW, 14, 'F')
    pdf.setTextColor(255, 255, 255)
    pdf.setFontSize(11)
    pdf.setFont('helvetica', 'bold')
    pdf.text(`${views[i].name} View — ${loadedFileName.value || 'Untitled'}`, 10, 10)
    views[i].fn()
    await new Promise(r => setTimeout(r, 300))
    renderer.render(scene, camera)
    const viewImg = renderer.domElement.toDataURL('image/png', 1.0)
    const vImgH = pageH - 30
    const vImgW = vImgH * (renderer.domElement.width / renderer.domElement.height)
    pdf.addImage(viewImg, 'PNG', (pageW - vImgW) / 2, 18, vImgW, vImgH)
    pdf.setFillColor(0, 60, 90)
    pdf.rect(0, pageH - 12, pageW, 12, 'F')
    if (logoDataUrl) {
      try { pdf.addImage(logoDataUrl, 'PNG', 6, pageH - 11, 22, 10) } catch {}
    }
    pdf.setTextColor(255, 255, 255)
    pdf.setFontSize(7)
    pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd.`, 32, pageH - 4)
    pdf.text(`Page ${i + 1} of ${views.length}`, pageW - 10, pageH - 4, { align: 'right' })
  }

  setView('iso')
  const safeName = (loadedFileName.value || 'cad-export').replace(/\.[^.]+$/, '')
  pdf.save(`${safeName}_3DView.pdf`)
}

function updateStats (geometry) {
  if (!geometry) return
  const verts = geometry.attributes.position ? geometry.attributes.position.count : 0
  const faces = geometry.index ? geometry.index.count / 3 : verts / 3
  statsText.value = `${Math.round(faces).toLocaleString()} faces · ${verts.toLocaleString()} vertices`
}

function formatSize (b) { if (b < 1024) return b + ' B'; if (b < 1048576) return (b / 1024).toFixed(1) + ' KB'; return (b / 1048576).toFixed(1) + ' MB' }

/* ── Cleanup ── */
function cleanup () {
  if (animId) cancelAnimationFrame(animId)
  if (resizeObs) resizeObs.disconnect()
  if (renderer) {
    if (renderer.domElement && renderer.domElement.parentNode) renderer.domElement.parentNode.removeChild(renderer.domElement)
    renderer.dispose()
  }
  // Clean up xeokit viewer if active
  if (xeokitViewer) {
    try { xeokitViewer.destroy() } catch {}
    xeokitViewer = null
  }
  renderer = null; scene = null; camera = null; controls = null; animId = null; modelGroup = null; resizeObs = null
}

onMounted(() => {
  updateCanvasHeight()
  window.addEventListener('resize', updateCanvasHeight)
})

onBeforeUnmount(() => {
  if (loadedFileName.value) {
    axios.delete(`/api/local-auth/files/cameo-data/${encodeURIComponent(loadedFileName.value)}`).catch(() => {})
  }
  sceneReady.value = false
  productInfo.value = null
  statsText.value = ''
  loadedFileName.value = ''
  loading.value = false
  cleanup()
  window.removeEventListener('resize', updateCanvasHeight)
})
</script>

<style scoped>
.cad-root { background:#f0f4f8; display:flex; flex-direction:column; flex:1; min-height:0; overflow:hidden; }
.cad-toolbar { background:linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); border-bottom:none; height:46px; min-height:46px; flex-shrink:0; }
.cad-toolbar :deep(.v-field) { color:#fff !important; }
.cad-toolbar :deep(.v-field .v-icon) { color:rgba(255,255,255,.7) !important; }
.cad-toolbar .toolbar-btn, .cad-toolbar .toolbar-btn-group .v-btn { background:rgba(255,255,255,.92) !important; color:#005685 !important; min-width:34px; }
.cad-toolbar .toolbar-btn .v-icon, .cad-toolbar .toolbar-btn-group .v-btn .v-icon { color:#005685 !important; }
.cad-toolbar .toolbar-btn.active { background:#fff !important; box-shadow:0 1px 4px rgba(0,0,0,.15); }
.cad-canvas { flex:1; min-height:200px; position:relative; overflow:hidden; background:radial-gradient(circle, rgba(84,179,214,0.18) 0%, transparent 70%), #f0f4f8; }
.cad-empty { position:absolute; inset:0; display:flex; flex-direction:column; align-items:center; justify-content:center; }
.cad-info { position:absolute; top:10px; left:10px; background:rgba(255,255,255,.95) !important; border:1px solid #ddd; box-shadow:0 2px 8px rgba(0,0,0,.1); z-index:5; }
.cad-stats { position:absolute; bottom:10px; right:10px; background:rgba(255,255,255,.9); color:#555; font-size:11px; padding:4px 10px; border-radius:6px; border:1px solid #ddd; z-index:5; }
</style>
