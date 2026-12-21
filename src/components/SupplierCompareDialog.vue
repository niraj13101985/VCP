<template>
  <v-dialog :model-value="dialog" fullscreen scrollable persistent :z-index="2500" @update:model-value="$emit('close')">
    <v-card rounded="0" class="cmp-card">
      <v-toolbar color="secondary" density="compact" flat>
        <v-icon class="ml-3" color="white">mdi-compare-horizontal</v-icon>
        <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">{{ isDdp ? 'Compare Packages (DDP)' : 'Compare Supplier Packages' }}</v-toolbar-title>
        <v-spacer />
        <v-btn icon color="white" size="small" @click="$emit('close')"><v-icon>mdi-close</v-icon></v-btn>
      </v-toolbar>

      <v-card-text class="cmp-body">
        <!-- Selection -->
        <div class="sel-panel">
          <v-row dense align="center">
            <v-col cols="12" md="4">
              <v-autocomplete v-model="leftId" :items="options" item-title="label" item-value="id" label="Base (older)" density="compact"
                              variant="outlined" hide-details clearable prepend-inner-icon="mdi-alpha-a-circle-outline" />
            </v-col>
            <v-col cols="auto" class="px-0"><v-btn icon size="small" variant="text" title="Swap" :disabled="!leftId && !rightId" @click="swap"><v-icon>mdi-swap-horizontal</v-icon></v-btn></v-col>
            <v-col cols="12" md="4">
              <v-autocomplete v-model="rightId" :items="rightOptions" item-title="label" item-value="id" label="Compare with (newer)" density="compact"
                              variant="outlined" hide-details clearable prepend-inner-icon="mdi-alpha-b-circle-outline" />
            </v-col>
            <v-col cols="12" md="3" class="d-flex align-center ga-4 flex-wrap">
              <v-checkbox v-model="sections" value="properties" label="Properties" density="compact" hide-details />
              <v-checkbox v-if="isDdp" v-model="sections" value="contents" label="Contents" density="compact" hide-details />
              <v-checkbox v-model="sections" value="files" :label="isDdp ? 'Uploaded files' : 'Files'" density="compact" hide-details />
              <v-checkbox v-model="sections" value="manifest" label="Manifest XML" density="compact" hide-details />
            </v-col>
          </v-row>
          <v-row dense align="center" class="mt-0">
            <v-col cols="12" md="8" class="d-flex align-center ga-4 flex-wrap">
              <span class="text-caption text-grey font-weight-bold">MODELS INSIDE THE ZIPS</span>
              <v-checkbox v-model="sections" value="cad" label="STEP geometry (CAD Compare)" density="compact" hide-details />
              <v-checkbox v-model="sections" value="mbse" label="MDZIP model graph (MBSE Graph Compare)" density="compact" hide-details />
            </v-col>
            <v-col v-if="sections.includes('cad')" cols="12" md="3">
              <v-select v-model="cadRes" :items="cadResItems" item-title="title" item-value="value" label="CAD sensitivity" density="compact" variant="outlined" hide-details />
            </v-col>
          </v-row>
          <div class="d-flex align-center ga-3 mt-2 flex-wrap">
            <v-btn color="primary" variant="flat" rounded="lg" :loading="loading" :disabled="!canRun" @click="run"><v-icon start>mdi-compare</v-icon>Compare</v-btn>
            <v-switch v-model="onlyDiff" label="Show differences only" density="compact" hide-details color="primary" />
            <v-spacer />
            <v-btn v-if="result" variant="outlined" color="primary" rounded="lg" :loading="exporting" :disabled="modelsBusy" :title="modelsBusy ? 'Wait until the model comparisons finish' : ''" @click="exportPdf"><v-icon start>mdi-file-pdf-box</v-icon>Export PDF</v-btn>
          </div>
          <div class="text-caption text-grey mt-1">Pick two different supplier packages, or two revisions of the same one (same title, different revision). Only the chosen sections go into the report.</div>
          <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mt-2" closable @click:close="error = ''">{{ error }}</v-alert>
        </div>

        <!-- HTML report -->
        <div v-if="result" ref="reportEl" class="report">
          <div class="verdict" :class="overallSame ? 'v-same' : 'v-diff'">
            <v-icon size="22" color="white">{{ overallSame ? 'mdi-check-circle-outline' : 'mdi-alert-circle-outline' }}</v-icon>
            <div>
              <div class="font-weight-bold">{{ modelsBusy ? 'Comparing models…' : overallSame ? 'No differences found in the chosen sections' : 'Differences found' }}</div>
              <div class="text-caption" style="opacity:.92">{{ summaryText }}</div>
            </div>
          </div>

          <div class="pair">
            <div class="pair-box pair-a"><div class="pair-tag">Base</div><b>{{ result.left.name }}</b> · Rev {{ result.left.revision }}<div class="pair-sub">{{ result.left.title }} · {{ result.left.status }}</div></div>
            <v-icon>mdi-arrow-right</v-icon>
            <div class="pair-box pair-b"><div class="pair-tag">Compared</div><b>{{ result.right.name }}</b> · Rev {{ result.right.revision }}<div class="pair-sub">{{ result.right.title }} · {{ result.right.status }}</div></div>
          </div>

          <!-- Properties -->
          <section v-if="has('properties')" class="rsec">
            <h3><v-icon size="18" class="mr-1">mdi-format-list-bulleted</v-icon>Properties</h3>
            <table class="tbl">
              <thead><tr><th style="width:200px">Property</th><th>Base ({{ result.left.name }})</th><th>Compared ({{ result.right.name }})</th><th style="width:90px">Result</th></tr></thead>
              <tbody>
                <tr v-for="r in propRows" :key="r.key" :class="{ 'row-changed': r.changed }">
                  <td class="lbl">{{ r.label }}</td>
                  <td class="val">{{ show(r, r.left) }}</td>
                  <td class="val">{{ show(r, r.right) }}</td>
                  <td><span v-if="r.changed" class="tag tag-mod">Changed</span><span v-else-if="r.info" class="tag tag-info">Info</span><span v-else class="tag tag-same">Same</span></td>
                </tr>
                <tr v-if="!propRows.length"><td colspan="4" class="empty">No property differences.</td></tr>
              </tbody>
            </table>
          </section>

          <!-- Package contents (DDP) -->
          <section v-if="has('contents')" class="rsec">
            <h3><v-icon size="18" class="mr-1">mdi-cube-outline</v-icon>Package contents
              <span class="cnt cnt-add">{{ result.contents.summary.added }} added</span>
              <span class="cnt cnt-rem">{{ result.contents.summary.removed }} removed</span>
              <span class="cnt cnt-mod">{{ result.contents.summary.modified }} modified</span>
              <span class="cnt cnt-same">{{ result.contents.summary.unchanged }} unchanged</span>
            </h3>
            <table class="tbl">
              <thead><tr><th>Name</th><th>Title</th><th style="width:150px">Type</th><th style="width:90px">Base rev</th><th style="width:90px">Compared rev</th><th style="width:100px">Result</th><th>Change</th></tr></thead>
              <tbody>
                <tr v-for="(c, i) in contentRows" :key="i" :class="'row-' + c.status.toLowerCase()">
                  <td class="val">{{ c.name }}</td><td class="val">{{ c.title }}</td><td>{{ c.type }}</td>
                  <td>{{ c.leftRevision ?? '-' }}</td><td>{{ c.rightRevision ?? '-' }}</td>
                  <td><span class="tag" :class="tagClass(c.status)">{{ c.status }}</span></td>
                  <td class="val">{{ c.changes.map(x => `${x.field}: "${x.left}" → "${x.right}"`).join('; ') }}</td>
                </tr>
                <tr v-if="!contentRows.length"><td colspan="7" class="empty">No content differences.</td></tr>
              </tbody>
            </table>
          </section>

          <!-- Files -->
          <section v-if="has('files')" class="rsec">
            <h3><v-icon size="18" class="mr-1">mdi-folder-zip-outline</v-icon>{{ isDdp ? 'Uploaded files' : 'Files in the package ZIP' }}
              <span class="cnt cnt-add">{{ result.files.summary.added }} added</span>
              <span class="cnt cnt-rem">{{ result.files.summary.removed }} removed</span>
              <span class="cnt cnt-mod">{{ result.files.summary.modified }} modified</span>
              <span class="cnt cnt-same">{{ result.files.summary.unchanged }} unchanged</span>
            </h3>
            <div v-if="!isDdp" class="text-caption text-grey mb-1">Base ZIP: {{ result.left.zip?.fileName || 'not found' }} · Compared ZIP: {{ result.right.zip?.fileName || 'not found' }}</div>
            <v-alert v-if="result.files.note" type="warning" variant="tonal" density="compact" class="mb-2">{{ result.files.note }}</v-alert>
            <table class="tbl">
              <thead><tr><th>File</th><th style="width:110px">Status</th><th style="width:130px">Base size</th><th style="width:130px">Compared size</th></tr></thead>
              <tbody>
                <tr v-for="f in fileRows" :key="f.name" :class="'row-' + f.status.toLowerCase()">
                  <td class="val">{{ f.name }}</td>
                  <td><span class="tag" :class="tagClass(f.status)">{{ f.status }}</span></td>
                  <td>{{ size(f.leftSize) }}</td><td>{{ size(f.rightSize) }}</td>
                </tr>
                <tr v-if="!fileRows.length"><td colspan="4" class="empty">No file differences.</td></tr>
              </tbody>
            </table>
          </section>

          <!-- Manifest -->
          <section v-if="has('manifest')" class="rsec">
            <h3><v-icon size="18" class="mr-1">mdi-file-code-outline</v-icon>Manifest XML</h3>
            <v-alert v-if="result.manifest.note" type="warning" variant="tonal" density="compact" class="mb-2">{{ result.manifest.note }}</v-alert>
            <div v-if="!manifestRows.length" class="empty">{{ result.manifest.items.length ? 'No manifest differences.' : 'No manifest XML found at the root of the ZIPs.' }}</div>
            <div v-for="m in manifestRows" :key="m.name" class="mf">
              <div class="mf-h"><b>{{ m.name }}</b><span class="tag ml-2" :class="tagClass(m.status)">{{ m.status }}</span>
                <span class="cnt cnt-add">+{{ m.added }}</span><span class="cnt cnt-rem">-{{ m.removed }}</span>
                <span v-if="m.truncated" class="text-caption text-warning ml-2">large file, shown in part</span></div>
              <div v-if="m.status === 'Unchanged'" class="empty">Identical.</div>
              <div v-else class="diff">
                <template v-for="(ln, i) in m.lines" :key="i">
                  <div v-if="ln.t === '~'" class="dl dl-skip">… {{ ln.n }} unchanged line(s) …</div>
                  <div v-else class="dl" :class="'dl-' + (ln.t === '+' ? 'add' : ln.t === '-' ? 'rem' : 'ctx')">
                    <span class="dn">{{ ln.l || '' }}</span><span class="dn">{{ ln.r || '' }}</span><span class="dm">{{ ln.t === '=' ? ' ' : ln.t }}</span><span class="dt">{{ ln.s }}</span>
                  </div>
                </template>
                <div v-if="m.truncated" class="dl dl-skip">… output limited …</div>
              </div>
            </div>
          </section>

          <!-- STEP / MDZIP models -->
          <section v-if="has('cad') || has('mbse')" class="rsec">
            <h3><v-icon size="18" class="mr-1">mdi-cube-scan</v-icon>STEP and MDZIP models
              <v-progress-circular v-if="modelsBusy" indeterminate size="16" width="2" class="ml-2" />
              <span class="cnt cnt-mod">{{ modelsChanged }} changed</span>
            </h3>
            <v-alert v-if="result.models?.note" type="warning" variant="tonal" density="compact" class="mb-2">{{ result.models.note }}</v-alert>
            <div v-if="!pairs.length" class="empty">{{ result.models?.pairs?.length ? 'No model differences.' : 'No STEP or MDZIP files found in the ZIPs.' }}</div>
            <div v-for="(p, i) in pairs" :key="i" class="mf">
              <div class="mf-h">
                <span class="tag" :class="p.kind === 'CAD' ? 'tag-info' : 'tag-purple'">{{ p.kind === 'CAD' ? 'STEP' : 'MDZIP' }}</span>
                <b class="ml-2">{{ p.leftName || '(none)' }}</b>
                <v-icon size="14" class="mx-1">mdi-arrow-right</v-icon>
                <b>{{ p.rightName || '(none)' }}</b>
                <span v-if="p.match === 'Renamed'" class="text-caption text-grey ml-2">file names differ, paired as the only {{ p.kind === 'CAD' ? 'STEP' : 'MDZIP' }} on each side</span>
                <v-spacer />
                <v-progress-circular v-if="p.state === 'running'" indeterminate size="14" width="2" class="mr-2" />
                <span class="tag" :class="verdictClass(p)">{{ p.state === 'running' ? 'Comparing' : p.state === 'idle' ? 'Waiting' : p.verdict }}</span>
              </div>
              <div v-if="p.state === 'error'" class="pa-2"><v-alert type="error" variant="tonal" density="compact">{{ p.error }}</v-alert></div>
              <div v-else-if="p.verdict === 'Added' || p.verdict === 'Removed'" class="empty">This model exists only in the {{ p.verdict === 'Added' ? 'compared' : 'base' }} package.</div>

              <!-- CAD -->
              <div v-else-if="p.kind === 'CAD' && p.cad" class="pa-2">
                <table class="tbl mb-2">
                  <thead><tr><th>Metric</th><th>Base</th><th>Compared</th><th>Change</th></tr></thead>
                  <tbody><tr v-for="m in p.cad.metrics" :key="m.label"><td class="lbl">{{ m.label }}</td><td>{{ m.old }}</td><td>{{ m.new }}</td><td>{{ m.delta }}</td></tr></tbody>
                </table>
                <div v-if="!p.cad.regions.length" class="empty">No geometric changes at the selected sensitivity.</div>
                <table v-else class="tbl">
                  <thead><tr><th style="width:40px">#</th><th style="width:90px">Type</th><th>Size (X × Y × Z)</th><th>Centre</th><th style="width:110px">Approx. area</th></tr></thead>
                  <tbody><tr v-for="g in p.cad.regions.slice(0, 40)" :key="g.id"><td>{{ g.id }}</td><td><span class="tag" :class="g.type === 'Added' ? 'tag-add' : 'tag-rem'">{{ g.type }}</span></td><td>{{ g.size }}</td><td>{{ g.center }}</td><td>{{ g.area }}</td></tr></tbody>
                </table>
                <div v-if="p.cad.regions.length > 40" class="empty">+ {{ p.cad.regions.length - 40 }} more regions.</div>
                <div class="text-caption text-grey mt-1">Compared on a {{ p.cad.res }}-cell grid (cell size {{ p.cad.cell.toFixed(3) }} model units). Differences smaller than about two cells are ignored.</div>
              </div>

              <!-- MBSE -->
              <div v-else-if="p.kind === 'MBSE' && p.mbse" class="pa-2">
                <div class="mb-2">
                  <span class="cnt cnt-same">Base: {{ p.mbse.leftNodes }} nodes, {{ p.mbse.leftEdges }} relations</span>
                  <span class="cnt cnt-same">Compared: {{ p.mbse.rightNodes }} nodes, {{ p.mbse.rightEdges }} relations</span>
                  <span class="cnt cnt-add">{{ p.mbse.nodesAdded }} nodes added</span>
                  <span class="cnt cnt-rem">{{ p.mbse.nodesRemoved }} removed</span>
                  <span class="cnt cnt-mod">{{ p.mbse.nodesChanged }} changed</span>
                  <span class="cnt cnt-add">{{ p.mbse.edgesAdded }} relations added</span>
                  <span class="cnt cnt-rem">{{ p.mbse.edgesRemoved }} removed</span>
                </div>
                <div v-if="p.mbse.identical" class="empty">The model graphs are identical.</div>
                <template v-else>
                  <table v-if="p.mbse.addedNodes.length || p.mbse.removedNodes.length || p.mbse.changedNodes.length" class="tbl mb-2">
                    <thead><tr><th style="width:90px">Result</th><th style="width:170px">Domain</th><th>Element</th><th>Change</th></tr></thead>
                    <tbody>
                      <tr v-for="n in p.mbse.addedNodes" :key="'a' + n.id" class="row-added"><td><span class="tag tag-add">Added</span></td><td>{{ n.domain }}</td><td>{{ n.name }}</td><td></td></tr>
                      <tr v-for="n in p.mbse.removedNodes" :key="'r' + n.id" class="row-removed"><td><span class="tag tag-rem">Removed</span></td><td>{{ n.domain }}</td><td>{{ n.name }}</td><td></td></tr>
                      <tr v-for="n in p.mbse.changedNodes" :key="'c' + n.id" class="row-modified"><td><span class="tag tag-mod">Changed</span></td><td>{{ n.domain }}</td><td>{{ n.name }}</td><td>{{ n.changes.map(c => `${c.field}: "${c.left}" → "${c.right}"`).join('; ') }}</td></tr>
                    </tbody>
                  </table>
                  <table v-if="p.mbse.addedEdges.length || p.mbse.removedEdges.length" class="tbl">
                    <thead><tr><th style="width:90px">Result</th><th>From</th><th style="width:150px">Relation</th><th>To</th></tr></thead>
                    <tbody>
                      <tr v-for="(e, k) in p.mbse.addedEdges" :key="'ea' + k" class="row-added"><td><span class="tag tag-add">Added</span></td><td>{{ e.source }}</td><td>{{ e.type }}</td><td>{{ e.target }}</td></tr>
                      <tr v-for="(e, k) in p.mbse.removedEdges" :key="'er' + k" class="row-removed"><td><span class="tag tag-rem">Removed</span></td><td>{{ e.source }}</td><td>{{ e.type }}</td><td>{{ e.target }}</td></tr>
                    </tbody>
                  </table>
                  <div v-if="p.mbse.truncated" class="empty">Lists are limited to 1000 rows each.</div>
                </template>
              </div>
            </div>
          </section>
        </div>
        <div v-else-if="!loading" class="empty-state"><v-icon size="48" color="grey-lighten-1">mdi-compare-horizontal</v-icon><div>Choose two packages and press Compare.</div></div>
      </v-card-text>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

