<template>
  <div class="fo-view">
    <div class="page-banner mb-4">
      <div class="banner-content">
        <div class="banner-left">
          <div class="banner-icon-wrap"><v-icon size="24" color="white">mdi-form-dropdown</v-icon></div>
          <div>
            <div class="banner-title">Form Options</div>
            <div class="banner-sub">Drop-down choices on the DDP and SDDP create and edit forms, set per program. Saved in {{ meta.fileName || '&lt;Program&gt;_Form.properties' }}</div>
          </div>
        </div>
        <v-select
          v-model="programId" :items="programs" item-title="Name" item-value="Id" label="Program"
          density="compact" variant="solo" hide-details rounded="lg" style="max-width:260px" bg-color="white"
          @update:model-value="load"
        />
      </div>
    </div>

    <v-progress-linear v-if="loading" indeterminate color="primary" height="2" rounded class="mb-2" />
    <v-alert v-if="loadError" type="error" variant="tonal" density="compact" class="mb-3">{{ loadError }}</v-alert>
    <!-- No file for this program yet -->
    <v-card v-if="programId && !loading && !meta.fileExists && !loadError" variant="outlined" rounded="lg" class="pa-5 mb-4 text-center">
      <v-icon size="40" color="primary" class="mb-2">mdi-file-plus-outline</v-icon>
      <div class="text-subtitle-1 font-weight-bold">No form options for {{ currentName }} yet</div>
      <div class="text-body-2 text-grey mb-4">Its DDP and SDDP form drop-downs are empty until you create the file <b>{{ meta.fileName }}</b>.</div>
      <div class="d-flex justify-center align-center ga-3 flex-wrap">
        <v-select
          v-model="copyFrom" :items="copySources" item-title="Name" item-value="Id" label="Start from"
          density="compact" variant="outlined" hide-details clearable placeholder="Empty" style="max-width:260px"
        />
        <v-btn color="primary" variant="flat" rounded="lg" :loading="creating" @click="createFile">
          <v-icon start>mdi-plus</v-icon>Create form options
        </v-btn>
      </div>
      <div class="text-caption text-grey mt-2">Leave "Start from" empty to begin with the default Package Level and Elements Required (other lists empty), or pick a program to copy its choices.</div>
    </v-card>

    <template v-if="programId && !loadError && meta.fileExists">
      <!-- Organisation lists -->
      <v-card v-for="o in orgSections" :key="o.field" variant="outlined" rounded="lg" class="mb-4">
        <div class="sec-head"><v-icon size="16" color="white" class="mr-2">{{ o.icon }}</v-icon>{{ o.title }}</div>
        <div class="pa-3">
          <div class="text-caption text-grey mb-2">{{ o.hint }}</div>
          <table class="tbl">
            <thead><tr><th style="width:150px">Code</th><th>Name</th><th style="width:150px">Number</th><th style="width:50px" /></tr></thead>
            <tbody>
              <tr v-if="!form[o.field].length"><td colspan="4" class="text-grey text-center pa-3">None. Add one below.</td></tr>
              <tr v-for="(r, i) in form[o.field]" :key="i">
                <td><v-text-field v-model="r.code" density="compact" variant="outlined" hide-details placeholder="JAXA" /></td>
                <td><v-text-field v-model="r.name" density="compact" variant="outlined" hide-details placeholder="JAPAN SPACE AGENCY" /></td>
                <td><v-text-field v-model="r.number" density="compact" variant="outlined" hide-details placeholder="SZ176" /></td>
                <td><v-btn icon size="small" variant="text" color="error" title="Remove" @click="form[o.field].splice(i, 1)"><v-icon size="18">mdi-delete-outline</v-icon></v-btn></td>
              </tr>
            </tbody>
          </table>
          <v-btn size="small" variant="tonal" color="primary" class="mt-2" @click="form[o.field].push({ code: '', name: '', number: '' })"><v-icon start size="16">mdi-plus</v-icon>Add</v-btn>
        </div>
      </v-card>

      <!-- Filter Parts by Org -->
      <v-card variant="outlined" rounded="lg" class="mb-4">
        <div class="sec-head"><v-icon size="16" color="white" class="mr-2">mdi-filter-outline</v-icon>Filter Parts by Org (DDP)</div>
        <div class="pa-3">
          <div class="text-caption text-grey mb-2">Title is shown in the drop-down; Value is sent to the search. Leave Value empty to use the title.</div>
          <table class="tbl">
            <thead><tr><th style="width:240px">Title</th><th style="width:240px">Value</th><th style="width:50px" /></tr></thead>
            <tbody>
              <tr v-if="!form.filterByOrg.length"><td colspan="3" class="text-grey text-center pa-3">None. Add one below.</td></tr>
              <tr v-for="(r, i) in form.filterByOrg" :key="i">
                <td><v-text-field v-model="r.title" density="compact" variant="outlined" hide-details placeholder="BOEING" /></td>
                <td><v-text-field v-model="r.value" density="compact" variant="outlined" hide-details placeholder="Boeing" /></td>
                <td><v-btn icon size="small" variant="text" color="error" title="Remove" @click="form.filterByOrg.splice(i, 1)"><v-icon size="18">mdi-delete-outline</v-icon></v-btn></td>
              </tr>
            </tbody>
          </table>
          <v-btn size="small" variant="tonal" color="primary" class="mt-2" @click="form.filterByOrg.push({ title: '', value: '' })"><v-icon start size="16">mdi-plus</v-icon>Add</v-btn>
        </div>
      </v-card>

      <!-- Simple lists -->
      <v-row dense>
        <v-col v-for="s in listSections" :key="s.field" cols="12" md="6">
          <v-card variant="outlined" rounded="lg" class="mb-4">
            <div class="sec-head"><v-icon size="16" color="white" class="mr-2">{{ s.icon }}</v-icon>{{ s.title }}</div>
            <div class="pa-3">
              <div class="d-flex flex-wrap ga-2 mb-2" style="min-height:32px">
                <v-chip v-for="(v, i) in form[s.field]" :key="v + i" closable color="primary" variant="tonal" label @click:close="form[s.field].splice(i, 1)">{{ v }}</v-chip>
                <span v-if="!form[s.field].length" class="text-caption text-grey">None</span>
              </div>
              <div class="d-flex ga-2">
                <v-text-field v-model="newItem[s.field]" density="compact" variant="outlined" hide-details placeholder="New value" @keyup.enter="addItem(s.field)" />
                <v-btn variant="tonal" color="primary" :disabled="!(newItem[s.field] || '').trim()" @click="addItem(s.field)"><v-icon start size="16">mdi-plus</v-icon>Add</v-btn>
              </div>
            </div>
          </v-card>
        </v-col>
      </v-row>

      <div class="d-flex align-center ga-2 mt-2">
        <span class="text-caption text-grey" style="word-break:break-all">{{ meta.filePath }}</span>
        <v-spacer />
        <v-btn variant="outlined" rounded="lg" :disabled="saving || loading" @click="load"><v-icon start>mdi-undo</v-icon>Discard changes</v-btn>
        <v-btn color="primary" variant="flat" rounded="lg" :loading="saving" :disabled="loading" @click="save"><v-icon start>mdi-content-save</v-icon>Save</v-btn>
      </div>
    </template>

    <v-snackbar v-model="snack" :color="snackColor" timeout="3000">{{ snackMsg }}</v-snackbar>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { loadFormOptions } from '../composables/useFormOptions.js'

