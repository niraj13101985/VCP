<template>
  <div class="gen-root">
    <!-- Toolbar -->
    <div class="gen-toolbar d-flex align-center px-4">
      <v-icon color="white" size="22" class="mr-2">mdi-file-export-outline</v-icon>
      <span class="text-white text-body-1 font-weight-bold">Generate 3DXML / STEP Export</span>
      <v-spacer />
    </div>

    <!-- Content -->
    <div class="gen-content">
      <v-card rounded="lg" elevation="1" class="gen-card">
        <!-- Scrollable form area -->
        <div class="gen-form-scroll">
          <div class="pa-5">
            <v-form ref="formRef">

          <!-- Options -->
          <div class="form-section mb-4">
            <div class="section-label"><strong>Options</strong> <span class="req">*</span></div>
            <div class="ml-8 mt-1">
              <label class="radio-lbl"><input type="radio" v-model="form.mode" value="On Demand" /> On Demand</label>
            </div>
          </div>

          <div v-if="form.mode === 'On Demand'">

            <!-- Select Organization -->
            <div class="form-section mb-4">
              <div class="section-label"><strong>Select Organization</strong> <span class="req">*</span></div>
              <select v-model="form.organization" class="form-select ml-8 mt-1">
                <option value="">-- Select --</option>
                <option v-for="org in organizations" :key="org" :value="org">{{ org }}</option>
              </select>
            </div>

            <!-- Export Options -->
            <div class="form-section mb-4">
              <div class="section-label"><strong>Export Options</strong> <span class="req">*</span></div>
              <div class="ml-8 mt-1 d-flex flex-column ga-1">
                <label class="radio-lbl"><input type="radio" v-model="form.exportType" value="Create3DXMLAttribute" @change="onExportTypeChange" /> Create 3DXML</label>
                <label class="radio-lbl"><input type="radio" v-model="form.exportType" value="CreateSTEPXMLAttribute" @change="onExportTypeChange" /> Create STEPXML</label>
                <label class="radio-lbl"><input type="radio" v-model="form.exportType" value="CreateSTEPAttribute" @change="onExportTypeChange" /> Create STEP</label>
              </div>
            </div>

            <!-- Select Product Types (only for 3DXML) -->
            <div v-if="form.exportType === 'Create3DXMLAttribute'" class="form-section mb-4">
              <div class="section-label"><strong>Select Product Types</strong> <span class="req">*</span></div>
              <select v-model="form.productType" class="form-select ml-8 mt-1" @change="onProductTypeChange">
                <option value="">-- Select --</option>
                <option v-for="pt in productTypes" :key="pt" :value="pt">{{ pt }}</option>
              </select>
            </div>

            <!-- Select Products / Requirements -->
            <div class="form-section mb-4">
              <div class="section-label"><strong>Select Products / Requirements</strong> <span class="req">*</span></div>
              <div class="d-flex align-center ga-2 ml-8 mt-1">
                <input v-model="searchQuery" type="text" class="form-input" placeholder="Search by name..." @keyup.enter="searchProducts" />
                <v-btn color="primary" size="small" variant="flat" :loading="searching" @click="searchProducts">Search</v-btn>
              </div>

              <!-- Selected product display -->
              <div v-if="selectedProduct" class="selected-product ml-8 mt-2">
                <span class="font-weight-bold">{{ selectedProduct.name }}</span> · {{ selectedProduct.title }} · Rev {{ selectedProduct.revision }} · {{ selectedProduct.type }}
                <v-btn icon size="x-small" variant="text" color="error" class="ml-2" @click="clearSelection"><v-icon size="14">mdi-close</v-icon></v-btn>
              </div>

              <!-- Search results table -->
              <div v-if="searchResults.length && !selectedProduct" class="search-results ml-8 mt-2">
                <table class="results-table">
                  <thead><tr><th>Name</th><th>Title</th><th>Revision</th><th>Type</th><th>Owner</th><th></th></tr></thead>
                  <tbody>
                    <tr v-for="r in searchResults" :key="r.id" @click="selectProduct(r)">
                      <td>{{ r.name }}</td><td>{{ r.title }}</td><td>{{ r.revision }}</td><td>{{ r.type }}</td><td>{{ r.owner }}</td>
                      <td><v-icon size="small" color="success">mdi-plus-circle</v-icon></td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-if="searchError" class="text-error text-caption ml-8 mt-1">{{ searchError }}</div>

              <!-- 3DX access warning -->
              <v-alert v-if="!has3DXAccess" type="info" variant="tonal" density="compact" class="ml-8 mt-2" rounded="lg">
                3DX session required. Please login with 3DX credentials.
              </v-alert>
            </div>

            <!-- Selected Product Exchanged Status (only for 3DXML) -->
            <div v-if="form.exportType === 'Create3DXMLAttribute'" class="form-section mb-4">
              <div class="section-label"><strong>Selected Product Exchanged Status</strong></div>
              <div class="d-flex ga-4 flex-wrap ml-8 mt-1">
                <label class="cb-lbl"><input type="checkbox" v-model="form.delegateAll" :disabled="delegateAllDisabled" @change="onDelegateAllChange" /> Delegate All</label>
                <label class="cb-lbl"><input type="checkbox" v-model="form.waiveAll" :disabled="waiveAllDisabled" @change="onWaiveAllChange" /> Waive All</label>
                <label class="cb-lbl"><input type="checkbox" v-model="form.excludeAll" :disabled="excludeAllDisabled" @change="onExcludeAllChange" /> Exclude All</label>
                <label class="cb-lbl"><input type="checkbox" v-model="form.configuredProduct" :disabled="form.productType === 'Requirements'" /> Include Configured Product</label>
              </div>
            </div>

            <!-- Exchanged Part Tree Table -->
            <div v-if="form.exportType === 'Create3DXMLAttribute' && (exchangedParts.length || exchangedLoading)" class="ml-8 mb-4">
              <v-progress-linear v-if="exchangedLoading" indeterminate color="primary" class="mb-2" />
              <div v-if="exchangedParts.length" class="elevation-1" style="max-height:350px;overflow:auto;border-radius:8px">
                <table class="exchanged-table">
                  <thead>
                    <tr><th rowspan="2">Level</th><th rowspan="2">Title</th><th rowspan="2">Name</th><th rowspan="2">Exchanged Status</th><th colspan="3" class="group-header">Reference</th><th colspan="3" class="group-header">Instance</th></tr>
                    <tr><th>Delegate</th><th>Waive</th><th>Exclude</th><th>Delegate</th><th>Waive</th><th>Exclude</th></tr>
                  </thead>
                  <tbody>
                    <tr v-for="(part, idx) in exchangedParts" :key="idx">
                      <td>{{ part.level }}</td><td style="text-align:left">{{ part.tree }}</td><td style="text-align:left">{{ part.name }}</td>
                      <td><span :style="{ color: statusColor(part.exchangedStatus), fontWeight: 600 }">{{ part.exchangedStatus }}</span></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refDelegate" :disabled="!!part._locked?.refDelegate" @change="onCellCheck(idx,'refDelegate',$event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refWaive" :disabled="!!part._locked?.refWaive" @change="onCellCheck(idx,'refWaive',$event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refExclude" :disabled="!!part._locked?.refExclude" @change="onCellCheck(idx,'refExclude',$event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instDelegate" :disabled="!part.hasConnection||!!part._locked?.instDelegate" @change="onCellCheck(idx,'instDelegate',$event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instWaive" :disabled="!part.hasConnection||!!part._locked?.instWaive" @change="onCellCheck(idx,'instWaive',$event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instExclude" :disabled="!part.hasConnection||!!part._locked?.instExclude" @change="onCellCheck(idx,'instExclude',$event)" /></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

          </div><!-- end On Demand -->
        </v-form>

        <!-- Submit footer — sticky at bottom -->
        </div>
        </div><!-- end scroll -->
        <div class="gen-footer">
          <v-spacer />
          <v-btn color="primary" variant="flat" size="large" rounded="lg" :loading="submitting" :disabled="!selectedProduct || !form.exportType" @click="submit">
            <v-icon start>mdi-file-export</v-icon>Generate Export
          </v-btn>
        </div>
      </v-card>

      <!-- API Response Dialog -->
      <v-dialog v-model="showResponseDialog" max-width="480" persistent>
        <v-card rounded="xl" class="text-center pa-6" :style="{ border: '3px solid ' + (lastResult?.success ? '#4CAF50' : '#f44336') }">
          <!-- Icon -->
          <div class="d-flex justify-center mb-4">
            <div :style="{
              width: '80px', height: '80px', borderRadius: '50%',
              border: '3px solid ' + (lastResult?.success ? '#4CAF50' : '#f44336'),
              display: 'flex', alignItems: 'center', justifyContent: 'center'
            }">
              <v-icon :color="lastResult?.success ? 'success' : 'error'" size="44">
                {{ lastResult?.success ? 'mdi-check' : 'mdi-close' }}
              </v-icon>
            </div>
          </div>

          <!-- Message -->
          <div class="text-body-1 text-grey-darken-2 mb-4 px-4" style="line-height:1.6">
            {{ lastResult?.message }}
          </div>

          <!-- Response details (sysadmin only) -->
          <div v-if="lastResult?.response && isSysAdmin" class="mb-4">
            <v-btn variant="text" size="small" color="grey" @click="showResponseDetail = !showResponseDetail">
              {{ showResponseDetail ? 'Hide Details' : 'Show Details' }}
              <v-icon end size="14">{{ showResponseDetail ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon>
            </v-btn>
            <div v-if="showResponseDetail" class="response-box mt-2 text-left mx-4">
              <pre v-if="typeof lastResult.response === 'object'">{{ JSON.stringify(lastResult.response, null, 2) }}</pre>
              <pre v-else>{{ lastResult.response }}</pre>
            </div>
          </div>

          <!-- Ok button -->
          <v-btn
            :color="lastResult?.success ? 'success' : 'error'"
            variant="flat"
            size="large"
            rounded="lg"
            min-width="120"
            @click="showResponseDialog = false"
          >Ok</v-btn>
        </v-card>
      </v-dialog>

      <!-- Server Config (sysadmin only) -->
      <v-card v-if="serverConfig && isSysAdmin" rounded="lg" elevation="1" class="pa-5 mt-4">
        <div class="text-subtitle-1 font-weight-bold mb-3 d-flex align-center">
          <v-icon color="primary" class="mr-2" size="20">mdi-server</v-icon>3DX Server Configuration
          <v-spacer />
          <v-btn size="x-small" variant="text" @click="showConfig = !showConfig">{{ showConfig ? 'Hide' : 'Show' }}</v-btn>
        </div>
        <div v-if="showConfig" class="response-box">
          <pre>{{ JSON.stringify(serverConfig, null, 2) }}</pre>
        </div>
      </v-card>

    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

// Opened from Package Details > Contents: the part and the 3DX env it came from.
// Every 3DX call does a fresh auth as the logged-in user on that env, then logs out.
const props = defineProps({
  serverName: { type: String, required: true },
  // { username, password } typed by the user on the Connecting card; kept in memory only while this dialog is open
  credentials: { type: Object, default: null },
  initialPart: { type: Object, default: null },
  // DDP the generated 3DXML/STEP is checked back into (NAF calls /files/checkin/{packageId})
  packageId: { type: String, default: '' },
  // Server config already loaded by the progress card, so the page does not sign in to 3DX a second time
  preloadedConfig: { type: [Object, String], default: null }
})

// Read-only JBDTA GET on the part's env
// The user's 3DX credentials (typed on the Connecting card) go with every 3DX call of this dialog
const credBody = () => (props.credentials ? { username: props.credentials.username, password: props.credentials.password } : {})

async function jbdtaGet (path, queryParams = {}) {
  const res = await authApi.post('/plm/jbdta-get', { serverName: props.serverName, path, queryParams, ...credBody() })
  return res.data
}

// Read-only 3DX modeler GET (search / EBOM structure) on the part's env.
// Returns an axios-like { data } so the existing parsing code stays unchanged.
async function plmGet (path, queryParams = {}) {
  const res = await authApi.post('/plm/search', { serverName: props.serverName, path, queryParams, ...credBody() })
  return { data: res.data }
}

const formRef = ref(null)
const searchResults = ref([])
const selectedProduct = ref(null)
const searching = ref(false)
const searchError = ref('')
const searchQuery = ref('')
const submitting = ref(false)
const lastResult = ref(null)
const showResponseDialog = ref(false)
const showResponseDetail = ref(false)
const showConfig = ref(false)
const exportHistory = ref([])
const exchangedParts = ref([])
const exchangedLoading = ref(false)
const delegateAllDisabled = ref(false)
const waiveAllDisabled = ref(false)
const excludeAllDisabled = ref(false)

const form = reactive({
  mode: 'On Demand', organization: '', exportType: '', productType: '',
  delegateAll: false, waiveAll: false, excludeAll: false, configuredProduct: false
})

// Server config loaded on mount
const serverConfig = ref(null)

onMounted(async () => {
  if (props.initialPart) selectedProduct.value = { ...props.initialPart }
  if (props.preloadedConfig && typeof props.preloadedConfig === 'object') {
    serverConfig.value = props.preloadedConfig
    return
  }
  try {
    serverConfig.value = await jbdtaGet('/resources/boejbdtaservices/digitalDataPackageExtractor/getAutomationFrameworkConfigServerProperties')
  } catch (e) {
    console.warn('[generate] Failed to load server config:', e.response?.data?.error || e.message)
  }
})

const organizations = ['BOEING', 'KHI', 'MHI', 'SBR', 'JAXA']
const productTypes = ['Physical Products', 'Requirement Specification', 'Requirement', 'General Library', 'Manufacturing Item - MBOM', 'Manufacturing Item Work Paln - MBOM-WP']
const historyHeaders = [
  { title: 'Product', key: 'product' }, { title: 'Format', key: 'format' },
  { title: 'Status', key: 'status' }, { title: 'Time', key: 'time' }
]

const typeFilterMap = {
  'Physical Products': 'VPMReference',
  'Requirement Specification': 'Requirement Specification',
  'Requirement': 'Requirement',
  'General Library': 'General Library',
  'Manufacturing Item - MBOM':'CreateAssembly',
  'Manufacturing Item Work Paln - MBOM-WP':'DELLmiWorkPlanSystemReference'
}

const has3DXAccess = computed(() => !!props.serverName)
const isSysAdmin = computed(() => localStorage.getItem('userRole') === 'sysadmin')

function statusColor (s) {
  return { Delegated: '#611CF7', Waived: '#26C039', 'Exchanged/Local': '#CE1CF7' }[s] || '#333'
}

// Keep the package content part selected when options change
function resetToInitialPart () {
  searchResults.value = []; exchangedParts.value = []
  selectedProduct.value = props.initialPart ? { ...props.initialPart } : null
  if (selectedProduct.value && form.exportType === 'Create3DXMLAttribute' && selectedProduct.value.id) {
    loadExchangedStatus(selectedProduct.value.id)
  }
}

function onExportTypeChange () {
  form.delegateAll = false; form.waiveAll = false; form.excludeAll = false
  if (form.exportType !== 'Create3DXMLAttribute') form.productType = ''
  resetToInitialPart()
}

function onProductTypeChange () { resetToInitialPart() }
function clearSelection () { selectedProduct.value = null; exchangedParts.value = [] }

function selectProduct (item) {
  selectedProduct.value = item; searchResults.value = []
  if (form.exportType === 'Create3DXMLAttribute' && item.id) loadExchangedStatus(item.id)
}

// ── Mutual exclusion helper ──
function clearConflicting (part, action) {
  if (action === 'delegate' || action === 'waive') { part.refExclude = false; if (part.hasConnection) part.instExclude = false }
  if (action === 'exclude') { part.refDelegate = false; part.refWaive = false; if (part.hasConnection) { part.instDelegate = false; part.instWaive = false } }
}

function onCellCheck (idx, field, evt) {
  const part = exchangedParts.value[idx]; const checked = evt.target.checked
  if (!checked && part._locked?.[field]) { evt.target.checked = true; return }
  part[field] = checked
  const action = field.includes('Delegate') ? 'delegate' : field.includes('Waive') ? 'waive' : 'exclude'
  if (checked) {
    if (field.startsWith('inst')) { const rf = 'ref' + field.charAt(4).toUpperCase() + field.slice(5); part[rf] = true }
    clearConflicting(part, action)
    if (part.level === '0') {
      exchangedParts.value.forEach((p, i) => { if (i === idx) return
        if (action === 'delegate') { p.refDelegate = true; if (p.hasConnection) p.instDelegate = true; clearConflicting(p, 'delegate') }
        else if (action === 'waive') { p.refWaive = true; if (p.hasConnection) p.instWaive = true; clearConflicting(p, 'waive') }
        else { p.refExclude = true; if (p.hasConnection) p.instExclude = true; clearConflicting(p, 'exclude') }
      })
      if (action === 'delegate') { form.delegateAll = true; delegateAllDisabled.value = true }
      if (action === 'waive') { form.waiveAll = true; waiveAllDisabled.value = true }
      if (action === 'exclude') { form.excludeAll = true; excludeAllDisabled.value = true }
    }
  } else {
    if (part.level === '0') {
      exchangedParts.value.forEach((p, i) => { if (i === idx) return
        if (action === 'delegate') { p.refDelegate = false; p.instDelegate = false }
        else if (action === 'waive') { p.refWaive = false; p.instWaive = false }
        else { p.refExclude = false; p.instExclude = false }
      })
      if (action === 'delegate') { form.delegateAll = false; delegateAllDisabled.value = false }
      if (action === 'waive') { form.waiveAll = false; waiveAllDisabled.value = false }
      if (action === 'exclude') { form.excludeAll = false; excludeAllDisabled.value = false }
    }
  }
}

function onDelegateAllChange () { exchangedParts.value.forEach(p => { if (p._locked?.refDelegate && !form.delegateAll) return; p.refDelegate = form.delegateAll; if (p.hasConnection) p.instDelegate = form.delegateAll; if (form.delegateAll) clearConflicting(p, 'delegate') }) }
function onWaiveAllChange () { exchangedParts.value.forEach(p => { if (p._locked?.refWaive && !form.waiveAll) return; p.refWaive = form.waiveAll; if (p.hasConnection) p.instWaive = form.waiveAll; if (form.waiveAll) clearConflicting(p, 'waive') }) }
function onExcludeAllChange () { exchangedParts.value.forEach(p => { if (p._locked?.refExclude && !form.excludeAll) return; p.refExclude = form.excludeAll; if (p.hasConnection) p.instExclude = form.excludeAll; if (form.excludeAll) clearConflicting(p, 'exclude') }) }

// ── Load exchanged parts status ──
async function loadExchangedStatus (ids) {
  exchangedLoading.value = true; exchangedParts.value = []
  form.delegateAll = false; form.waiveAll = false; form.excludeAll = false
  delegateAllDisabled.value = false; waiveAllDisabled.value = false; excludeAllDisabled.value = false
  try {
    console.log('[generate] Loading exchanged status for id:', ids)
    
    // Try the Boeing custom API first
    let data = []
    try {
      const res = { data: await jbdtaGet('/resources/boejbdtaservices/digitalDataPackageExtractor/getExchangedPartsStatusWithIds', { id: ids }) }
      console.log('[generate] Exchanged status response:', res.data)
      const rawData = res.data?.data || res.data?.results || res.data
      data = Array.isArray(rawData) ? rawData : (rawData && typeof rawData === 'object' ? [rawData] : [])
    } catch (e1) {
      console.warn('[generate] Boeing API not available, trying EBOM expand:', e1.message)
      
      // Fallback: use standard 3DX navigate/expand APIs for EBOM structure
      try {
        // Try 1: Navigate endpoint (most reliable for getting EBOM children)
        let children = []
        
        // Approach A: dseng:EngItem/{id}/dseng:EngItem (direct child references)
        try {
          const res2 = await plmGet(`/resources/v1/modeler/dseng/dseng:EngItem/${ids}/dseng:EngItem`, { '$mask': 'dskern:Mask.Default', '$top': '100' })
          children = res2.data?.member || res2.data?.data || []
          console.log('[generate] EngItem children (approach A):', children.length)
        } catch (ea) { console.warn('[generate] Approach A failed:', ea.message) }

        // Approach B: If A returned 0, try expand with relationships
        if (children.length === 0) {
          try {
            const res3 = await plmGet(`/resources/v1/modeler/dseng/dseng:EngItem/${ids}/expand`, { '$mask': 'dskern:Mask.Default', '$top': '100', '$depth': '1' })
            children = res3.data?.member || res3.data?.data || res3.data?.children || []
            console.log('[generate] EngItem expand (approach B):', children.length)
          } catch (eb) { console.warn('[generate] Approach B failed:', eb.message) }
        }
        
        // Approach C: If still 0, try dscfg navigate
        if (children.length === 0) {
          try {
            const res4 = await plmGet(`/resources/v1/modeler/dseng/dseng:EngItem/${ids}/dscfg:Filterable/navigate`, { '$mask': 'dskern:Mask.Default', '$top': '100' })
            children = res4.data?.member || res4.data?.data || []
            console.log('[generate] dscfg navigate (approach C):', children.length)
          } catch (ec) { console.warn('[generate] Approach C failed:', ec.message) }
        }
        
        console.log('[generate] Total children found:', children.length, children.length > 0 ? children[0] : 'none')
        
        const sp = selectedProduct.value
        data = [
          { level: '0', name: sp?.name || '', 'attribute[PLMEntity.V_Name]': sp?.title || sp?.name || '', physicalid: ids, 'attribute[RepoPrivilege]': '', 'id[connection]': '' },
          ...children.map((m, idx) => {
            const attrs = m.dataelements || m.attributes || {}
            return {
              level: String(idx + 1), name: m.name || attrs.name || attrs.PLM_ExternalID || '',
              'attribute[PLMEntity.V_Name]': attrs['V_Name'] || attrs.title || attrs['PLMEntity.V_Name'] || m.name || '',
              physicalid: m.id || m.physicalid || attrs.physicalid || '',
              'attribute[RepoPrivilege]': '', 'id[connection]': m.relationId || m.connectionId || attrs.connectionId || '',
              'to[VPMInstance].from.attribute[RepoPrivilege]': ''
            }
          })
        ]
      } catch (e2) {
        console.warn('[generate] EBOM expand also failed:', e2.message)
        // Last resort: show just the selected product as level 0
        const sp = selectedProduct.value
        data = [{ level: '0', name: sp?.name || '', 'attribute[PLMEntity.V_Name]': sp?.name || '', physicalid: ids, RepoPrivilege: '', 'id[connection]': '' }]
      }
    }
    const isRequirements = form.productType === 'Requirements'
    let isLevelZeroDelegated = 'N', isLevelZeroWaived = 'N'

    exchangedParts.value = (Array.isArray(data) ? data : []).map(d => {
      const rp = d['RepoPrivilege'] || d['attribute[RepoPrivilege]'] || ''
      const instRp = d['to[VPMInstance].from.attribute[RepoPrivilege]'] || ''
      const level = d.level || ''; const hasConnection = !!(d['id[connection]'] && d['id[connection]'] !== '')
      const tree = d['attribute[PLMEntity.V_Name]'] || d['attribute[Title]'] || d.tree || d.Title || ''
      let exchangedStatus = '', refDelegate = false, instDelegate = false, refWaive = false, instWaive = false, refExclude = false, instExclude = false
      const _locked = {}
      if (level === '0') {
        if (rp === '2') { isLevelZeroDelegated = 'Y'; exchangedStatus = 'Delegated'; refDelegate = true; _locked.refDelegate = true; _locked.refWaive = true; delegateAllDisabled.value = true; form.delegateAll = true; waiveAllDisabled.value = true }
        else if (rp === '1') { isLevelZeroWaived = 'Y'; exchangedStatus = 'Waived'; refWaive = true; _locked.refWaive = true; _locked.refDelegate = true; waiveAllDisabled.value = true; form.waiveAll = true; delegateAllDisabled.value = true }
        else if (rp === '0') { exchangedStatus = 'Exchanged/Local'; waiveAllDisabled.value = true; _locked.refWaive = true }
      } else {
        if (isLevelZeroDelegated === 'Y') { exchangedStatus = 'Delegated'; refDelegate = true; _locked.refDelegate = true; _locked.refWaive = true; _locked.instWaive = true; if (hasConnection) { instDelegate = true; _locked.instDelegate = true } }
        else if (isLevelZeroWaived === 'Y') { exchangedStatus = 'Waived'; refWaive = true; _locked.refWaive = true; _locked.refDelegate = true; _locked.instDelegate = true; if (hasConnection) { instWaive = true; _locked.instWaive = true } }
        else if (rp === '2') { exchangedStatus = 'Delegated'; refDelegate = true; _locked.refDelegate = true; _locked.refWaive = true; _locked.instWaive = true; if (hasConnection && instRp === '2') { instDelegate = true; _locked.instDelegate = true } }
        else if (rp === '1') { exchangedStatus = 'Waived'; refWaive = true; _locked.refWaive = true; _locked.refDelegate = true; _locked.instDelegate = true; if (hasConnection && instRp === '1') { instWaive = true; _locked.instWaive = true } }
        else if (rp === '0') { exchangedStatus = 'Exchanged/Local'; _locked.refWaive = true; _locked.instWaive = true }
      }
      if (isRequirements) { delegateAllDisabled.value = true; waiveAllDisabled.value = true; excludeAllDisabled.value = true }
      return { level, tree, name: d.name || '', exchangedStatus, refDelegate, refWaive, refExclude, instDelegate, instWaive, instExclude, hasConnection, _locked, physicalid: d.physicalid || d.id || '', connectionId: d['id[connection]'] || '' }
    })
  } catch (e) {
    console.error('[generate] getExchangedPartsStatusWithIds failed:', e.response?.data || e.message)
    searchError.value = 'Failed to load exchanged status: ' + (e.response?.data?.message || e.response?.data?.error || e.message)
  }
  finally { exchangedLoading.value = false }
}

// ── Search products ──
async function searchProducts () {
  if (!form.organization) { searchError.value = 'Please select Organization.'; return }
  if (!form.exportType) { searchError.value = 'Please select Export Options.'; return }
  if (form.exportType === 'Create3DXMLAttribute' && !form.productType) { searchError.value = 'Please select Product Types.'; return }
  if (!has3DXAccess.value) { searchError.value = '3DX session required.'; return }

  searching.value = true; searchError.value = ''; searchResults.value = []; selectedProduct.value = null; exchangedParts.value = []

  let searchType = form.exportType === 'Create3DXMLAttribute' && form.productType ? (typeFilterMap[form.productType] || 'VPMReference') : 'VPMReference'
  const org = form.organization.toUpperCase()
  let searchStr = searchQuery.value?.trim() || '*'
  if (!['BOEING', 'THE_BOEING_COMPANY'].includes(org)) {
    searchStr = searchStr === '*' ? `* AND organization==${form.organization}` : `(${searchStr}) AND organization==${form.organization}`
  }

  let apiPath = '/resources/v1/modeler/dseng/dseng:EngItem/search'
  let queryParamsVal = { '$searchStr': searchStr, '$mask': 'dskern:Mask.Default', '$top': '1000' }

  // Adjust API path and mask based on search type
  if (searchType === 'Requirement') {
    // Requirements use the same EngItem search but filter by type
    apiPath = '/resources/v1/modeler/dsreq/dsreq:Requirement/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsreq:RequirementBaseMask', '$top': '1000' }
  } else if (searchType === 'Requirement Specification') {
    // Requirements use the same EngItem search but filter by type
    apiPath = '/resources/v1/modeler/dsreq/dsreq:RequirementSpecification/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsreq:RequirementSpecificationBaseMask', '$top': '1000' }
  } else if (searchType === 'General Library') {
    apiPath = '/resources/v1/modeler/dslib/dslib:Library/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dslib:SimpleMask', '$top': '1000' }
  } else if (searchType === 'CreateAssembly') {
    apiPath = '/resources/v1/modeler/dsmfg/dsmfg:MfgItem/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsmfg:MfgItemMask.Default', '$top': '1000' }
  } else if (searchType === 'DELLmiWorkPlanSystemReference') {
    apiPath = '/resources/v1/modeler/dsprcs/dsprcs:MfgProcess/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsprcs:MfgProcessMask.Default', '$top': '1000' }
  }  
  

  try {
    const res = await plmGet(apiPath, queryParamsVal)
    const data = res.data?.member || res.data?.data || (Array.isArray(res.data) ? res.data : [])
    const types = searchType.split(',').map(t => t.trim())
    searchResults.value = data.filter(item => types.some(ty => (item.type || '').includes(ty))).map(item => {
      const attrs = item.dataelements || item.attributes || {}
      return { id: item.id || item.physicalid || attrs.physicalid || '', name: item.name || attrs.name || '', title: attrs['V_Name'] || attrs.title || item.title || '', revision: item.revision || attrs.revision || '', type: item.type || attrs.type || '', owner: item.owner || attrs.owner || '' }
    })
    if (!searchResults.value.length) searchError.value = 'No products found.'
  } catch (e) { searchError.value = 'Search failed: ' + (e.response?.data?.message || e.message) }
  finally { searching.value = false }
}

// ── Submit ──
async function submit () {
  if (!selectedProduct.value) { searchError.value = 'Please select a product.'; return }
  if (form.exportType === 'Create3DXMLAttribute' && exchangedParts.value.length) {
    let vDY = '', vWY = '', vEY = '', vDN = '', vWN = '', vEN = ''
    exchangedParts.value.forEach(p => { if (p.refDelegate) vDY += p.physicalid + '|'; if (p.instDelegate && p.connectionId) vDN += p.connectionId + '|'; if (p.refWaive) vWY += p.physicalid + '|'; if (p.instWaive && p.connectionId) vWN += p.connectionId + '|'; if (p.refExclude) vEY += p.physicalid + '|'; if (p.instExclude && p.connectionId) vEN += p.connectionId + '|' })
    if ((vDY + vWY + vEY + vDN + vWN + vEN) === '' && exchangedParts.value.length) { searchError.value = 'Please select Delegate, Waive or Exclude for the parts.'; return }
  }

  submitting.value = true; lastResult.value = null
  const p = selectedProduct.value; const formatLabel = { Create3DXMLAttribute: '3DXML', CreateSTEPXMLAttribute: 'STEP XML', CreateSTEPAttribute: 'STEP' }[form.exportType] || form.exportType

  let fileContentsInfo = 'Item Number\tMajor Revision\tItem Type\tDelegate\tWaive\tExclude\n' + p.name + '\t' + p.revision + '\t' + p.type
  let vDY = '', vWY = '', vEY = '', vDN = '', vWN = '', vEN = ''
  exchangedParts.value.forEach(pt => { if (pt.refDelegate) vDY += pt.physicalid + '|'; if (pt.instDelegate && pt.connectionId) vDN += pt.connectionId + '|'; if (pt.refWaive) vWY += pt.physicalid + '|'; if (pt.instWaive && pt.connectionId) vWN += pt.connectionId + '|'; if (pt.refExclude) vEY += pt.physicalid + '|'; if (pt.instExclude && pt.connectionId) vEN += pt.connectionId + '|' })
  fileContentsInfo += '\t' + vDY + '\t' + vWY + '\t' + vEY + '\t' + vDN + '\t' + vWN + '\t' + vEN + '\t' + (form.configuredProduct ? 'Yes' : 'No')

  // Use server config for targetEnv/sourceEnv (DESTINATIONINSTANCEPI); fall back to the part's env name
  const destInstance = serverConfig.value?.DESTINATIONINSTANCEPI || serverConfig.value?.destinationInstancePI || props.serverName
  // requestingUser / requestorEmailId are set server-side from the logged-in VCP user
  const fields = {
    application: 'JBDTA', operation: 'JBDTAExport', type: form.exportType, returnCode: 'Start',
    data: fileContentsInfo, framework: 'ORC',
    targetEnv: destInstance, sourceEnv: destInstance,
    requestedName: p.name, keepOriginalFileName: 'No'
  }

  try {
    // Multipart POST to postRequestToExtract3DXMLStepXMLManifest on the part's 3DX env
    // (backend: fresh 3DX auth as the logged-in user → POST → logout)
    // NAF check-in details in the request JSON: vcpPackageId / vcpCheckinUrl / vcpCheckinKey
    // (backend also sets the same values when forwarding to 3DX)
    if (props.packageId) {
      try {
        const info = await authApi.get(`/files/checkin-info/${props.packageId}`)
        Object.assign(fields, info.data?.data || {})
      } catch (e) {
        console.warn('[generate] check-in info not available:', e.response?.data?.error || e.message)
      }
    }
    const res = await authApi.post('/plm/jbdta-export', { serverName: props.serverName, packageId: props.packageId, fields, ...credBody() }, { timeout: 120000 })
    const responseData = res.data
    const responseStatus = res.status
    const responseHeaders = res.headers
    console.log('[generate] Export response status:', responseStatus, 'data:', responseData, 'content-type:', responseHeaders?.['content-type'])
    // Show exactly what the 3DX server returned
    let apiMessage = ''
    if (typeof responseData === 'string' && responseData.trim()) apiMessage = responseData.trim()
    else if (responseData && typeof responseData === 'object') {
      // Try all possible response keys from 3DX
      apiMessage = responseData.success || responseData.message || responseData.msg || responseData.result || responseData.error || ''
      if (typeof apiMessage === 'object') apiMessage = JSON.stringify(apiMessage)
      if (typeof apiMessage === 'number') apiMessage = ''
      // If the key 'success' is a boolean true, use 'message' instead
      if (apiMessage === true || apiMessage === 'true') apiMessage = responseData.message || 'Request completed successfully'
    }
    const hasError = responseData?.error || (responseStatus >= 400)
    const isSuccess = !hasError && responseStatus >= 200 && responseStatus < 300
    
    // If response is empty, treat as Kafka publish failure
    if (!apiMessage || apiMessage === '{}' || apiMessage === 'null') {
      apiMessage = 'Failed to publish request on Kafka!!.'
      lastResult.value = { success: false, message: apiMessage, response: responseData }
    } else {
      lastResult.value = { success: isSuccess, message: apiMessage, response: responseData }
    }
    showResponseDetail.value = false
    showResponseDialog.value = true
    exportHistory.value.unshift({ product: p.name, format: formatLabel, status: 'Success', time: new Date().toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true }), response: responseData })
  } catch (e) {
    const errData = e.response?.data
    let errMsg = ''
    if (errData instanceof ArrayBuffer) { try { errMsg = new TextDecoder().decode(errData) } catch { errMsg = e.message } }
    else if (typeof errData === 'object') { errMsg = JSON.stringify(errData) }
    else { errMsg = errData || e.message }
    console.error('[generate] Export failed:', errMsg)
    // Extract readable message from error
    let displayMsg = ''
    if (typeof errData === 'object' && errData !== null) {
      displayMsg = errData.message || errData.msg || errData.error || errData.status || ''
      if (errData.data?.message) displayMsg = errData.data.message
    }
    if (!displayMsg) displayMsg = errMsg || e.message
    lastResult.value = { success: false, message: displayMsg.substring(0, 500), response: errData }
    showResponseDetail.value = false
    showResponseDialog.value = true
    exportHistory.value.unshift({ product: p.name, format: formatLabel, status: 'Failed', time: new Date().toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true }) })
  } finally {
    submitting.value = false
    // Reset form after submit
    form.organization = ''; form.exportType = ''; form.productType = ''
    form.delegateAll = false; form.waiveAll = false; form.excludeAll = false; form.configuredProduct = false
    selectedProduct.value = null; searchResults.value = []; searchError.value = ''; searchQuery.value = ''
    exchangedParts.value = []; exchangedLoading.value = false
    delegateAllDisabled.value = false; waiveAllDisabled.value = false; excludeAllDisabled.value = false
  }
}
</script>