// kind: 'sddp' (supplier packages) or 'ddp' (packages); the report and the engines are the same
const props = defineProps({ dialog: Boolean, items: { type: Array, default: () => [] }, baseId: { type: String, default: '' }, kind: { type: String, default: 'sddp' } })
defineEmits(['close'])
const isDdp = computed(() => props.kind === 'ddp')
const apiBase = computed(() => (isDdp.value ? '/packages' : '/supplier-packages'))

const leftId = ref(null)
const rightId = ref(null)
const sections = ref(['properties', 'files', 'manifest'])
const onlyDiff = ref(true)
const result = ref(null)
const loading = ref(false)
const exporting = ref(false)
const error = ref('')
const reportEl = ref(null)

// Same title together, newest revision last, so two revisions of one SDDP sit next to each other
const norm = i => (isDdp.value
  ? { id: i.id || i.Id, name: i.name || i.Name, title: i.Title || i.title, rev: i.revision || i.Revision, status: i.state || i.Status }
  : { id: i.Id || i.id, name: i.Name, title: i.Title, rev: i.Revision, status: i.ImportStatus })
const options = computed(() => props.items.map(norm)
  .sort((a, b) => String(a.title || '').localeCompare(String(b.title || '')) || String(a.rev || '').localeCompare(String(b.rev || '')) || String(a.name || '').localeCompare(String(b.name || '')))
  .map(i => ({ id: i.id, label: `${i.name} · ${i.title || '(no title)'} · Rev ${i.rev || '-'} · ${i.status || ''}`, title: i.title })))