const programs = ref([])
const programId = ref(localStorage.getItem('programId') || '')
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const meta = reactive({ fileName: '', filePath: '', fileExists: false })
const snack = ref(false)
const snackMsg = ref('')
const snackColor = ref('success')

const form = reactive({
  filterByOrg: [], supplierOrg: [],
  consumingApp: [], packageLevel: [], elementsRequired: [], targetFormats: []
})
const newItem = reactive({})

const orgSections = [
  { field: 'supplierOrg', title: 'Supplier Organization (DDP and Supplier DDP)', icon: 'mdi-office-building-outline', hint: 'Used by the Receiving Organization drop-down on the DDP forms and the Sender drop-down on the Supplier DDP forms (create and edit). Code is shown in the drop-down; name and number go with it.' }
]
const listSections = [
  { field: 'consumingApp', title: 'Consuming Application (DDP and Supplier DDP)', icon: 'mdi-application-cog-outline' },
  { field: 'packageLevel', title: 'Package Level (DDP and Supplier DDP)', icon: 'mdi-layers-outline' },
  { field: 'targetFormats', title: 'Target Formats (DDP and Supplier DDP)', icon: 'mdi-file-export-outline' },
  { field: 'elementsRequired', title: 'Elements Required (DDP and Supplier DDP)', icon: 'mdi-format-list-checks' }
]

