<template>
  <div class="cameo-root">
    <!-- ── Toolbar ── -->
    <div class="cameo-toolbar d-flex align-center ga-2 px-3">
      <v-btn size="small" variant="flat" color="white" rounded="lg" class="text-blue-darken-3" @click="triggerUpload">
        <v-icon start size="16">mdi-upload</v-icon>Upload .mdzip
      </v-btn>
      <input ref="uploadInput" type="file" accept=".mdzip" hidden @change="onUploadFile" />

      <v-chip v-if="loadedFileName" size="small" color="white" variant="flat" class="text-blue-darken-3" closable @click:close="clearGraph">
        <v-icon start size="14">mdi-file-outline</v-icon>{{ loadedFileName }}
      </v-chip>

      <v-divider vertical class="mx-1" style="border-color:rgba(255,255,255,.25)" />

      <v-text-field v-model="searchText" prepend-inner-icon="mdi-magnify" placeholder="Type node name..." density="compact" variant="solo-filled" flat hide-details clearable bg-color="rgba(255,255,255,0.15)" style="max-width:180px;font-size:12px" />

      <v-select v-model="selectedRelationType" :items="relationFilterOptions" label="Relationship" density="compact" variant="solo-filled" flat hide-details bg-color="rgba(255,255,255,0.15)" style="max-width:140px;font-size:12px" />

      <v-divider vertical class="mx-1" style="border-color:rgba(255,255,255,.25)" />

      <!-- Domain toggles -->
      <v-chip v-for="d in allDomains" :key="d" :color="isDomainVisible(d) ? domainColor(d) : 'grey-lighten-1'" :variant="isDomainVisible(d) ? 'flat' : 'outlined'" size="x-small" label class="mx-0" style="font-weight:600" @click="toggleDomain(d)">{{ domainShort(d) }}</v-chip>

      <v-spacer />

      <!-- Layout toggle -->
      <v-btn-toggle v-model="layoutMode" mandatory density="compact" rounded="lg" class="mr-2 toolbar-btn-group">
        <v-btn value="grid" size="small" title="Column Grid Layout"><v-icon size="16">mdi-view-column-outline</v-icon></v-btn>
        <v-btn value="force" size="small" title="Force Simulation Layout"><v-icon size="16">mdi-blur</v-icon></v-btn>
      </v-btn-toggle>

      <!-- Zoom controls -->
      <div class="toolbar-btn-group d-flex">
        <v-btn size="small" rounded="lg" class="mr-1" @click="zoomIn"><v-icon size="16">mdi-magnify-plus-outline</v-icon></v-btn>
        <v-btn size="small" rounded="lg" class="mr-1" @click="zoomOut"><v-icon size="16">mdi-magnify-minus-outline</v-icon></v-btn>
        <v-btn size="small" rounded="lg" class="mr-1" @click="resetView"><v-icon size="16">mdi-fit-to-screen-outline</v-icon></v-btn>
        <v-btn size="small" rounded="lg" title="Export PDF" :loading="exporting" @click="exportToPdf"><v-icon size="16">mdi-file-pdf-box</v-icon></v-btn>
      </div>
    </div>

    <!-- ── Canvas area ── -->
    <div ref="canvasContainer" class="cameo-canvas" :style="{ height: canvasHeight + 'px' }">
      <svg ref="svgEl" :width="canvasWidth" :height="canvasHeight"></svg>

      <!-- Empty state -->
      <div v-if="!loading && (!graphData.nodes || graphData.nodes.length === 0)" class="cameo-empty">
        <v-icon size="56" color="grey-darken-1" class="mb-3">mdi-graph-outline</v-icon>
        <div class="text-body-1 text-grey-darken-1 mb-1 font-weight-bold">No MBSE Graph Loaded</div>
        <div class="text-body-2 text-grey mb-3">Upload a .mdzip file to visualize the SysML data model</div>
        <v-btn color="deep-purple-lighten-2" variant="flat" rounded="lg" size="small" @click="triggerUpload"><v-icon start size="16">mdi-upload</v-icon>Upload .mdzip</v-btn>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="cameo-empty" style="background:rgba(240,242,245,.92)">
        <v-progress-circular indeterminate color="deep-purple-lighten-2" size="44" />
        <span class="text-grey-darken-1 ml-3 mt-2">Parsing MDZip...</span>
      </div>

      <!-- Legend overlay -->
      <div class="cameo-legend" v-if="allDomains.length > 0">
        <div class="leg-title">DOMAINS</div>
        <div v-for="d in allDomains" :key="'l'+d" class="leg-row"><span class="leg-dot" :style="{background:domainColor(d)}" /><span>{{ domainShort(d) }}</span></div>
        <div class="leg-title mt-2">CONNECTIONS</div>
        <div v-for="rt in allRelationTypes" :key="'r'+rt" class="leg-row"><span class="leg-line" :style="{background:edgeColor(rt)}" /><span>{{ rt }} ({{ edgeCounts[rt]||0 }})</span></div>
        <div class="leg-row mt-1" style="color:rgba(255,255,255,.3)">{{ graphData.nodes?.length||0 }} nodes · {{ graphData.edges?.length||0 }} edges</div>
      </div>

      <!-- Detail panel -->
      <v-card v-if="selectedNode" class="cameo-detail" elevation="8" max-width="340">
        <v-card-title class="d-flex align-center pa-3 pb-1">
          <span class="leg-dot mr-2" :style="{background:domainColor(selectedNode.domain)}" />
          <span class="text-body-2 font-weight-bold" style="word-break:break-word;color:#333">{{ selectedNode.name }}</span>
          <v-spacer /><v-btn icon size="x-small" variant="text" color="grey" @click="selectedNode=null"><v-icon size="14">mdi-close</v-icon></v-btn>
        </v-card-title>
        <v-card-text class="pa-3 pt-1" style="color:#555">
          <v-chip :color="domainColor(selectedNode.domain)" size="x-small" label class="mb-2">{{ selectedNode.domain }}</v-chip>
          <div v-if="selectedNode.description" class="text-caption mb-2" style="max-height:80px;overflow-y:auto;color:#999">{{ selectedNode.description }}</div>
          <div class="text-caption" style="color:#555"><strong>Connections:</strong> {{ getNodeConns(selectedNode.id).length }}</div>
          <div v-for="c in getNodeConns(selectedNode.id).slice(0,12)" :key="c.id+c.type" class="text-caption pl-2" style="color:#777">
            <span :style="{color:edgeColor(c.type)}">{{ c.type }}</span> → {{ c.name }}
          </div>
        </v-card-text>
      </v-card>
    </div>
  </div>