const rightOptions = computed(() => {
  const base = options.value.find(o => o.id === leftId.value)
  const list = options.value.filter(o => o.id !== leftId.value)
  if (!base) return list
  // Packages with the same title as the base first: they are the likely revisions
  return [...list.filter(o => o.title === base.title), ...list.filter(o => o.title !== base.title)]
})
const canRun = computed(() => leftId.value && rightId.value && leftId.value !== rightId.value && sections.value.length)

watch(() => props.dialog, open => {
  if (open) {
    runToken++; modelPairs.value = []
    result.value = null; error.value = ''
    sections.value = isDdp.value ? ['properties', 'contents', 'files', 'manifest'] : ['properties', 'files', 'manifest']
    leftId.value = props.baseId || null
    rightId.value = null
  }
})
function swap () { const t = leftId.value; leftId.value = rightId.value; rightId.value = t; runToken++; result.value = null; modelPairs.value = [] }

let runToken = 0
async function run () {
  const token = ++runToken
  loading.value = true; error.value = ''; result.value = null; modelPairs.value = []
  try {
    const res = await authApi.get(`${apiBase.value}/compare`, { params: { left: leftId.value, right: rightId.value, sections: sections.value.join(',') } })
    if (token !== runToken) return
    result.value = res.data?.data || null
    const list = result.value?.models?.pairs || []
    modelPairs.value = list.map(p => ({ ...p, state: 'idle', verdict: '', error: '', cad: null, mbse: null }))
  } catch (e) {
    error.value = e.response?.data?.error || e.response?.data?.message || e.message
    return
  } finally { loading.value = false }
  runModels(token)
}