const copyFrom = ref(null)
const creating = ref(false)
const currentName = computed(() => programs.value.find(p => p.Id === String(programId.value))?.Name || 'this program')
const copySources = computed(() => programs.value.filter(p => p.Id !== String(programId.value)))

async function createFile () {
  creating.value = true
  try {
    const res = await authApi.post(`/programs/${programId.value}/form-options`, { copyFromProgramId: copyFrom.value || '' })
    const d = res.data?.data || {}
    for (const k of Object.keys(form)) form[k] = JSON.parse(JSON.stringify(d[k] || []))
    copyFrom.value = null
    await load()
    notify('Form options file created')
    if (String(programId.value) === String(localStorage.getItem('programId'))) loadFormOptions(true)
  } catch (e) {
    notify(errMsg(e), 'error')
  } finally { creating.value = false }
}

function notify (m, c = 'success') { snackMsg.value = m; snackColor.value = c; snack.value = true }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }

function addItem (field) {
  const v = (newItem[field] || '').trim()
  if (!v) return
  if (v.includes(',')) { notify('A value cannot contain a comma', 'error'); return }
  if (!form[field].some(x => x.toLowerCase() === v.toLowerCase())) form[field].push(v)
  newItem[field] = ''
}

async function loadPrograms () {
  try {
    const res = await authApi.get('/programs')
    programs.value = (res.data?.data || []).map(p => ({ Id: String(p.Id), Name: p.Name }))
    if (!programId.value || !programs.value.some(p => String(p.Id) === String(programId.value))) programId.value = programs.value[0]?.Id || ''
  } catch (e) { loadError.value = 'Could not load programs: ' + errMsg(e) }
}

async function load () {
  if (!programId.value) return
  loading.value = true; loadError.value = ''
  try {
    const res = await authApi.get(`/programs/${programId.value}/form-options`)
    const d = res.data?.data || {}
    Object.assign(meta, { fileName: d.fileName || '', filePath: d.filePath || '', fileExists: !!d.fileExists })
    for (const k of Object.keys(form)) form[k] = JSON.parse(JSON.stringify(d[k] || []))
  } catch (e) {
    loadError.value = 'Could not load form options: ' + errMsg(e)
  } finally { loading.value = false }
}

async function save () {
  saving.value = true
  try {
    const res = await authApi.put(`/programs/${programId.value}/form-options`, JSON.parse(JSON.stringify(form)))
    const d = res.data?.data || {}
    for (const k of Object.keys(form)) form[k] = JSON.parse(JSON.stringify(d[k] || []))
    meta.fileExists = true
    notify('Form options saved')
    // The forms of the current program pick up the change right away
    if (String(programId.value) === String(localStorage.getItem('programId'))) loadFormOptions(true)
  } catch (e) {
    notify(errMsg(e), 'error')
  } finally { saving.value = false }
}

onMounted(async () => { await loadPrograms(); await load() })
</script>

<style scoped>
.fo-view { padding-bottom: 24px; }
.page-banner { display: flex; border-radius: 16px; background: linear-gradient(135deg, #003c5a 0%, #005685 40%, #0288d1 100%); }
.banner-content { display: flex; flex: 1; align-items: center; justify-content: space-between; gap: 16px; width: 100%; padding: 20px 28px; }
.banner-left { display: flex; flex: 1; min-width: 0; align-items: center; gap: 16px; }
.banner-icon-wrap { width: 44px; height: 44px; border-radius: 12px; background: rgba(255,255,255,.12); display: flex; align-items: center; justify-content: center; }
.banner-title { font-size: 20px; font-weight: 700; color: white; }
.banner-sub { font-size: 12px; color: rgba(255,255,255,.75); }
.sec-head { background: #005685; color: white; font-size: 13px; font-weight: 600; padding: 8px 14px; display: flex; align-items: center; border-radius: 8px 8px 0 0; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { padding: 6px 8px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .5px; color: #888; border-bottom: 1px solid #e8e8e8; }
.tbl tbody td { padding: 6px 8px; vertical-align: middle; }
</style>