<style scoped>
.gen-root { background:#f0f4f8; display:flex; flex-direction:column; flex:1; min-height:0; overflow:hidden; }
.gen-toolbar { background:linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%); height:46px; min-height:46px; flex-shrink:0; }
.gen-content { flex:1; overflow-y:auto; padding:16px 20px; display:flex; flex-direction:column; gap:16px; }
.gen-card { display:flex; flex-direction:column; flex:1; min-height:0; overflow:hidden; }
.gen-form-scroll { flex:1; overflow-y:auto; min-height:0; }
.gen-footer { flex-shrink:0; display:flex; align-items:center; justify-content:flex-end; padding:12px 20px; border-top:1px solid #e8e8e8; background:#fafbfc; }
.form-section { }
.section-label { font-size:14px; color:#333; }
.req { color:#e87b00; margin-left:4px; }
.form-select { width:100%; max-width:400px; padding:6px 10px; border:1px solid #ccc; border-radius:6px; font-size:13px; background:#fff; }
.form-input { width:100%; max-width:400px; padding:6px 10px; border:1px solid #ccc; border-radius:6px; font-size:13px; }
.radio-lbl, .cb-lbl { font-size:13px; cursor:pointer; display:flex; align-items:center; gap:4px; }
input[type="radio"], input[type="checkbox"] { margin-right:4px; cursor:pointer; }
.selected-product { background:#e8f5e9; border:1px solid #c8e6c9; border-radius:8px; padding:8px 14px; display:flex; align-items:center; font-size:13px; max-width:600px; }
.search-results { max-height:250px; overflow:auto; border:1px solid #e0e0e0; border-radius:8px; }
.results-table { width:100%; border-collapse:collapse; font-size:13px; }
.results-table th { background:#f5f5f5; padding:6px 10px; text-align:left; font-weight:600; font-size:11px; border-bottom:1px solid #ddd; }
.results-table td { padding:6px 10px; border-bottom:1px solid #f0f0f0; }
.results-table tr { cursor:pointer; transition:background .12s; }
.results-table tr:hover { background:#e8f4fd; }
.exchanged-table { width:100%; border-collapse:collapse; font-size:12px; }
.exchanged-table th, .exchanged-table td { border:1px solid #e0e0e0; padding:5px 8px; text-align:center; white-space:nowrap; }
.exchanged-table th { background:#f5f5f5; font-weight:600; font-size:11px; }
.exchanged-table .group-header { background:#e8e8e8; border-bottom:2px solid #ccc; }
.exchanged-table td:nth-child(2), .exchanged-table td:nth-child(3) { text-align:left; }
.cb-cell { text-align:center; }
.cb-cell input[type="checkbox"] { margin:0; cursor:pointer; }
.response-box { background:#f8f9fa; border:1px solid #e0e0e0; border-radius:8px; padding:12px 16px; overflow-x:auto; max-height:400px; overflow-y:auto; }
.response-box pre { margin:0; font-size:12px; color:#333; white-space:pre-wrap; word-break:break-word; font-family:'Cascadia Code','Fira Code',monospace; }
</style>