/* ── STEP / MDZIP pairs: CAD Compare and MBSE Graph Compare, one pair after the other ── */
const cadRes = ref(128)
const cadResItems = [{ title: 'Coarse (64)', value: 64 }, { title: 'Medium (128)', value: 128 }, { title: 'Fine (256)', value: 256 }]
const modelPairs = ref([])
const modelsBusy = computed(() => modelPairs.value.some(p => p.state === 'idle' || p.state === 'running'))

// SDDP: one file inside the stored ZIP. DDP: an uploaded file, addressed by its file id.
async function fetchEntry (id, entry) {
  const res = isDdp.value
    ? await authApi.get(`/files/raw/${entry}`, { responseType: 'arraybuffer' })
    : await authApi.get(`/supplier-packages/${id}/zip-entry`, { params: { entry }, responseType: 'arraybuffer' })
  return res.data
}

async function runModels (token) {
  for (const p of modelPairs.value) {
    if (token !== runToken) return
    p.state = 'running'
    try {
      if (!p.leftEntry) { p.verdict = 'Added'; p.state = 'done'; continue }
      if (!p.rightEntry) { p.verdict = 'Removed'; p.state = 'done'; continue }
      if (p.identical) { p.verdict = 'Identical'; p.state = 'done'; continue }
      if (p.kind === 'CAD') {
        const [a, b] = await Promise.all([fetchEntry(leftId.value, p.leftEntry), fetchEntry(rightId.value, p.rightEntry)])
        const { toMesh, compareMeshes } = await import('../composables/useCadDiff.js')
        const oldM = await toMesh(new File([a], p.leftName), 'base', cadRes.value)
        const newM = await toMesh(new File([b], p.rightName), 'compared', cadRes.value)
        await new Promise(r => setTimeout(r, 20))
        p.cad = compareMeshes(oldM, newM, cadRes.value)
        p.verdict = p.cad.changed ? 'Changed' : 'Identical'
      } else {
        const res = await authApi.get(`${apiBase.value}/compare/mbse`, {
          params: isDdp.value
            ? { leftFile: p.leftEntry, rightFile: p.rightEntry }
            : { left: leftId.value, right: rightId.value, leftEntry: p.leftEntry, rightEntry: p.rightEntry }
        })
        p.mbse = res.data?.data
        p.verdict = p.mbse.identical ? 'Identical' : 'Changed'
      }
      p.state = 'done'
    } catch (e) {
      p.state = 'error'; p.verdict = 'Error'
      p.error = e.response?.data?.error || e.response?.data?.message || e.message
    }
  }
}

