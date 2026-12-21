<template>
  <FormDialog
    :dialog="dialog"
    title="Create New Package (DDP)"
    icon="mdi-package-variant"
    max-width="750px"
    :loading="loading"
    @close="resetAndClose"
    @submit="submit"
  >
    <v-form ref="formRef">
      <v-row dense>
        <!-- Source Type -->
        <v-col cols="12">
          <div class="text-subtitle-2 font-weight-bold mb-1">Package Source</div>
          <v-radio-group v-model="form.sourceType" inline density="compact" hide-details class="mb-2">
            <v-radio label="Single Source" value="Single" />
            <v-radio label="Multi Source" value="Multi" />
          </v-radio-group>
        </v-col>

        <!-- Content Mode -->
        <v-col cols="12">
          <div class="text-subtitle-2 font-weight-bold mb-1">Content Mode</div>
          <v-radio-group v-model="form.contentMode" inline density="compact" hide-details class="mb-2">
            <v-radio label="Automatic (Search from PLM)" value="Automatic" />
            <v-radio label="Manual (Add manually)" value="Manual" />
          </v-radio-group>
        </v-col>

        <!-- PLM Platform & Server (only for Automatic mode) -->
        <!-- PLM sources (only for Automatic mode); all rows share the same layout -->
        <template v-if="form.contentMode === 'Automatic'">
          <v-col v-for="(src, i) in sources" :key="i" cols="12" class="py-0">
            <v-row dense align="center">
              <v-col cols="5">
                <v-select
                  v-model="src.platform"
                  :items="plmPlatforms"
                  item-title="name"
                  item-value="key"
                  label="PLM Platform"
                  density="compact"
                  prepend-inner-icon="mdi-cloud-outline"
                  @update:model-value="src.server = ''"
                />
              </v-col>
              <v-col cols="6">
                <v-select
                  v-model="src.server"
                  :items="serversFor(src.platform)"
                  :rules="[v => !!v || 'Select a server']"
                  :no-data-text="programRestricted ? 'No servers of this platform are configured for this program' : 'No servers configured for this platform'"
                  label="PLM Server Environment"
                  density="compact"
                  prepend-inner-icon="mdi-server-network"
                />
              </v-col>
              <v-col cols="1" class="text-center">
                <v-btn
                  icon="mdi-close" size="small" variant="text"
                  @click="removeSource(i)"
                />
              </v-col>
            </v-row>
          </v-col>
          <v-col v-if="form.sourceType === 'Multi'" cols="12" class="pt-0 pb-2">
            <v-btn size="small" variant="tonal" prepend-icon="mdi-plus" @click="addSource">
              Add another PLM source
            </v-btn>
          </v-col>
          <v-col v-if="programRestricted" cols="12" class="pt-0 pb-2">
            <div class="text-caption text-grey">
              <v-icon size="14" class="mr-1">mdi-information-outline</v-icon>Only the PLM environments configured for this program are listed.
              <template v-if="!plmServers.length && !mbseServers.length"> None are active right now; ask a system administrator, or choose Manual.</template>
            </div>
          </v-col>
        </template>

        <v-col cols="12">
          <v-text-field
            v-model="form.title"
            label="Title *"
            :rules="[v => !!v || 'Title is required']"
            maxlength="100"
            hint="Maximum 100 characters"
            persistent-hint
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.BOE_TDPFilterByParts"
            :items="orgOptions"
            label="Filter Parts by Org *"
            :rules="[v => !!v || 'Required']"
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.BOE_TDPReceivingOrganizationName"
            :items="receivingOrgOptions"
            label="Receiving Organization *"
            :rules="[v => !!v || 'Required']"
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.BOE_TDPConsumingApplication"
            :items="consumingAppOptions"
            label="Consuming Application *"
            :rules="[v => (v && v.length > 0) || 'At least one format is required']"
            multiple
            chips
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.PackageLevel"
            :items="packageLevelOptions"
            label="Package Level"
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.TDPElements"
            :items="elementsRequired"
            label="Elements Required *"
            :rules="[v => (v && v.length > 0) || 'At least one format is required']"
            multiple
            chips
            density="compact"
          />
        </v-col>
        <v-col cols="12" style="display:none">
          <v-checkbox
            v-model="form.isReleased"
            label="Release Package only if content is Released"
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-select
            v-model="form.formats"
            :items="packageFormatOptions"
            label="Target Formats *"
            :rules="[v => (v && v.length > 0) || 'At least one format is required']"
            multiple
            chips
            density="compact"
          />
        </v-col>
        <v-col cols="12">
          <v-textarea
            v-model="form.description"
            label="Description"
            maxlength="256"
            hint="Maximum 256 characters"
            persistent-hint
            rows="2"
            density="compact"
          />
        </v-col>

        <!-- Assignee: the user and / or user group who work on this DDP in Draft / In Work -->
        <v-col cols="12" class="pb-0">
          <div class="text-subtitle-2 font-weight-bold">Assignee <span class="text-caption text-grey font-weight-regular">(optional)</span></div>
          <div class="text-caption text-grey mb-1">The assignee can work on this DDP while it is in Draft or In Work. They are emailed your instructions when the DDP is In Work.</div>
        </v-col>
        <v-col cols="12" md="6">
          <v-autocomplete
            v-model="form.assigneeUserId"
            :items="assigneeUsers"
            item-title="label"
            item-value="id"
            label="Assignee user"
            prepend-inner-icon="mdi-account-outline"
            clearable
            density="compact"
            no-data-text="No users in this program"
          />
        </v-col>
        <v-col cols="12" md="6">
          <v-autocomplete
            v-model="form.assigneeGroupId"
            :items="assigneeGroups"
            item-title="label"
            item-value="id"
            label="Assignee user group"
            prepend-inner-icon="mdi-account-multiple-outline"
            clearable
            density="compact"
            no-data-text="No Assignee user groups in this program. Create one in User Groups (type Assignee)."
          />
        </v-col>
        <v-col v-if="hasAssignee" cols="12">
          <v-textarea
            v-model="form.assigneeInstructions"
            label="Work instructions for the assignee *"
            :rules="[v => (v || '').trim().length >= 10 || 'Enter the work instructions (at least 10 characters)']"
            maxlength="2000"
            counter
            rows="3"
            density="compact"
            hint="What the assignee should do on this DDP. It is sent to them by email."
            persistent-hint
          />
        </v-col>
      </v-row>
    </v-form>
  </FormDialog>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import axios from 'axios'