</template>

<script setup>
import { showAlert } from '../composables/useDialog.js'
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import * as d3 from 'd3'

/* ── Constants ── */
const DC = { Requirement:'#e74c3c', SystemRequirement:'#c0392b', Function:'#9b59b6', SystemComponent:'#2ecc71', ComponentInterface:'#f39c12', MechanicalComponent:'#3498db' }
const DS = { Requirement:'Req', SystemRequirement:'SysReq', Function:'Func', SystemComponent:'Logical', ComponentInterface:'Interface', MechanicalComponent:'Mech' }
const DO = { Requirement:0, SystemRequirement:1, Function:2, SystemComponent:3, ComponentInterface:4, MechanicalComponent:5 }
const EC = { satisfy:'#f39c12', allocate:'#2ecc71', refine:'#3498db', deriveReqt:'#9b59b6', verify:'#e74c3c', partOf:'#555' }

/* ── State ── */
const loading = ref(false)
const exporting = ref(false)
const loadedFileName = ref('')
const graphData = ref({ nodes:[], edges:[], domains:[], relationTypes:[] })
const searchText = ref('')
const selectedRelationType = ref('All')
const hiddenDomains = ref(new Set())
const selectedNode = ref(null)
const layoutMode = ref('grid')
const svgEl = ref(null)
const canvasContainer = ref(null)
const uploadInput = ref(null)
const canvasWidth = ref(800)
const canvasHeight = ref(600)

let svgSel = null, gRoot = null, zoomB = null, sim = null

/* ── Computed ── */
const allDomains = computed(() => graphData.value.domains || [])
const allRelationTypes = computed(() => graphData.value.relationTypes || [])
const relationFilterOptions = computed(() => ['All', ...(graphData.value.relationTypes || [])])
const edgeCounts = computed(() => { const c = {}; for (const e of graphData.value.edges||[]) c[e.type]=(c[e.type]||0)+1; return c })