const pairs = computed(() => modelPairs.value.filter(p => !onlyDiff.value || p.state !== 'done' || !['Identical'].includes(p.verdict)))
const modelsChanged = computed(() => modelPairs.value.filter(p => ['Changed', 'Added', 'Removed'].includes(p.verdict)).length)
function verdictClass (p) {
  if (p.state === 'error') return 'tag-rem'
  if (p.state !== 'done') return 'tag-same'
  return { Changed: 'tag-mod', Added: 'tag-add', Removed: 'tag-rem', Identical: 'tag-same' }[p.verdict] || 'tag-same'
}

const has = k => result.value?.sections?.includes(k)
const overallSame = computed(() => !!result.value && result.value.summary.identical && !modelsBusy.value && modelsChanged.value === 0)
const summaryText = computed(() => {
  if (!result.value) return ''
  const s = result.value.summary, t = []
  if (has('properties')) t.push(`${s.propertiesChanged} property change(s)`)
  if (has('contents')) t.push(`${s.contentsChanged} content change(s)`)
  if (has('files')) t.push(`${s.filesChanged} file change(s)`)
  if (has('manifest')) t.push(`${s.manifestsChanged} manifest change(s)`)
  if (has('cad') || has('mbse')) t.push(`${modelsChanged.value} model change(s)`)
  return t.join(' · ')
})
const contentRows = computed(() => (result.value?.contents?.items || []).filter(c => !onlyDiff.value || c.status !== 'Unchanged'))
const propRows = computed(() => (result.value?.properties || []).filter(r => !onlyDiff.value || r.changed))
const fileRows = computed(() => (result.value?.files?.items || []).filter(f => !onlyDiff.value || f.status !== 'Unchanged'))
const manifestRows = computed(() => (result.value?.manifest?.items || []).filter(m => !onlyDiff.value || m.status !== 'Unchanged'))
function show (r, v) { if (!v) return '-'; return r.date ? new Date(v).toLocaleString() : v }
function size (n) { if (n == null) return '-'; if (n < 0) return 'n/a'; if (n < 1024) return n + ' B'; if (n < 1048576) return (n / 1024).toFixed(1) + ' KB'; return (n / 1048576).toFixed(1) + ' MB' }
function tagClass (s) { return { Added: 'tag-add', Removed: 'tag-rem', Modified: 'tag-mod', Unchanged: 'tag-same' }[s] || '' }

/* ── PDF ── */
async function loadLogo () {
  try {
    const img = new Image()
    await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; img.src = '/kplmLogo/kplm-logo.svg' })
    const c = document.createElement('canvas'); c.width = 284; c.height = 65
    c.getContext('2d').drawImage(img, 0, 0, c.width, c.height)
    return c.toDataURL('image/png')
  } catch { return null }
}

