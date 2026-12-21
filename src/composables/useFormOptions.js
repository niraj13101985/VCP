import { reactive } from 'vue'
import axios from 'axios'

// Drop-down choices for the DDP and SDDP create / edit forms.
// Nothing is hard-coded: the lists come from the selected program's file,
// vcp-local-auth-backend/config/program-form-options/<Program>_Form.properties
export const formOptions = reactive({
  filterByOrg: [],
  supplierOrg: [],
  consumingApp: [],
  packageLevel: [],
  elementsRequired: [],
  targetFormats: [],
  // { code, name, number } per supplier organisation, in the same order as supplierOrg
  supplierOrgDetails: []
})

let loading = null
let loadedFor = null
export function loadFormOptions (force = false) {
  const pid = localStorage.getItem('programId') || ''
  if (pid !== loadedFor) force = true   // program switched
  loadedFor = pid
  if (loading && !force) return loading
  loading = axios.get('/config/form-options', { headers: { 'X-Program-Id': pid } }).then(res => {
    for (const k of Object.keys(formOptions)) {
      formOptions[k] = Array.isArray(res.data?.[k]) ? res.data[k] : []
    }
  }).catch(() => { loadedFor = null })
  return loading
}