const filteredNodes = computed(() => {
  let n = graphData.value.nodes || []
  if (hiddenDomains.value.size) n = n.filter(x => !hiddenDomains.value.has(x.domain))
  return n
})
const filteredEdges = computed(() => {
  let e = graphData.value.edges || []
  const vis = new Set(filteredNodes.value.map(n => n.id))
  e = e.filter(x => vis.has(x.source) && vis.has(x.target))
  if (selectedRelationType.value !== 'All') e = e.filter(x => x.type === selectedRelationType.value)
  return e
})
const searchIds = computed(() => {
  if (!searchText.value || searchText.value.length < 2) return null
  const q = searchText.value.toLowerCase()
  return new Set((graphData.value.nodes||[]).filter(n => n.name?.toLowerCase().includes(q)||n.id?.toLowerCase().includes(q)).map(n => n.id))
})

/* ── Helpers ── */
function domainColor(d) { return DC[d]||'#888' }
function domainShort(d) { return DS[d]||d }
function edgeColor(t) { return EC[t]||'#555' }
function isDomainVisible(d) { return !hiddenDomains.value.has(d) }
function toggleDomain(d) { const s=new Set(hiddenDomains.value); s.has(d)?s.delete(d):s.add(d); hiddenDomains.value=s }
function trunc(s,n) { return !s?'':s.length>n?s.substring(0,n-1)+'…':s }
function getNodeConns(id) {
  const nm={}; for(const n of graphData.value.nodes||[]) nm[n.id]=n
  return (graphData.value.edges||[]).reduce((a,e)=>{
    if(e.source===id&&nm[e.target]) a.push({id:e.target,name:nm[e.target].name,type:e.type})
    else if(e.target===id&&nm[e.source]) a.push({id:e.source,name:nm[e.source].name,type:e.type})
    return a
  },[])
}

/* ── Upload ── */
function triggerUpload() { uploadInput.value?.click() }
function clearGraph() { graphData.value={nodes:[],edges:[],domains:[],relationTypes:[]}; loadedFileName.value=''; if(svgEl.value) d3.select(svgEl.value).selectAll('*').remove() }

async function onUploadFile(ev) {
  const f=ev.target?.files?.[0]; if(!f) return; ev.target.value=''; loading.value=true; selectedNode.value=null; loadedFileName.value=f.name
  try {
    const tk=localStorage.getItem('authToken'); const fd=new FormData(); fd.append('file',f)
    const {AUTH_BASE}=await import('../composables/useAuthApi.js'); const ax=(await import('axios')).default
    const res=await ax.post(`${AUTH_BASE}/cameo/graph-upload`,fd,{headers:{Authorization:`Bearer ${tk}`,'Content-Type':'multipart/form-data'},timeout:120000})
    graphData.value=res.data; await nextTick()
    // Wait for layout to settle before rendering
    requestAnimationFrame(()=>{ requestAnimationFrame(()=>render()) })
  } catch(e) { console.error(e); showAlert('Failed: '+(e.response?.data?.error||e.message), { title: 'Could not load file', type: 'error' }); loadedFileName.value='' }
  finally { loading.value=false }
}

/* ── Zoom ── */
function zoomIn() { if(svgSel&&zoomB) svgSel.transition().duration(300).call(zoomB.scaleBy,1.5) }
function zoomOut() { if(svgSel&&zoomB) svgSel.transition().duration(300).call(zoomB.scaleBy,0.67) }
function resetView() { fitToView() }