async function exportPdf () {
  if (!result.value) return
  exporting.value = true
  try {
    const r = result.value
    const { jsPDF } = await import('jspdf')
    const pdf = new jsPDF({ unit: 'mm', format: 'a4' })
    const W = 210, margin = 12, bottom = 278
    let y = 0
    const program = localStorage.getItem('programName') || ''
    const user = localStorage.getItem('username') || ''
    const header = () => {
      pdf.setFillColor(0, 60, 90); pdf.rect(0, 0, W, 16, 'F')
      pdf.setTextColor(255); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(12)
      pdf.text(isDdp.value ? 'Package (DDP) Compare Report' : 'Supplier Package Compare Report', margin, 10.5)
      pdf.setFont('helvetica', 'normal'); pdf.setFontSize(8)
      pdf.text(program ? 'Program ' + program : '', W - margin, 10.5, { align: 'right' })
      pdf.setTextColor(30); y = 23
    }
    const need = h => { if (y + h > bottom) { pdf.addPage(); header() } }
    const h2 = t => { need(14); pdf.setFont('helvetica', 'bold'); pdf.setFontSize(11); pdf.setTextColor(0, 86, 133); pdf.text(t, margin, y); y += 6; pdf.setTextColor(30) }
    const para = (t, size = 9, color = [30, 30, 30]) => {
      pdf.setFont('helvetica', 'normal'); pdf.setFontSize(size); pdf.setTextColor(...color)
      const l = pdf.splitTextToSize(String(t), W - 2 * margin); need(l.length * 4.4 + 1); pdf.text(l, margin, y); y += l.length * 4.4 + 1; pdf.setTextColor(30)
    }
    const row = (cells, xs, ws, opts = {}) => {
      pdf.setFont('helvetica', opts.bold ? 'bold' : 'normal'); pdf.setFontSize(8.5)
      const wrapped = cells.map((c, i) => pdf.splitTextToSize(String(c ?? ''), ws[i]))
      const lines = Math.max(...wrapped.map(w => w.length))
      need(lines * 4 + 2)
      if (opts.fill) { pdf.setFillColor(...opts.fill); pdf.rect(margin - 1, y - 3.5, W - 2 * margin + 2, lines * 4 + 1.5, 'F') }
      wrapped.forEach((w, i) => {
        if (opts.colors?.[i]) pdf.setTextColor(...opts.colors[i]); else pdf.setTextColor(30)
        pdf.text(w, xs[i], y)
      })
      pdf.setTextColor(30); y += lines * 4 + 1
    }

    header()
    h2('Packages compared')
    para(`Base: ${r.left.name} · Rev ${r.left.revision} · ${r.left.title} · ${r.left.status}`)
    para(`Compared: ${r.right.name} · Rev ${r.right.revision} · ${r.right.title} · ${r.right.status}`)
    para(`Sections: ${r.sections.map(s => ({ properties: 'Properties', files: 'Files', manifest: 'Manifest XML' }[s])).join(', ')}${onlyDiff.value ? ' (differences only)' : ''}`)
    para(`Generated: ${new Date().toLocaleString()}${user ? ' by ' + user : ''}`, 8, [90, 90, 90])
    y += 2
    h2('Result')
    para(overallSame.value ? 'No differences found in the chosen sections.' : 'Differences found: ' + summaryText.value.replace(/ · /g, ', ') + '.', 10)
    y += 2

    if (has('properties')) {
      h2('Properties')
      const xs = [margin, margin + 42, margin + 100, margin + 160], ws = [38, 54, 54, 24]
      row(['Property', 'Base', 'Compared', 'Result'], xs, ws, { bold: true, fill: [230, 236, 242] })
      for (const p of propRows.value) {
        row([p.label, show(p, p.left), show(p, p.right), p.changed ? 'Changed' : p.info ? 'Info' : 'Same'], xs, ws,
          { fill: p.changed ? [255, 243, 224] : null, colors: [null, null, null, p.changed ? [239, 108, 0] : null] })
      }
      if (!propRows.value.length) para('No property differences.')
      y += 3
    }

    if (has('contents')) {
      const s = r.contents.summary
      h2(`Package contents (${s.added} added, ${s.removed} removed, ${s.modified} modified, ${s.unchanged} unchanged)`)
      const xs = [margin, margin + 40, margin + 78, margin + 100, margin + 112, margin + 134], ws = [36, 36, 20, 10, 20, 52]
      row(['Name', 'Title', 'Type', 'Rev', 'Result', 'Change'], xs, ws, { bold: true, fill: [230, 236, 242] })
      const col = { Added: [46, 125, 50], Removed: [198, 40, 40], Modified: [239, 108, 0] }
      for (const c of contentRows.value) {
        row([c.name, c.title, c.type, `${c.leftRevision ?? '-'} > ${c.rightRevision ?? '-'}`, c.status, c.changes.map(x => `${x.field}: ${x.left} -> ${x.right}`).join('; ')], xs, ws, { colors: [null, null, null, null, col[c.status] || null, null] })
      }
      if (!contentRows.value.length) para('No content differences.')
      y += 3
    }

    if (has('files')) {
      const s = r.files.summary
      h2(`${isDdp.value ? 'Uploaded files' : 'Files in the package ZIP'} (${s.added} added, ${s.removed} removed, ${s.modified} modified, ${s.unchanged} unchanged)`)
      if (r.files.note) para(r.files.note, 8, [239, 108, 0])
      const xs = [margin, margin + 112, margin + 140, margin + 168], ws = [108, 26, 26, 26]
      row(['File', 'Status', 'Base size', 'Compared size'], xs, ws, { bold: true, fill: [230, 236, 242] })
      const col = { Added: [46, 125, 50], Removed: [198, 40, 40], Modified: [239, 108, 0] }
      for (const f of fileRows.value) row([f.name, f.status, size(f.leftSize), size(f.rightSize)], xs, ws, { colors: [null, col[f.status] || null, null, null] })
      if (!fileRows.value.length) para('No file differences.')
      y += 3
    }

    if (has('manifest')) {
      h2('Manifest XML')
      if (r.manifest.note) para(r.manifest.note, 8, [239, 108, 0])
      if (!manifestRows.value.length) para(r.manifest.items.length ? 'No manifest differences.' : 'No manifest XML found at the root of the ZIPs.')
      for (const m of manifestRows.value) {
        need(14)
        pdf.setFont('helvetica', 'bold'); pdf.setFontSize(9); pdf.text(`${m.name}  [${m.status}]  +${m.added} / -${m.removed}`, margin, y); y += 5
        if (m.status === 'Unchanged') { para('Identical.', 8); continue }
        pdf.setFont('courier', 'normal'); pdf.setFontSize(7)
        const maxLines = 600
        let shown = 0
        for (const ln of m.lines) {
          if (shown >= maxLines) { para(`… ${m.lines.length - shown} more line(s) not shown in the PDF; see the report on screen …`, 7.5, [120, 120, 120]); break }
          if (ln.t === '~') { need(3.6); pdf.setTextColor(140); pdf.text(`   ... ${ln.n} unchanged line(s) ...`, margin, y); pdf.setTextColor(30); y += 3.4; shown++; continue }
          const text = `${ln.t === '=' ? ' ' : ln.t} ${ln.s}`.replace(/\t/g, '  ')
          const parts = pdf.splitTextToSize(text, W - 2 * margin - 2)
          need(parts.length * 3.4 + 0.5)
          if (ln.t === '+') { pdf.setFillColor(228, 245, 230); pdf.rect(margin - 1, y - 2.7, W - 2 * margin + 2, parts.length * 3.4, 'F') }
          if (ln.t === '-') { pdf.setFillColor(252, 228, 228); pdf.rect(margin - 1, y - 2.7, W - 2 * margin + 2, parts.length * 3.4, 'F') }
          pdf.setTextColor(ln.t === '+' ? 30 : ln.t === '-' ? 150 : 60, ln.t === '+' ? 110 : ln.t === '-' ? 30 : 60, ln.t === '+' ? 40 : ln.t === '-' ? 30 : 60)
          pdf.text(parts, margin, y); pdf.setTextColor(30)
          y += parts.length * 3.4; shown++
        }
        y += 4
      }
    }

    if (has('cad') || has('mbse')) {
      h2('STEP and MDZIP models')
      if (r.models?.note) para(r.models.note, 8, [239, 108, 0])
      if (!pairs.value.length) para(modelPairs.value.length ? 'No model differences.' : 'No STEP or MDZIP files found in the ZIPs.')
      for (const p of pairs.value) {
        need(16)
        pdf.setFont('helvetica', 'bold'); pdf.setFontSize(9.5)
        pdf.text(`${p.kind === 'CAD' ? 'STEP' : 'MDZIP'}: ${p.leftName || '(none)'}  ->  ${p.rightName || '(none)'}   [${p.state === 'error' ? 'Error' : p.verdict || 'Not compared'}]`, margin, y, { maxWidth: W - 2 * margin }); y += 5.5
        if (p.state === 'error') { para(p.error, 8.5, [198, 40, 40]); continue }
        if (p.verdict === 'Added' || p.verdict === 'Removed') { para(`This model exists only in the ${p.verdict === 'Added' ? 'compared' : 'base'} package.`, 8.5); continue }
        if (p.cad) {
          const xs = [margin, margin + 50, margin + 100, margin + 150], ws = [46, 46, 46, 30]
          row(['Metric', 'Base', 'Compared', 'Change'], xs, ws, { bold: true, fill: [230, 236, 242] })
          p.cad.metrics.forEach(m => row([m.label, m.old, m.new, m.delta], xs, ws))
          if (!p.cad.regions.length) para('No geometric changes at the selected sensitivity.', 8.5)
          else {
            y += 1
            const x2 = [margin, margin + 10, margin + 32, margin + 82, margin + 140], w2 = [8, 20, 46, 54, 30]
            row(['#', 'Type', 'Size (X x Y x Z)', 'Centre', 'Approx. area'], x2, w2, { bold: true, fill: [230, 236, 242] })
            for (const g of p.cad.regions.slice(0, 60)) row([g.id, g.type, g.size, g.center, g.area], x2, w2, { colors: [null, g.type === 'Added' ? [46, 125, 50] : [198, 40, 40], null, null, null] })
            if (p.cad.regions.length > 60) para(`... and ${p.cad.regions.length - 60} more region(s).`, 8)
          }
          para(`Compared on a ${p.cad.res}-cell grid (cell size ${p.cad.cell.toFixed(3)} model units). Differences smaller than about two cells are ignored.`, 7.5, [110, 110, 110])
        } else if (p.mbse) {
          const m = p.mbse
          para(`Base: ${m.leftNodes} nodes, ${m.leftEdges} relations. Compared: ${m.rightNodes} nodes, ${m.rightEdges} relations. Nodes: +${m.nodesAdded} / -${m.nodesRemoved} / ~${m.nodesChanged}. Relations: +${m.edgesAdded} / -${m.edgesRemoved}.`, 8.5)
          if (m.identical) { para('The model graphs are identical.', 8.5); continue }
          const xs = [margin, margin + 22, margin + 62, margin + 150], ws = [18, 36, 84, 40]
          const list = [
            ...m.addedNodes.map(n => ['Added', n.domain, n.name, '', [46, 125, 50]]),
            ...m.removedNodes.map(n => ['Removed', n.domain, n.name, '', [198, 40, 40]]),
            ...m.changedNodes.map(n => ['Changed', n.domain, n.name, n.changes.map(c => `${c.field}: ${c.left} -> ${c.right}`).join('; '), [239, 108, 0]])
          ]
          if (list.length) {
            row(['Result', 'Domain', 'Element', 'Change'], xs, ws, { bold: true, fill: [230, 236, 242] })
            for (const l of list.slice(0, 150)) row(l.slice(0, 4), xs, ws, { colors: [l[4], null, null, null] })
            if (list.length > 150) para(`... and ${list.length - 150} more element change(s).`, 8)
          }
          const el = [...m.addedEdges.map(e => ['Added', e.source, e.type, e.target, [46, 125, 50]]), ...m.removedEdges.map(e => ['Removed', e.source, e.type, e.target, [198, 40, 40]])]
          if (el.length) {
            y += 1
            const x3 = [margin, margin + 22, margin + 80, margin + 120], w3 = [18, 54, 36, 62]
            row(['Result', 'From', 'Relation', 'To'], x3, w3, { bold: true, fill: [230, 236, 242] })
            for (const l of el.slice(0, 150)) row(l.slice(0, 4), x3, w3, { colors: [l[4], null, null, null] })
            if (el.length > 150) para(`... and ${el.length - 150} more relation change(s).`, 8)
          }
        }
        y += 3
      }
    }

    const logo = await loadLogo()
    const total = pdf.getNumberOfPages()
    for (let i = 1; i <= total; i++) {
      pdf.setPage(i)
      pdf.setFillColor(0, 60, 90); pdf.rect(0, 285, W, 12, 'F')
      if (logo) { try { pdf.addImage(logo, 'PNG', margin, 287, 26, 6) } catch { /* no logo */ } }
      pdf.setTextColor(255, 255, 255); pdf.setFont('helvetica', 'normal'); pdf.setFontSize(8)
      pdf.text(`© ${new Date().getFullYear()} KPLM Solutions Pvt Ltd. All rights reserved.`, W / 2, 292, { align: 'center' })
      pdf.text(`Page ${i} of ${total}`, W - margin, 292, { align: 'right' })
    }
    pdf.save(`${isDdp.value ? 'DDP' : 'SDDP'}_Compare_${r.left.name}_vs_${r.right.name}.pdf`)
  } catch (e) {
    error.value = 'Could not create the PDF: ' + (e?.message || e)
  } finally { exporting.value = false }
}
</script>

