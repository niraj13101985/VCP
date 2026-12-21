<template>
  <v-dialog :model-value="modelValue" max-width="760" @update:model-value="$emit('update:modelValue', $event)">
    <v-card rounded="lg">
      <v-card-title class="pa-4 dlg-head d-flex align-center">
        <v-icon class="mr-2" color="white">mdi-shield-account</v-icon>
        <span>{{ groupName }}</span>
        <v-chip size="small" color="white" variant="outlined" class="ml-2">{{ members.length }} sysadmin{{ members.length !== 1 ? 's' : '' }}</v-chip>
        <v-spacer />
        <v-btn icon size="small" variant="text" color="white" @click="$emit('update:modelValue', false)"><v-icon>mdi-close</v-icon></v-btn>
      </v-card-title>

      <v-card-text class="pa-4">
        <div class="text-body-2 mb-3">
          Members of this group get the email when a program has been <strong>Inactive for {{ purgeAfterDays }} days</strong>,
          and only they can <strong>approve (purge)</strong>, <strong>reject (never purge)</strong> or <strong>extend</strong> a purge request.
          Only sysadmin users can be added. The group always keeps at least one active sysadmin.
        </div>

        <div class="d-flex align-center ga-2 mb-2">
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
            label="Search a sysadmin by name or email"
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
        <div class="text-caption text-grey mb-2">The search lists active users; adding a user who is not a sysadmin is refused.</div>
        <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mb-2" closable @click:close="error = ''">{{ error }}</v-alert>

        <v-progress-linear v-if="loading" indeterminate color="primary" height="2" class="mb-2" />
        <table class="tbl">
          <thead><tr><th>Name</th><th>Username</th><th>Email</th><th>Role</th><th>Added</th><th></th></tr></thead>
          <tbody>
            <tr v-if="!loading && !members.length"><td colspan="6" class="text-center pa-4 text-grey">No members. Emails go to all sysadmins until you add one.</td></tr>
            <tr v-for="m in members" :key="m.UserId" :class="{ 'row-off': !m.IsActive || m.Role !== 'sysadmin' }">
              <td class="font-weight-bold">{{ fullName(m) }}</td>
              <td>{{ m.Username }}</td>
              <td class="text-grey">{{ m.Email || 'no email - will not receive mail' }}</td>
              <td>
                <v-chip size="x-small" label :color="m.Role === 'sysadmin' ? 'primary' : 'error'">{{ m.Role }}</v-chip>
                <div v-if="m.Role !== 'sysadmin' || !m.IsActive" class="text-caption text-error">not counted</div>
              </td>
              <td style="font-size:11px;white-space:nowrap">{{ fmtDate(m.AddedAt) }}<div class="text-grey">{{ m.AddedBy }}</div></td>
              <td>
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
import { ref, watch } from 'vue'
import { authApi } from '../composables/useAuthApi.js'

const props = defineProps({ modelValue: Boolean, purgeAfterDays: { type: Number, default: 180 } })
const emit = defineEmits(['update:modelValue', 'changed'])

const groupName = ref('Program-Purge-Approvers')
const members = ref([])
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
  loading.value = true; error.value = ''
  try {
    const res = await authApi.get('/purge-approvers')
    groupName.value = res.data?.data?.groupName || groupName.value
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
    await authApi.post('/purge-approvers', { userId: selectedUser.value.Id })
    selectedUser.value = null; userSearch.value = ''; userResults.value = []
    await load(); emit('changed')
  } catch (e) { error.value = errMsg(e) }
  finally { saving.value = false }
}

async function removeUser (m) {
  if (!(await showConfirm(`Remove ${fullName(m)} from ${groupName.value}? They will stop getting purge emails and can no longer decide purges.`, { title: 'Remove approver', okText: 'Remove' }))) return
  removing.value = m.UserId; error.value = ''
  try {
    await authApi.delete(`/purge-approvers/${m.UserId}`)
    await load(); emit('changed')
  } catch (e) { error.value = errMsg(e) }
  finally { removing.value = '' }
}

watch(() => props.modelValue, open => { if (open) load() }, { immediate: true })
</script>

<style scoped>
.dlg-head { background: linear-gradient(135deg, #7f1d1d, #b91c1c); color: white; }
.tbl { width: 100%; border-collapse: collapse; font-size: 13px; }
.tbl thead th { background: #fafbfc; border-bottom: 1px solid #e8e8e8; padding: 8px 10px; text-align: left; font-size: 11px; font-weight: 700; text-transform: uppercase; color: #888; }
.tbl tbody td { padding: 8px 10px; border-bottom: 1px solid #f4f4f5; vertical-align: middle; }
.row-off { opacity: .6; }
</style>