/* ── Export PDF ── */
async function exportToPdf () {
  if (!svgEl.value || graphData.value.nodes.length === 0) return
  exporting.value = true
  try {
    const { jsPDF } = await import('jspdf')

    // Load company logo
    let logoDataUrl = null
    try {
      const img = new Image()
      img.crossOrigin = 'anonymous'
      await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; img.src = '/kplmLogo/kplm-logo.svg' })
      const c = document.createElement('canvas')
      c.width = img.naturalWidth || 200; c.height = img.naturalHeight || 60
      const ctx = c.getContext('2d')
      ctx.fillStyle = '#003c5a'; ctx.fillRect(0, 0, c.width, c.height)
      ctx.drawImage(img, 0, 0, c.width, c.height)
      logoDataUrl = c.toDataURL('image/png')
    } catch { logoDataUrl = null }

    // Reset zoom to fit entire graph before capture
    fitToView()
    await new Promise(r => setTimeout(r, 500))

    // Capture SVG as image
    const svgNode = svgEl.value
    const serializer = new XMLSerializer()
    let svgString = serializer.serializeToString(svgNode)
    // Ensure SVG has xmlns
    if (!svgString.includes('xmlns=')) {
      svgString = svgString.replace('<svg', '<svg xmlns="http://www.w3.org/2000/svg"')
    }

    const svgBlob = new Blob([svgString], { type: 'image/svg+xml;charset=utf-8' })
    const url = URL.createObjectURL(svgBlob)

    const img2 = new Image()
    await new Promise((resolve, reject) => {
      img2.onload = resolve
      img2.onerror = reject
      img2.src = url
    })

    // Draw SVG to canvas for PNG conversion
    const canvas = document.createElement('canvas')
    const scale = 4 // Very high DPI for crisp text
    canvas.width = svgNode.clientWidth * scale
    canvas.height = svgNode.clientHeight * scale
    const ctx = canvas.getContext('2d')
    ctx.fillStyle = '#f0f4f8'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.scale(scale, scale)
    ctx.drawImage(img2, 0, 0, svgNode.clientWidth, svgNode.clientHeight)
    URL.revokeObjectURL(url)

    const imgData = canvas.toDataURL('image/png', 1.0)

    // Create PDF (landscape A3 for more detail)
    const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a3' })
    const pageW = pdf.internal.pageSize.getWidth()
    const pageH = pdf.internal.pageSize.getHeight()

    // Header
    pdf.setFillColor(0, 60, 90)
    pdf.rect(0, 0, pageW, 18, 'F')
    pdf.setTextColor(255, 255, 255)
    pdf.setFontSize(14)
    pdf.setFont('helvetica', 'bold')
    pdf.text('MBSE Data Model Graph — ' + (loadedFileName.value || 'Untitled'), 10, 12)
    pdf.setFontSize(8)
    pdf.text('Generated: ' + new Date().toLocaleString(), pageW - 10, 12, { align: 'right' })

    // Graph stats
    pdf.setTextColor(0, 86, 133)
    pdf.setFontSize(9)
    pdf.setFont('helvetica', 'normal')
    const stats = `${graphData.value.nodes.length} nodes · ${graphData.value.edges.length} relationships · ${graphData.value.domains.length} domains`
    pdf.text(stats, 10, 24)

    // Graph image
    const imgY = 28
    const imgH = pageH - imgY - 16
    const imgW = imgH * (canvas.width / canvas.height)
    const imgX = Math.max(5, (pageW - imgW) / 2)
    pdf.addImage(imgData, 'PNG', imgX, imgY, Math.min(imgW, pageW - 10), imgH)

    // Footer with company logo
    pdf.setFillColor(0, 60, 90)
    pdf.rect(0, pageH - 12, pageW, 12, 'F')
    if (logoDataUrl) {
      try { pdf.addImage(logoDataUrl, 'PNG', 6, pageH - 11, 22, 10) } catch {}
    }
    pdf.setTextColor(255, 255, 255)
    pdf.setFontSize(7)
    pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd. All rights reserved.`, 32, pageH - 4)
    pdf.text(stats, pageW - 10, pageH - 4, { align: 'right' })

    // Download
    const safeName = (loadedFileName.value || 'mbse-graph').replace(/\.[^.]+$/, '')
    pdf.save(`${safeName}_MBSE_Graph.pdf`)

  } catch (e) {
    console.error('[MBSE PDF] Export failed:', e)
  } finally {
    exporting.value = false
  }
}

function fitToView() {
  if(!gRoot||!svgSel||!canvasContainer.value) return
  const b=gRoot.node().getBBox(); if(!b.width) return
  const w=canvasWidth.value, h=canvasHeight.value
  // Scale to fill viewport — no arbitrary max cap
  const sc=Math.min(w/(b.width+80),h/(b.height+60))*0.95
  const tx=w/2-(b.x+b.width/2)*sc, ty=h/2-(b.y+b.height/2)*sc
  svgSel.transition().duration(500).call(zoomB.transform,d3.zoomIdentity.translate(tx,ty).scale(sc))
}

/* ── Render dispatcher ── */
function render() { layoutMode.value==='grid' ? renderGrid() : renderForce() }

/* ══════════════════════════════════════════════════════════════════════
   GRID LAYOUT — fixed columns, nodes stacked vertically
   ══════════════════════════════════════════════════════════════════════ */
function renderGrid() {
  if(!svgEl.value||!canvasContainer.value) return; cleanup()
  updateCanvasSize()
  const W=canvasWidth.value, H=canvasHeight.value
  svgSel=d3.select(svgEl.value).attr('width',W).attr('height',H)
  gRoot=svgSel.append('g')
  zoomB=d3.zoom().scaleExtent([0.05,10]).on('zoom',e=>gRoot.attr('transform',e.transform))
  svgSel.call(zoomB)

  const nodes=filteredNodes.value, edges=filteredEdges.value
  if(!nodes.length) return

  const NW=180,NH=38,NR=16,CG=70,RG=16,HH=50, cw=NW+CG
  const doms=[...new Set(nodes.map(n=>n.domain))].sort((a,b)=>(DO[a]??99)-(DO[b]??99))
  const dn={}; doms.forEach(d=>{dn[d]=nodes.filter(n=>n.domain===d)})
  const pos={}
  doms.forEach((d,ci)=>{ dn[d].forEach((n,ri)=>{ pos[n.id]={x:ci*cw+CG/2+NW/2, y:HH+ri*(NH+RG)+NH/2, domain:n.domain, name:n.name, description:n.description, number:n.number, id:n.id} }) })
  const maxR=Math.max(...doms.map(d=>dn[d].length),1), tH=HH+maxR*(NH+RG)+40

  // Column backgrounds + headers
  doms.forEach((d,i)=>{
    gRoot.append('rect').attr('x',i*cw+CG/2-6).attr('y',0).attr('width',NW+12).attr('height',tH).attr('fill',domainColor(d)).attr('opacity',0.06).attr('rx',6)
    gRoot.append('text').attr('x',i*cw+CG/2+NW/2).attr('y',24).attr('text-anchor','middle').attr('fill',domainColor(d)).attr('font-size','12px').attr('font-weight','700').text(domainShort(d).toUpperCase())
  })

  // Edges
  const nset=new Set(Object.keys(pos))
  const ep=gRoot.append('g').selectAll('path').data(edges.filter(e=>nset.has(e.source)&&nset.has(e.target))).join('path')
    .attr('d',d=>{ const s=pos[d.source],t=pos[d.target]; if(!s||!t) return ''
      if(s.domain===t.domain){ const mx=s.x+90; return `M${s.x+NW/2},${s.y}C${mx},${s.y} ${mx},${t.y} ${t.x+NW/2},${t.y}` }
      const c1=s.x+(t.x-s.x)*0.4, c2=s.x+(t.x-s.x)*0.6
      return `M${s.x+(t.x>s.x?NW/2:-NW/2)},${s.y}C${c1},${s.y} ${c2},${t.y} ${t.x+(t.x>s.x?-NW/2:NW/2)},${t.y}` })
    .attr('stroke',d=>edgeColor(d.type)).attr('stroke-width',1.8).attr('fill','none').attr('opacity',0.5)
    .attr('stroke-dasharray',d=>d.type==='partOf'?'5,4':null)

  // Nodes
  const nd=Object.values(pos)
  const ng=gRoot.append('g').attr('class','nodes').selectAll('g').data(nd,d=>d.id).join('g')
    .attr('transform',d=>`translate(${d.x},${d.y})`).attr('cursor','pointer')
  ng.append('rect').attr('x',-NW/2).attr('y',-NH/2).attr('width',NW).attr('height',NH).attr('rx',NR).attr('ry',NR)
    .attr('fill','#fff').attr('fill-opacity',1).attr('stroke',d=>domainColor(d.domain)).attr('stroke-width',2)
  ng.append('text').attr('text-anchor','middle').attr('dy','0.35em').attr('fill','#333').attr('font-size','12px').attr('font-weight','500')
    .text(d=>trunc(d.name,24)).append('title').text(d=>d.name)

  attachInteractions(ng,ep)
  setTimeout(()=>fitToView(),50)
}

/* ══════════════════════════════════════════════════════════════════════
   FORCE LAYOUT — D3 force simulation
   ══════════════════════════════════════════════════════════════════════ */
function renderForce() {
  if(!svgEl.value||!canvasContainer.value) return; cleanup()
  updateCanvasSize()
  const W=canvasWidth.value, H=canvasHeight.value
  svgSel=d3.select(svgEl.value).attr('width',W).attr('height',H)
  gRoot=svgSel.append('g')
  zoomB=d3.zoom().scaleExtent([0.05,10]).on('zoom',e=>gRoot.attr('transform',e.transform))
  svgSel.call(zoomB)

  const nodes=filteredNodes.value.map(n=>({...n}))
  const nm={}; nodes.forEach(n=>{nm[n.id]=n})
  const edges=filteredEdges.value.map(e=>({source:e.source,target:e.target,type:e.type})).filter(e=>nm[e.source]&&nm[e.target])
  if(!nodes.length) return

  const NW=180,NH=38,NR=16
  const doms=[...new Set(nodes.map(n=>n.domain))].sort((a,b)=>(DO[a]??99)-(DO[b]??99))
  const colSp=Math.max(280,W/(doms.length+1)), di={}; doms.forEach((d,i)=>{di[d]=i})

  // Column headers
  doms.forEach((d,i)=>{ gRoot.append('text').attr('x',colSp*(i+1)).attr('y',28).attr('text-anchor','middle').attr('fill',domainColor(d)).attr('font-size','12px').attr('font-weight','700').text(domainShort(d).toUpperCase()) })

  sim=d3.forceSimulation(nodes)
    .force('link',d3.forceLink(edges).id(d=>d.id).distance(130).strength(0.2))
    .force('charge',d3.forceManyBody().strength(-450))
    .force('x',d3.forceX(d=>colSp*(di[d.domain]+1)).strength(0.65))
    .force('y',d3.forceY(H/2).strength(0.04))
    .force('collision',d3.forceCollide(55))
    .alphaDecay(0.02)

  const ep=gRoot.append('g').selectAll('path').data(edges).join('path')
    .attr('stroke',d=>edgeColor(d.type)).attr('stroke-width',1.8).attr('fill','none').attr('opacity',0.45)
    .attr('stroke-dasharray',d=>d.type==='partOf'?'5,4':null)

  const ng=gRoot.append('g').attr('class','nodes').selectAll('g').data(nodes).join('g').attr('cursor','pointer')
    .call(d3.drag()
      .on('start',(ev,d)=>{if(!ev.active)sim.alphaTarget(0.3).restart();d.fx=d.x;d.fy=d.y})
      .on('drag',(ev,d)=>{d.fx=ev.x;d.fy=ev.y})
      .on('end',(ev,d)=>{if(!ev.active)sim.alphaTarget(0);d.fx=null;d.fy=null}))

  ng.append('rect').attr('x',-NW/2).attr('y',-NH/2).attr('width',NW).attr('height',NH).attr('rx',NR).attr('ry',NR)
    .attr('fill','#fff').attr('fill-opacity',1).attr('stroke',d=>domainColor(d.domain)).attr('stroke-width',2)
  ng.append('text').attr('text-anchor','middle').attr('dy','0.35em').attr('fill','#333').attr('font-size','12px').attr('font-weight','500')
    .text(d=>trunc(d.name,24)).append('title').text(d=>d.name)

  attachInteractions(ng,ep)

  sim.on('tick',()=>{
    ep.attr('d',d=>{ const dx=d.target.x-d.source.x,dy=d.target.y-d.source.y,dr=Math.sqrt(dx*dx+dy*dy)*1.3
      return `M${d.source.x},${d.source.y}A${dr},${dr} 0 0,1 ${d.target.x},${d.target.y}` })
    ng.attr('transform',d=>`translate(${d.x},${d.y})`)
  })
  sim.on('end',()=>fitToView())
}

/* ── Shared interactions ── */
function attachInteractions(ng,ep) {
  ng.on('mouseover',function(ev,d){
    const c=new Set([d.id])
    ep.attr('opacity',e=>{const s=e.source?.id||e.source,t=e.target?.id||e.target; if(s===d.id||t===d.id){c.add(s);c.add(t);return 1} return 0.06})
      .attr('stroke-width',e=>{const s=e.source?.id||e.source,t=e.target?.id||e.target; return(s===d.id||t===d.id)?3:1})
    ng.select('rect').attr('fill-opacity',n=>c.has(n.id)?0.35:0.05)
    ng.select('text').attr('opacity',n=>c.has(n.id)?1:0.15)
  })
  ng.on('mouseout',()=>{ep.attr('opacity',0.45).attr('stroke-width',1.8);ng.select('rect').attr('fill-opacity',0.12);ng.select('text').attr('opacity',1)})
  ng.on('click',(ev,d)=>{ev.stopPropagation();selectedNode.value=d})
  svgSel.on('click',()=>{selectedNode.value=null})
}

function cleanup() { if(sim){sim.stop();sim=null}; if(svgEl.value) d3.select(svgEl.value).selectAll('*').remove() }

/* ── Watchers ── */
watch(searchIds,(ids)=>{
  if(!gRoot)return; const ng=gRoot.selectAll('.nodes g')
  if(!ids){ng.select('rect').attr('fill-opacity',0.12);ng.select('text').attr('opacity',1);return}
  ng.select('rect').attr('fill-opacity',d=>ids.has(d.id)?0.4:0.03)
  ng.select('text').attr('opacity',d=>ids.has(d.id)?1:0.08)
})

watch([hiddenDomains,selectedRelationType],()=>{if(graphData.value.nodes?.length)render()},{deep:true})
watch(layoutMode,()=>{if(graphData.value.nodes?.length)render()})

function updateCanvasSize() {
  if(!canvasContainer.value) return
  const r = canvasContainer.value.getBoundingClientRect()
  canvasWidth.value = Math.max(r.width || canvasContainer.value.clientWidth, 400)
  canvasHeight.value = Math.max(r.height || canvasContainer.value.clientHeight, 300)
  // If height is still too small, calculate from viewport
  if(canvasHeight.value < 200) canvasHeight.value = window.innerHeight - 130
}

let resizeObserver = null

onMounted(()=>{
  updateCanvasSize()
  // Watch for container resize
  if(canvasContainer.value && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(()=>{
      updateCanvasSize()
      if(graphData.value.nodes?.length) { render() }
    })
    resizeObserver.observe(canvasContainer.value)
  }
  window.addEventListener('resize', updateCanvasSize)
})

onBeforeUnmount(()=>{
  cleanup()
  if(resizeObserver) resizeObserver.disconnect()
  window.removeEventListener('resize', updateCanvasSize)
})
</script>

<style scoped>
.cameo-root { background:#f0f4f8; display:flex; flex-direction:column; flex:1; overflow:hidden; }
.cameo-toolbar { background:linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); border-bottom:none; height:46px; min-height:46px; flex-shrink:0; overflow-x:auto; }
.cameo-toolbar :deep(.v-field) { color:#fff !important; }
.cameo-toolbar :deep(.v-field__outline) { border-color:rgba(255,255,255,.2) !important; }
.cameo-toolbar :deep(.v-label) { color:rgba(255,255,255,.7) !important; }
.cameo-toolbar :deep(.v-field .v-icon) { color:rgba(255,255,255,.7) !important; }
.cameo-toolbar :deep(.v-field input) { color:#fff !important; }
.cameo-toolbar :deep(.v-field input::placeholder) { color:rgba(255,255,255,.5) !important; }
.cameo-toolbar .toolbar-btn-group .v-btn { background:rgba(255,255,255,.92) !important; color:#005685 !important; min-width:34px; }
.cameo-toolbar .toolbar-btn-group .v-btn .v-icon { color:#005685 !important; }
.cameo-toolbar .toolbar-btn-group .v-btn--active { background:#fff !important; color:#003c5a !important; box-shadow:0 1px 4px rgba(0,0,0,.15); }
.cameo-toolbar .toolbar-btn-group .v-btn--active .v-icon { color:#003c5a !important; }
.cameo-canvas { flex:1; min-height:200px; position:relative; overflow:hidden; background:radial-gradient(circle, rgba(84,179,214,0.18) 0%, transparent 70%), #f0f4f8; }
.cameo-canvas svg { display:block; position:absolute; inset:0; }
.cameo-empty { position:absolute; inset:0; display:flex; flex-direction:column; align-items:center; justify-content:center; }
.cameo-legend { position:absolute; bottom:10px; left:10px; background:rgba(255,255,255,.95); padding:10px 14px; border-radius:8px; border:1px solid #ddd; box-shadow:0 2px 8px rgba(0,0,0,.08); z-index:5; font-size:11px; }
.leg-title { color:#555; font-weight:700; font-size:10px; margin-bottom:3px; }
.leg-row { display:flex; align-items:center; gap:6px; color:#666; line-height:1.6; }
.leg-dot { display:inline-block; width:10px; height:10px; border-radius:2px; flex-shrink:0; }
.leg-line { display:inline-block; width:18px; height:3px; border-radius:2px; flex-shrink:0; }
.cameo-detail { position:absolute; top:10px; right:10px; background:rgba(255,255,255,.97) !important; color:#333 !important; border:1px solid #ddd; box-shadow:0 4px 16px rgba(0,0,0,.1); z-index:5; }
</style>
