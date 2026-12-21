<template>
  <v-dialog :model-value="dialog" max-width="1200" scrollable persistent @update:model-value="resetAndClose">
    <v-card>
      <v-card-title class="bg-secondary text-white d-flex align-center">
        Generate 3DXML / STEP
        <v-spacer />
        <v-btn icon variant="text" color="white" @click="resetAndClose"><v-icon>mdi-close</v-icon></v-btn>
      </v-card-title>

      <v-card-text class="pa-0" style="max-height:70vh;overflow:auto;">
        <form class="formcontent" style="width:100%;padding:16px;">

          <!-- Options -->
          <div class="formLine">
            <div class="attrLabel mandAttr">
              <span class="textContainer"><strong>Options</strong></span>
              <span style="color:#e87b00;margin-left:4px;">*</span>
            </div>
            <div style="margin:8px 0 8px 32px;">
              <label><input type="radio" v-model="form.mode" value="On Demand" /> On Demand</label>
            </div>
          </div>

          <!-- On Demand Section -->
          <div v-if="form.mode === 'On Demand'">

            <!-- Select Organization -->
            <div class="formLine">
              <div class="attrLabel mandAttr">
                <span class="textContainer"><strong>Select Organization</strong></span>
                <span style="color:#e87b00;margin-left:4px;">*</span>
              </div>
              <select v-model="form.organization" style="width:100%;max-width:1100px;margin:8px 0 8px 32px;padding:4px;">
                <option value="">-- Select --</option>
                <option v-for="org in organizations" :key="org" :value="org">{{ org }}</option>
              </select>
            </div>

            <!-- Export Options -->
            <div class="formLine">
              <div class="attrLabel mandAttr">
                <span class="textContainer"><strong>Export Options</strong></span>
                <span style="color:#e87b00;margin-left:4px;">*</span>
              </div>
              <div style="margin:8px 0 8px 32px;">
                <div><label><input type="radio" v-model="form.exportType" value="Create3DXMLAttribute" @change="onExportTypeChange" /> Create 3DXML</label></div>
                <div><label><input type="radio" v-model="form.exportType" value="CreateSTEPXMLAttribute" @change="onExportTypeChange" /> Create STEPXML</label></div>
                <div><label><input type="radio" v-model="form.exportType" value="CreateSTEPAttribute" @change="onExportTypeChange" /> Create STEP</label></div>
              </div>
            </div>

            <!-- Select Product Types (only for 3DXML) -->
            <div v-if="form.exportType === 'Create3DXMLAttribute'" class="formLine">
              <div class="attrLabel mandAttr">
                <span class="textContainer"><strong>Select Product Types</strong></span>
                <span style="color:#e87b00;margin-left:4px;">*</span>
              </div>
              <select v-model="form.productType" style="width:100%;max-width:1100px;margin:8px 0 8px 32px;padding:4px;" @change="onProductTypeChange">
                <option value="">-- Select --</option>
                <option v-for="pt in productTypes" :key="pt" :value="pt">{{ pt }}</option>
              </select>
            </div>

            <!-- Select Products / Requirements -->
            <div class="formLine">
              <div class="attrLabel mandAttr">
                <span class="textContainer"><strong>Select Products / Requirements</strong></span>
                <span style="color:#e87b00;margin-left:4px;">*</span>
              </div>
              <div style="display:flex;align-items:center;gap:8px;margin:8px 0 8px 32px;">
                <textarea readonly rows="1" style="width:100%;max-width:1000px;height:40px;padding:4px;" :value="selectedProductLabel"></textarea>
                <v-btn color="primary" size="small" variant="flat" @click="searchProducts" :loading="searching">Search</v-btn>
              </div>
              <!-- Search results -->
              <div v-if="searchResults.length && !selectedProduct" style="max-height:200px;overflow:auto;margin:0 0 8px 32px;">
                <table style="width:100%;border-collapse:collapse;font-size:13px;">
                  <thead><tr style="background:#e0e0e0;"><th style="padding:4px;text-align:left;">Name</th><th style="padding:4px;">Revision</th><th style="padding:4px;">Type</th><th style="padding:4px;">Owner</th><th style="padding:4px;"></th></tr></thead>
                  <tbody>
                    <tr v-for="r in searchResults" :key="r.id" style="border-bottom:1px solid #eee;cursor:pointer;" @click="selectProduct(r)">
                      <td style="padding:4px;">{{ r.name }}</td>
                      <td style="padding:4px;">{{ r.revision }}</td>
                      <td style="padding:4px;">{{ r.type }}</td>
                      <td style="padding:4px;">{{ r.owner }}</td>
                      <td style="padding:4px;"><v-icon size="small" color="success">mdi-plus-circle</v-icon></td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-if="searchError" style="color:red;margin:4px 0 8px 32px;font-size:13px;">{{ searchError }}</div>
            </div>

            <!-- Selected Product Exchanged Status (only for 3DXML) -->
            <div v-if="form.exportType === 'Create3DXMLAttribute'" class="formLine">
              <div class="attrLabel mandAttr">
                <span class="textContainer"><strong>Selected Product Exchanged Status</strong></span>
              </div>
              <div style="margin:8px 0 8px 32px;display:flex;gap:16px;flex-wrap:wrap;">
                <label><input type="checkbox" v-model="form.delegateAll" :disabled="delegateAllDisabled" @change="onDelegateAllChange" /> Delegate All</label>
                <label><input type="checkbox" v-model="form.waiveAll" :disabled="waiveAllDisabled" @change="onWaiveAllChange" /> Waive All</label>
                <label><input type="checkbox" v-model="form.excludeAll" :disabled="excludeAllDisabled" @change="onExcludeAllChange" /> Exclude All</label>
                <label><input type="checkbox" v-model="form.configuredProduct" :disabled="form.productType === 'Requirements'" /> Include Configured Product</label>
              </div>
            </div>

            <!-- Exchanged Part Tree Table (only for 3DXML) -->
            <div v-if="form.exportType === 'Create3DXMLAttribute' && (exchangedParts.length || exchangedLoading)" style="margin:8px 0 8px 32px;">
              <v-progress-linear v-if="exchangedLoading" indeterminate color="primary" class="mb-2" />
              <div v-if="exchangedParts.length" class="elevation-1" style="max-height:300px;overflow:auto;">
                <table class="exchanged-table">
                  <thead>
                    <tr>
                      <th rowspan="2">Level</th>
                      <th rowspan="2">Title</th>
                      <th rowspan="2">Name</th>
                      <th rowspan="2">Exchanged Status</th>
                      <th colspan="3" class="group-header">Reference</th>
                      <th colspan="3" class="group-header">Instance</th>
                    </tr>
                    <tr>
                      <th>Delegate</th>
                      <th>Waive</th>
                      <th>Exclude</th>
                      <th>Delegate</th>
                      <th>Waive</th>
                      <th>Exclude</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(part, idx) in exchangedParts" :key="idx">
                      <td>{{ part.level }}</td>
                      <td>{{ part.tree }}</td>
                      <td>{{ part.name }}</td>
                      <td>
                        <span v-if="part.exchangedStatus" :style="{
                          color: part.exchangedStatus === 'Delegated' ? '#611CF7' : part.exchangedStatus === 'Waived' ? '#26C039' : part.exchangedStatus === 'Exchanged/Local' ? '#CE1CF7' : '#333'
                        }">{{ part.exchangedStatus }}</span>
                      </td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refDelegate" :disabled="!!part._locked?.refDelegate" @change="onCellCheck(idx, 'refDelegate', $event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refWaive" :disabled="!!part._locked?.refWaive" @change="onCellCheck(idx, 'refWaive', $event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.refExclude" :disabled="!!part._locked?.refExclude" @change="onCellCheck(idx, 'refExclude', $event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instDelegate" :disabled="!part.hasConnection || !!part._locked?.instDelegate" @change="onCellCheck(idx, 'instDelegate', $event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instWaive" :disabled="!part.hasConnection || !!part._locked?.instWaive" @change="onCellCheck(idx, 'instWaive', $event)" /></td>
                      <td class="cb-cell"><input type="checkbox" :checked="part.instExclude" :disabled="!part.hasConnection || !!part._locked?.instExclude" @change="onCellCheck(idx, 'instExclude', $event)" /></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

          </div>
        </form>
      </v-card-text>

      <v-card-actions class="pa-4">
        <v-spacer />
        <v-btn variant="outlined" @click="resetAndClose">Cancel</v-btn>
        <v-btn color="primary" variant="flat" :loading="loading" @click="submit">Submit</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { ref, reactive, computed, watch } from 'vue'

const props = defineProps({ dialog: Boolean, loading: Boolean, destinationInstance: { type: String, default: '' } })
const emit = defineEmits(['close', 'submit'])

const form = reactive({
  mode: 'On Demand',
  organization: '',
  exportType: '',
  productType: '',
  delegateAll: false,
  waiveAll: false,
  excludeAll: false,
  configuredProduct: false
})

const organizations = ['BOEING', 'KHI', 'MHI', 'SUBARU', 'JAXA']
const productTypes = ['Physical Products', 'Requirements', 'General Library']

const searchResults = ref([])
const selectedProduct = ref(null)
const searching = ref(false)
const searchError = ref('')

const selectedProductLabel = computed(() =>
  selectedProduct.value
    ? selectedProduct.value.name + '\t' + selectedProduct.value.revision + '\t' + selectedProduct.value.type
    : ''
)

const exchangedParts = ref([])
const exchangedLoading = ref(false)
const delegateAllDisabled = ref(false)
const waiveAllDisabled = ref(false)
const excludeAllDisabled = ref(false)

const typeFilterMap = {
  'Physical Products': 'VPMReference',
  'Requirements': 'Requirement Specification,Requirement',
  'General Library': 'General Library'
}

const onExportTypeChange = () => {
  searchResults.value = []
  selectedProduct.value = null
  exchangedParts.value = []
  form.delegateAll = false
  form.waiveAll = false
  form.excludeAll = false
  if (form.exportType !== 'Create3DXMLAttribute') form.productType = ''
}

const onProductTypeChange = () => {
  searchResults.value = []
  selectedProduct.value = null
  exchangedParts.value = []
}

// ── Mutual exclusion helper: when checking one action, uncheck conflicting actions on the same row ──
const clearConflicting = (part, action) => {
  if (action === 'delegate' || action === 'waive') {
    part.refExclude = false
    if (part.hasConnection) part.instExclude = false
  }
  if (action === 'exclude') {
    part.refDelegate = false
    part.refWaive = false
    if (part.hasConnection) {
      part.instDelegate = false
      part.instWaive = false
    }
  }
}

// ── Cell-level checkbox click (matching widget getNodeCheckboxDetails) ──
const onCellCheck = (idx, field, evt) => {
  const part = exchangedParts.value[idx]
  const checked = evt.target.checked

  // If pre-set from API (locked), prevent uncheck
  if (!checked && part._locked?.[field]) {
    evt.target.checked = true
    return
  }

  part[field] = checked

  // Determine action type from field name
  const action = field.includes('Delegate') ? 'delegate' : field.includes('Waive') ? 'waive' : 'exclude'

  if (checked) {
    // Instance click also sets Reference on same row
    if (field.startsWith('inst')) {
      const refField = 'ref' + field.charAt(4).toUpperCase() + field.slice(5)
      part[refField] = true
    }
    clearConflicting(part, action)

    // Level-0 click: cascade to all child rows and lock master checkbox
    if (part.level === '0') {
      exchangedParts.value.forEach((p, i) => {
        if (i === idx) return
        if (action === 'delegate') {
          p.refDelegate = true
          if (p.hasConnection) p.instDelegate = true
          clearConflicting(p, 'delegate')
        } else if (action === 'waive') {
          p.refWaive = true
          if (p.hasConnection) p.instWaive = true
          clearConflicting(p, 'waive')
        } else {
          p.refExclude = true
          if (p.hasConnection) p.instExclude = true
          clearConflicting(p, 'exclude')
        }
      })
      if (action === 'delegate') { form.delegateAll = true; delegateAllDisabled.value = true }
      if (action === 'waive') { form.waiveAll = true; waiveAllDisabled.value = true }
      if (action === 'exclude') { form.excludeAll = true; excludeAllDisabled.value = true }
    }
  } else {
    // Uncheck: if level-0, cascade uncheck to children and unlock master
    if (part.level === '0') {
      exchangedParts.value.forEach((p, i) => {
        if (i === idx) return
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

// ── Master "All" checkbox handlers (matching widget updateTableCheckboxWithChecked/Unchecked) ──
const onDelegateAllChange = () => {
  exchangedParts.value.forEach(p => {
    if (p._locked?.refDelegate && !form.delegateAll) return // don't uncheck locked
    p.refDelegate = form.delegateAll
    if (p.hasConnection) p.instDelegate = form.delegateAll
    if (form.delegateAll) clearConflicting(p, 'delegate')
  })
}

const onWaiveAllChange = () => {
  exchangedParts.value.forEach(p => {
    if (p._locked?.refWaive && !form.waiveAll) return
    p.refWaive = form.waiveAll
    if (p.hasConnection) p.instWaive = form.waiveAll
    if (form.waiveAll) clearConflicting(p, 'waive')
  })
}

const onExcludeAllChange = () => {
  exchangedParts.value.forEach(p => {
    if (p._locked?.refExclude && !form.excludeAll) return
    p.refExclude = form.excludeAll
    if (p.hasConnection) p.instExclude = form.excludeAll
    if (form.excludeAll) clearConflicting(p, 'exclude')
  })
}

const selectProduct = (item) => {
  selectedProduct.value = item
  searchResults.value = []
  if (form.exportType === 'Create3DXMLAttribute' && item.id) {
    loadExchangedStatus(item.id)
  }
}

// ── Load exchanged parts and build checkbox state from RepoPrivilege (matching widget prepareGridExchangedData) ──
const loadExchangedStatus = async (ids) => {
  exchangedLoading.value = true
  exchangedParts.value = []
  form.delegateAll = false
  form.waiveAll = false
  form.excludeAll = false
  delegateAllDisabled.value = false
  waiveAllDisabled.value = false
  excludeAllDisabled.value = false

  const spaceUrl = localStorage.getItem('spaceUrl') || ''
  const secCtx = localStorage.getItem('securityContext') || ''
  try {
    const res = await axios.get(spaceUrl + '/resources/boeservices/digitalDataPackageExtractor/getExchangedPartsStatusWithIds', {
      headers: { SecurityContext: secCtx, Accept: 'application/json', 'Content-Type': 'application/json' },
      params: { id: ids },
      withCredentials: true
    })
    const data = res.data?.data || []
    const isRequirements = form.productType === 'Requirements'

    let isLevelZeroDelegated = 'N'
    let isLevelZeroWaived = 'N'

    exchangedParts.value = data.map(d => {
      const rp = d['RepoPrivilege'] || d['attribute[RepoPrivilege]'] || ''
      const instRp = d['to[VPMInstance].from.attribute[RepoPrivilege]'] || ''
      const level = d.level || ''
      const hasConnection = !!(d['id[connection]'] && d['id[connection]'] !== '')
      const tree = d['attribute[PLMEntity.V_Name]'] || d['attribute[Title]'] || d.tree || d.Title || ''

      let exchangedStatus = ''
      let refDelegate = false, instDelegate = false
      let refWaive = false, instWaive = false
      let refExclude = false, instExclude = false
      // _locked tracks which checkboxes were pre-set from API and cannot be unchecked
      const _locked = {}

      if (level === '0') {
        if (rp === '2') {
          isLevelZeroDelegated = 'Y'
          exchangedStatus = 'Delegated'
          refDelegate = true
          _locked.refDelegate = true
		  _locked.refWaive = true
          delegateAllDisabled.value = true
          form.delegateAll = true
          waiveAllDisabled.value = true
        } else if (rp === '1') {
          isLevelZeroWaived = 'Y'
          exchangedStatus = 'Waived'
          refWaive = true
          _locked.refWaive = true
		  _locked.refDelegate = true
          waiveAllDisabled.value = true
          form.waiveAll = true
          delegateAllDisabled.value = true
        } else if (rp === '0') {
          exchangedStatus = 'Exchanged/Local'
          waiveAllDisabled.value = true
		  _locked.refWaive = true
        }
      } else {
        if (isLevelZeroDelegated === 'Y') {
          exchangedStatus = 'Delegated'
          refDelegate = true; _locked.refDelegate = true; _locked.refWaive = true; _locked.instWaive = true;
          if (hasConnection) { instDelegate = true; _locked.instDelegate = true; }
        } else if (isLevelZeroWaived === 'Y') {
          exchangedStatus = 'Waived'
          refWaive = true; _locked.refWaive = true; _locked.refDelegate = true; _locked.instDelegate = true;
          if (hasConnection) { instWaive = true; _locked.instWaive = true; }
        } else if (rp === '2') {
          exchangedStatus = 'Delegated'
          refDelegate = true; _locked.refDelegate = true; _locked.refWaive = true; _locked.instWaive = true;
          if (hasConnection && instRp === '2') { instDelegate = true; _locked.instDelegate = true }
        } else if (rp === '1') {
          exchangedStatus = 'Waived'
          refWaive = true; _locked.refWaive = true; _locked.refDelegate = true; _locked.instDelegate = true;
          if (hasConnection && instRp === '1') { instWaive = true; _locked.instWaive = true }
        } else if (rp === '0') {
          exchangedStatus = 'Exchanged/Local'
		  _locked.refWaive = true; _locked.instWaive = true;
        }
      }

      if (isRequirements) {
        delegateAllDisabled.value = true
        waiveAllDisabled.value = true
        excludeAllDisabled.value = true
      }

      return {
        level, tree, name: d.name || '', exchangedStatus,
        refDelegate, refWaive, refExclude,
        instDelegate, instWaive, instExclude,
        hasConnection, _locked,
        physicalid: d.physicalid || d.id || '',
        connectionId: d['id[connection]'] || ''
      }
    })
  } catch (e) {
    console.warn('getExchangedPartsStatusWithIds failed:', e.message)
  } finally {
    exchangedLoading.value = false
  }
}

const searchProducts = async () => {
  if (!form.organization) { searchError.value = 'Please select Organization.'; return }
  if (!form.exportType) { searchError.value = 'Please select Export Options.'; return }
  if (form.exportType === 'Create3DXMLAttribute' && !form.productType) {
    searchError.value = 'Please select Product Types.'; return
  }

  // Try platform search first
  const platformSearch = window.__3DX && window.__3DX.WidgetSearchUtil
  if (platformSearch && typeof platformSearch.launchSearch === 'function') {
    const orgName = (form.organization || '').trim()
    let whereClause = ''
    if (orgName && !orgName.includes('Boeing') && !orgName.includes('THE_BOEING_COMPANY') && orgName !== 'BOEING') {
      whereClause = 'organization==' + orgName
    }
    platformSearch.launchSearch({
      allowedTypes: form.exportType === 'Create3DXMLAttribute' ? (typeFilterMap[form.productType] || 'VPMReference') : 'VPMReference',
      role: localStorage.getItem('securityContext') || '',
      criteria: form.exportType === 'Create3DXMLAttribute' ? (typeFilterMap[form.productType] || 'VPMReference') : 'VPMReference',
      additionalQuery: whereClause,
      bMultiSel: false,
      in_apps_callback: (items) => {
        if (items && items.length) {
          const item = {
            id: items[0].id || items[0].physicalid || '',
            name: items[0]['ds6w:identifier'] || items[0].name || items[0]['ds6w:label'] || '',
            revision: items[0]['ds6wg:revision'] || items[0].revision || '',
            type: items[0]['ds6w:type_value'] || items[0].type || items[0]['ds6w:type'] || '',
            owner: items[0].owner || ''
          }
          selectedProduct.value = item
          if (form.exportType === 'Create3DXMLAttribute' && item.id) {
            loadExchangedStatus(item.id)
          }
        }
      }
    })
    return
  }

  // Fallback: REST API search
  searching.value = true
  searchError.value = ''
  searchResults.value = []
  selectedProduct.value = null
  exchangedParts.value = []

  let searchType = 'VPMReference'
  if (form.exportType === 'Create3DXMLAttribute' && form.productType) {
    searchType = typeFilterMap[form.productType] || 'VPMReference'
  }

  const spaceUrl = localStorage.getItem('spaceUrl') || ''
  const secCtx = localStorage.getItem('securityContext') || ''
  const orgName = (form.organization || '').trim()
  let searchStr = '*'
  if (orgName && !orgName.includes('Boeing') && !orgName.includes('THE_BOEING_COMPANY') && orgName !== 'BOEING') {
    searchStr = '* AND organization==' + orgName
  }

  try {
    const res = await axios.get(spaceUrl + '/resources/v1/modeler/dseng/dseng:EngItem/search', {
      headers: { SecurityContext: secCtx, Accept: 'application/json' },
      params: { searchStr },
      withCredentials: true
    })

    const data = res.data?.member || res.data?.data || (Array.isArray(res.data) ? res.data : [])
    const types = searchType.split(',').map(t => t.trim())

    searchResults.value = data
      .filter(item => types.some(t => (item.type || '').includes(t)))
      .map(item => ({
        id: item.id || item.physicalid || '',
        name: item.name || '',
        revision: item.revision || '',
        type: item.type || '',
        owner: item.owner || ''
      }))

    if (!searchResults.value.length) searchError.value = 'No products found.'
  } catch (e) {
    searchError.value = 'Search failed: ' + (e.response?.data?.message || e.message)
  } finally {
    searching.value = false
  }
}

// ── Submit: matching widget openFormDialog onClick → prepareTransferData → POST ──
const submit = () => {
  // Validation matching widget openFormDialog onClick checks
  if (!form.organization) { searchError.value = 'Please select Organization.'; return }
  if (!form.exportType) { searchError.value = 'Please select Export Options.'; return }
  if (form.exportType === 'Create3DXMLAttribute' && !form.productType) {
    searchError.value = 'Please select Product Types.'; return
  }
  if (!selectedProduct.value) { searchError.value = 'Please search and select a product.'; return }

  // Check isDelegateWaivedSelected for 3DXML (widget checks after prepareTransferData)
  if (form.exportType === 'Create3DXMLAttribute') {
    let vDelegateY = '', vWaiveY = '', vExcludeY = ''
    let vDelegateN = '', vWaiveN = '', vExcludeN = ''
    exchangedParts.value.forEach(part => {
      if (part.refDelegate) vDelegateY += part.physicalid + '|'
      if (part.instDelegate && part.connectionId) vDelegateN += part.connectionId + '|'
      if (part.refWaive) vWaiveY += part.physicalid + '|'
      if (part.instWaive && part.connectionId) vWaiveN += part.connectionId + '|'
      if (part.refExclude) vExcludeY += part.physicalid + '|'
      if (part.instExclude && part.connectionId) vExcludeN += part.connectionId + '|'
    })
    const voptions = vDelegateY + '\t' + vWaiveY + '\t' + vDelegateN + '\t' + vWaiveN + '\t' + vExcludeY + '\t' + vExcludeN
    if (voptions === '\t\t\t\t\t' && exchangedParts.value.length) {
      searchError.value = 'Please select Delegate, Waive or Exclude status for the exchanged parts.'
      return
    }
  }

  // prepareTransferData: build fileContentsInfo matching widget format
  // Header: "Item Number\tMajor Revision\tItem Type\tDelegate\tWaive\tExclude"
  // Row:    "name\trevision\ttype"
  // Appended: \tvDelegateY\tvWaiveY\tvExcludeY\tvDelegateN\tvWaiveN\tvExcludeN\tconfiguredProduct
  const p = selectedProduct.value
  const textAreaInfo = p.name + '\t' + p.revision + '\t' + p.type

  let fileContentsInfo = 'Item Number\tMajor Revision\tItem Type\tDelegate\tWaive\tExclude\n' + textAreaInfo

  // Build v-values from table checkboxes
  let vDelegateY = '', vWaiveY = '', vExcludeY = ''
  let vDelegateN = '', vWaiveN = '', vExcludeN = ''
  exchangedParts.value.forEach(part => {
    if (part.refDelegate) vDelegateY += part.physicalid + '|'
    if (part.instDelegate && part.connectionId) vDelegateN += part.connectionId + '|'
    if (part.refWaive) vWaiveY += part.physicalid + '|'
    if (part.instWaive && part.connectionId) vWaiveN += part.connectionId + '|'
    if (part.refExclude) vExcludeY += part.physicalid + '|'
    if (part.instExclude && part.connectionId) vExcludeN += part.connectionId + '|'
  })

  fileContentsInfo += '\t' + vDelegateY + '\t' + vWaiveY + '\t' + vExcludeY
  fileContentsInfo += '\t' + vDelegateN + '\t' + vWaiveN + '\t' + vExcludeN
  fileContentsInfo += '\t' + (form.configuredProduct ? 'Yes' : 'No')

  // Build FormData matching widget documentData
  const formData = new FormData()
  formData.append('application', 'JBDTA')
  formData.append('operation', 'JBDTAExport')
  formData.append('type', form.exportType)
  formData.append('returnCode', 'Start')
  formData.append('data', fileContentsInfo)
  formData.append('targetEnv', props.destinationInstance)
  formData.append('sourceEnv', props.destinationInstance)
  formData.append('requestingUser', localStorage.getItem('username') || '')
  formData.append('framework', 'ORC')
  formData.append('requestorEmailId', localStorage.getItem('email') || '')

  emit('submit', formData)
  resetForm()
}

const resetForm = () => {
  form.mode = 'On Demand'
  form.organization = ''
  form.exportType = ''
  form.productType = ''
  form.delegateAll = false
  form.waiveAll = false
  form.excludeAll = false
  form.configuredProduct = false
  selectedProduct.value = null
  searchResults.value = []
  searchError.value = ''
  searching.value = false
  exchangedParts.value = []
  exchangedLoading.value = false
  delegateAllDisabled.value = false
  waiveAllDisabled.value = false
  excludeAllDisabled.value = false
}

const resetAndClose = () => {
  resetForm()
  emit('close')
}

// Reset when dialog is closed externally (e.g. parent sets dialog=false)
watch(() => props.dialog, (val) => {
  if (!val) resetForm()
})
</script>

<style scoped>
.formLine {
  margin-bottom: 12px;
}
.attrLabel {
  font-size: 14px;
  color: #333;
}
.textContainer {
  font-weight: 500;
}
select {
  border: 1px solid #ccc;
  border-radius: 4px;
  font-size: 13px;
}
textarea {
  border: 1px solid #ccc;
  border-radius: 4px;
  font-size: 13px;
  resize: none;
}
label {
  font-size: 13px;
  cursor: pointer;
}
input[type="radio"], input[type="checkbox"] {
  margin-right: 4px;
}
.exchanged-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.exchanged-table th,
.exchanged-table td {
  border: 1px solid #e0e0e0;
  padding: 4px 6px;
  text-align: center;
  white-space: nowrap;
}
.exchanged-table th {
  background: #f5f5f5;
  font-weight: 600;
  font-size: 11px;
}
.exchanged-table .group-header {
  background: #e8e8e8;
  border-bottom: 2px solid #ccc;
}
.exchanged-table td:nth-child(2),
.exchanged-table td:nth-child(3) {
  text-align: left;
}
.cb-cell {
  text-align: center;
}
.cb-cell input[type="checkbox"] {
  margin: 0;
  cursor: pointer;
}
</style>