<style scoped>
.cmp-card { background: #f4f6f9; }
.cmp-body { padding: 16px 20px 40px; }
.sel-panel { background: #fff; border: 1px solid #e0e4e8; border-radius: 10px; padding: 14px 16px; margin-bottom: 14px; }
.report { background: #fff; border: 1px solid #e0e4e8; border-radius: 10px; padding: 16px 20px; }
.verdict { display: flex; align-items: center; gap: 12px; color: #fff; padding: 12px 16px; border-radius: 8px; margin-bottom: 14px; }
.v-same { background: linear-gradient(90deg, #2e7d32, #43a047); }
.v-diff { background: linear-gradient(90deg, #e65100, #fb8c00); }
.pair { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.pair-box { flex: 1; min-width: 260px; border-radius: 8px; padding: 8px 12px; font-size: 13px; }
.pair-a { background: #fdecea; border-left: 4px solid #c62828; }
.pair-b { background: #e8f5e9; border-left: 4px solid #2e7d32; }
.pair-tag { font-size: 10px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #777; }
.pair-sub { font-size: 12px; color: #555; }
.rsec { margin-top: 18px; }
.rsec h3 { font-size: 14px; color: #003c5a; border-bottom: 2px solid #005685; padding-bottom: 4px; margin-bottom: 8px; display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.tbl { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.tbl th { background: #e6ecf2; text-align: left; padding: 6px 8px; font-size: 11px; text-transform: uppercase; letter-spacing: .4px; }
.tbl td { border-bottom: 1px solid #edf0f3; padding: 6px 8px; vertical-align: top; }
.lbl { font-weight: 600; color: #444; }
.val { word-break: break-word; }
.row-changed td, .row-modified td { background: #fff7e6; }
.row-added td { background: #eaf6ec; }
.row-removed td { background: #fdeeee; }
.tag { display: inline-block; font-size: 10.5px; font-weight: 700; padding: 1px 8px; border-radius: 10px; color: #fff; }
.tag-add { background: #2e7d32; } .tag-rem { background: #c62828; } .tag-mod { background: #ef6c00; } .tag-same { background: #90a4ae; } .tag-info { background: #5c8db8; } .tag-purple { background: #7e57c2; }
.cnt { font-size: 11px; font-weight: 600; padding: 1px 8px; border-radius: 10px; margin-left: 4px; }
.cnt-add { background: #e0f2e1; color: #2e7d32; } .cnt-rem { background: #fde3e3; color: #c62828; } .cnt-mod { background: #ffeccc; color: #c25a00; } .cnt-same { background: #eceff1; color: #607d8b; }
.empty { color: #8a94a3; font-size: 12.5px; padding: 8px; }
.empty-state { text-align: center; color: #8a94a3; padding: 60px 0; display: flex; flex-direction: column; align-items: center; gap: 8px; }
.mf { margin: 10px 0 16px; border: 1px solid #e0e4e8; border-radius: 8px; overflow: hidden; }
.mf-h { background: #f0f3f7; padding: 6px 10px; font-size: 12.5px; display: flex; align-items: center; flex-wrap: wrap; }
.diff { font-family: Consolas, 'Courier New', monospace; font-size: 11.5px; overflow-x: auto; background: #fff; }
.dl { display: flex; white-space: pre; min-width: max-content; }
.dn { width: 42px; text-align: right; padding-right: 6px; color: #9aa5b1; user-select: none; flex-shrink: 0; }
.dm { width: 16px; text-align: center; flex-shrink: 0; font-weight: 700; }
.dt { padding-right: 12px; }
.dl-add { background: #e6f6e8; } .dl-add .dm { color: #2e7d32; }
.dl-rem { background: #fdeaea; } .dl-rem .dm { color: #c62828; }
.dl-ctx { color: #555; }
.dl-skip { background: #f4f6f9; color: #8a94a3; padding: 2px 10px; font-style: italic; }
</style>
