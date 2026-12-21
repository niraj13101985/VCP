<template>
  <v-dialog :model-value="modelValue" max-width="720" @update:model-value="$emit('update:modelValue', $event)">
    <v-card rounded="lg">
      <v-card-title class="pa-4 dlg-head d-flex align-center">
        <v-icon class="mr-2" color="white">mdi-account-group</v-icon>
        <span>{{ groupName || (program?.Name + '-User-Group') }}</span>
        <v-chip size="small" color="white" variant="outlined" class="ml-2">{{ members.length }} user{{ members.length !== 1 ? 's' : '' }}</v-chip>
        <v-spacer />
        <v-btn icon size="small" variant="text" color="white" @click="$emit('update:modelValue', false)"><v-icon>mdi-close</v-icon></v-btn>
      </v-card-title>

      <v-card-text class="pa-4">
        <div class="text-caption text-grey mb-3">
          Members of this group can open <strong>{{ program?.Name }}</strong>. Removing a user takes away their access.
        </div>

        <!-- Add user (sysadmin only) -->
        <div v-if="canManage" class="d-flex align-center ga-2 mb-2">
          <v-autocomplete
            v-model="selectedUser"
            v-model:search="userSearch"
            :items="userResults"
            :loading="searching"
            :item-title="u => `${fullName(u)} · ${u.Email || u.Username}`"
            item-value="Id"
            return-object
            no-filter
            hide-no-data
            clearable
            label="Search user by name or email"
            prepend-inner-icon="mdi-account-search"
            density="compact"
            variant="outlined"
            hide-details
            @update:search="onSearch"
          />
          <v-btn color="primary" variant="flat" :disabled="!selectedUser" :loading="saving" @click="addUser">
            <v-icon start size="16">mdi-account-plus</v-icon>Add
          </v-btn>
        </div>
        <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mb-2" closable @click:close="error = ''">{{ error }}</v-alert>

        <v-progress-linear v-if="loading" indeterminate color="primary" height="2" class="mb-2" />
        <table class="tbl">
          <thead><tr><th>Name</th><th>Username</th><th>Email</th><th>Role</th><th>Added</th><th v-if="canManage"></th></tr></thead>
          <tbody>
            <tr v-if="!loading && !members.length"><td :colspan="canManage ? 6 : 5" class="text-center pa-4 text-grey">No users in this group yet.</td></tr>
            <tr v-for="m in members" :key="m.UserId">
              <td class="font-weight-bold">{{ fullName(m) }}</td>
              <td>{{ m.Username }}</td>
              <td class="text-grey">{{ m.Email || '—' }}</td>
              <td><v-chip size="x-small" label>{{ m.Role }}</v-chip></td>
              <td style="font-size:11px;white-space:nowrap">{{ fmtDate(m.AddedAt) }}<div class="text-grey">{{ m.AddedBy }}</div></td>
              <td v-if="canManage">
                <v-btn icon size="x-small" variant="text" color="error" title="Remove" :loading="removing === m.UserId" @click="removeUser(m)">
                  <v-icon size="16">mdi-account-remove</v-icon>
                </v-btn>
              </td>
            </tr>
          </tbody>
        </table>
      </v-card-text>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { showConfirm } from '../composables/useDialog.js'
import { ref, watch, computed } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

const props = defineProps({ modelValue: Boolean, program: Object })
const emit = defineEmits(['update:modelValue', 'changed'])

const canManage = computed(() => localStorage.getItem('userRole') === 'sysadmin')
const members = ref([])
const groupName = ref('')
const loading = ref(false)
const saving = ref(false)
const removing = ref('')
const error = ref('')
const selectedUser = ref(null)
const userSearch = ref('')
const userResults = ref([])
const searching = ref(false)
let searchTimer = null

function fullName (u) { return `${u.FirstName || ''} ${u.LastName || ''}`.trim() || u.Username || '' }
function fmtDate (d) { if (!d) return '—'; try { return new Date(d).toLocaleString('en-US', { year: 'numeric', month: 'short', day: 'numeric' }) } catch { return d } }
function errMsg (e) { return e.response?.data?.error || e.response?.data?.message || e.message }

async function load () {
  if (!props.program?.Id) return
  loading.value = true; error.value = ''
  try {
    const res = await authApi.get(`/programs/${props.program.Id}/members`)
    groupName.value = res.data?.data?.groupName || ''
    members.value = res.data?.data?.members || []
  } catch (e) { error.value = errMsg(e) }
  finally { loading.value = false }
}

function onSearch (q) {
  clearTimeout(searchTimer)
  if (!q || q.length < 2) { userResults.value = []; return }
  searchTimer = setTimeout(async () => {
    searching.value = true
    try {
      const res = await authApi.get('/users/search', { params: { q } })
      const ids = new Set(members.value.map(m => String(m.UserId).toLowerCase()))
      userResults.value = (res.data?.data || []).filter(u => !ids.has(String(u.Id).toLowerCase()))
    } catch { userResults.value = [] }
    finally { searching.value = false }
  }, 300)
}

async function addUser () {
  if (!selectedUser.value) return
  saving.value = true; error.value = ''
  try {
    await authApi.post(`/programs/${props.program.Id}/members`, { userId: selectedUser.value.Id })
    selectedUser.value = null; userSearch.value = ''; userResults.value = []
    await load(); emit('changed')
  } catch (e) { error.value = errMsg(e) }
  finally { saving.value = false }
}

async function removeUser (m) {
  if (!(await showConfirm(`Remove ${fullName(m)} from ${groupName.value}? They will lose access to ${props.program?.Name}.`, { title: 'Remove user', okText: 'Remove' }))) return
  removing.value = m.UserId; error.value = ''
  try {
    await authApi.delete(`/programs/${props.program.Id}/members/${m.UserId}`)
    await load(); emit('changed')
  } catch (e) { error.value = errMsg(e) }
  finally { removing.value = '' }
}

watch(() => [props.modelValue, props.program?.Id], ([open]) => { if (open) load() }, { immediate: true })
</script>

<style scoped>
.dlg-head { background: linear-gradient(135deg, #003c5a, #005685); color: white; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 8px 10px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; color: #888; }
.tbl tbody td { padding: 8px 10px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
</style>