import { formOptions, loadFormOptions } from '../composables/useFormOptions'
import { authApi } from '../composables/useAuthApi.js'
import FormDialog from './FormDialog.vue'

const props = defineProps({ dialog: Boolean, loading: Boolean })
const emit = defineEmits(['close', 'submit'])

const formRef = ref(null)

const defaults = {
  title: '', BOE_TDPFilterByParts: '', BOE_TDPReceivingOrganizationName: '',
  BOE_TDPConsumingApplication: '', PackageLevel: '', TDPElements: [],
  formats: [], disclaimer: '', description: '', isReleased: false,
  sourceType: 'Single', contentMode: 'Automatic',
  assigneeUserId: null, assigneeGroupId: null, assigneeInstructions: '',
  plmPlatform: localStorage.getItem('plmPlatform') || '3DX',
  plmServerName: localStorage.getItem('plmServerName') || ''
}

const form = reactive({ ...defaults })

// PLM platform options (loaded from config)
const plmPlatforms = ref([{ key: '3DX', name: '3D Experience - 3DX' }])
const plmServers = ref([])

// Load PLM config: only the environments configured for the current program (X-Program-Id).
// Reloaded each time the dialog opens, so a program switch shows that program's environments.
const programRestricted = ref(false)
async function loadPlmConfig () {
  try {
    const res = await axios.get('/config/server-urls', { headers: { 'X-Program-Id': localStorage.getItem('programId') || '' } })
    if (res.data?.platforms) plmPlatforms.value = res.data.platforms
    mbseServers.value = Array.isArray(res.data?.mbseServers) ? res.data.mbseServers : []
    plmServers.value = (res.data?.urls || []).map(u => {
      const parts = (typeof u === 'string' ? u : '').split('|')
      return parts[0] || ''
    }).filter(Boolean)
    programRestricted.value = !!res.data?.programRestricted
    // Drop selections that are not allowed in this program, then fill the default row
    sources.value = sources.value.filter(s => !s.server || serversFor(s.platform).includes(s.server))
    if (!sources.value.length) sources.value = [defaultSource()]
    if (sources.value[0] && !sources.value[0].server) sources.value[0] = defaultSource()
  } catch { /* ignore */ }
}
onMounted(loadPlmConfig)
watch(() => props.dialog, (open) => { if (open) loadPlmConfig() })

// Assignee candidates: active users and user groups of the current program
const assigneeUsers = ref([])
const assigneeGroups = ref([])
const hasAssignee = computed(() => !!form.assigneeUserId || !!form.assigneeGroupId)
async function loadAssigneeCandidates () {
  try {
    const res = await authApi.get('/packages/assignee-candidates')
    const d = res.data?.data || {}
    assigneeUsers.value = (d.users || []).map(u => ({ id: u.id, label: `${u.name || u.username} (${u.username})` }))
    assigneeGroups.value = (d.groups || []).map(g => ({ id: g.id, label: `${g.name} (${g.memberCount} members)` }))
  } catch { assigneeUsers.value = []; assigneeGroups.value = [] }
}
onMounted(loadAssigneeCandidates)
watch(() => props.dialog, (open) => { if (open) loadAssigneeCandidates() })

// Drop-down choices come from application.properties (vcp.plm.form.*) via /config/form-options
const orgOptions = computed(() => formOptions.filterByOrg)
const receivingOrgOptions = computed(() => formOptions.supplierOrg)
const consumingAppOptions = computed(() => formOptions.consumingApp)
const packageLevelOptions = computed(() => formOptions.packageLevel)
const packageFormatOptions = computed(() => formOptions.targetFormats)
const elementsRequired = computed(() => formOptions.elementsRequired)
onMounted(loadFormOptions)
watch(() => props.dialog, (open) => { if (open) loadFormOptions(true) })

// PLM sources; first row is the default, more rows only for Multi Source
// Login is local-only now, so the default source is the first configured 3DX server
const defaultSource = () => ({ platform: '3DX', server: plmServers.value?.[0] || '' })
const sources = ref([defaultSource()])
// Servers per platform: 3DX from server-urls, MBSE from vcp.plm.mbse.server-urls (via PLMEnvironments)
const mbseServers = ref([])
const serversFor = (platform) => {
  if (platform === '3DX') return plmServers.value
  if (platform === 'MBSE') return mbseServers.value
  return []
}
function addSource () {
  sources.value.push({ platform: '3DX', server: '' })
}
watch(() => form.contentMode, (m) => {
  if (m === 'Automatic' && !sources.value.length) sources.value = [defaultSource()]
})
function removeSource (i) {
  sources.value.splice(i, 1)
  // Closing the last source switches the package to Manual content mode
  if (!sources.value.length) form.contentMode = 'Manual'
}

function resetForm () {
  sources.value = [defaultSource()]
  Object.assign(form, { ...defaults, TDPElements: [], sourceType: 'Single', contentMode: 'Automatic',
    plmPlatform: localStorage.getItem('plmPlatform') || '3DX',
    plmServerName: localStorage.getItem('plmServerName') || '' })
  formRef.value?.reset()
}

const resetAndClose = () => {
  resetForm()
  emit('close')
}

const submit = async () => {
  const { valid } = await formRef.value.validate()
  if (!valid) return

  // Build post data matching original widget processCreateValues
  const payload = {
    data: [{
      type:                             'type_TDP_CollaborationPackage',
      Title:                            form.title,
      description:                      form.description,
      BOE_TDPReceivingOrganizationName: form.BOE_TDPReceivingOrganizationName,
      BOE_TDPFilterByParts:             form.BOE_TDPFilterByParts,
      BOE_TDPConsumingApplication:      form.BOE_TDPConsumingApplication,
      TDP_PackageLevel:                 form.PackageLevel,
      TDP_ExportFormats:                form.formats ? form.formats.toString() : '',
      TDP_IsContentReleased:            String(form.isReleased),
      TDP_Elements_Required:            form.TDPElements ? form.TDPElements.toString() : '',
      TDP_ContextProductId:             '',
      assigneeUserId:                   form.assigneeUserId || '',
      assigneeGroupId:                  form.assigneeGroupId || '',
      assigneeInstructions:             hasAssignee.value ? (form.assigneeInstructions || '').trim() : '',
      sourceType:                       form.sourceType,
      contentMode:                      form.contentMode,
      plmServerName:                    form.contentMode === 'Automatic' ? (sources.value[0]?.server || '') : '',
      sources: form.contentMode === 'Automatic'
        ? JSON.stringify([
            ...(form.sourceType === 'Multi' ? sources.value : sources.value.slice(0, 1))
          ].filter(s => s.server))
        : ''
    }]
  }

  resetForm()
  emit('submit', payload)
}
</script>


