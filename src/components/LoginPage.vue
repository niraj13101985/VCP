<template>
 
  <v-app>
    
    <v-main class="login-main">
      <v-row no-gutters style="min-height: 100vh">

        <!-- Left branding panel -->
               <v-col cols="12" md="6" class="left-panel d-flex flex-column justify-center align-center pa-10">
          <SupplierCollabIcon :size="88" class="mb-4" />
          <div class="text-h4 font-weight-bold text-white mb-2">Supplier Collaboration</div>
          <div class="text-body-1 text-white mb-8" style="opacity:.8">Integrated Platform</div>

          <v-divider color="white" style="opacity:.2;width:60%" class="mb-8" />

          <div class="d-flex flex-column ga-4" style="width:70%">
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-package-variant-closed</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Digital Data Packages</div>
                <div class="text-caption text-white" style="opacity:.7">Manage & Distribute DDPs</div>
              </div>
            </div>
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-truck-delivery</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Supplier Digital Data Packages</div>
                <div class="text-caption text-white" style="opacity: .7">Manage & Import Supplier DDPs</div>
              </div>
            </div>
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-swap-horizontal</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Exchange Status</div>
                <div class="text-caption text-white" style="opacity:.7">Track Package Exchanges</div>
              </div>
            </div>
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-shield-check</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Secure Access</div>
                <div class="text-caption text-white" style="opacity:.7">Role Based Security Access</div>
              </div>
            </div>
          </div>
        </v-col>

        <!-- Right form panel -->
        <v-col cols="12" md="6" class="right-panel d-flex flex-column justify-center align-center pa-10">
          <div style="width:100%;max-width:420px">

            <div class="d-flex align-center ga-2 mb-6">
              <v-icon color="primary" size="32">mdi-shield-account</v-icon>
              <div>
                <div class="text-h6 font-weight-bold text-secondary">
                  {{ step === 1 ? 'Sign In' : 'Select Security Context' }}
                </div>
                <div class="text-caption text-medium-emphasis">
                  {{ step === 1 ? 'Enter your credentials' : `Signed in as ${form.username}` }}
                </div>
              </div>
            </div>

            <!-- Step 1: Credentials -->
            <template v-if="step === 1">
              <v-text-field
                v-model="form.username"
                label="Username"
                prepend-inner-icon="mdi-account"
                density="compact"
                variant="outlined"
                class="mb-3"
                :error-messages="errors.username"
                :loading="checkingUser"
                autocomplete="username"
                @update:model-value="onUsernameInput"
                @blur="checkUser"
                @keyup.enter="doLogin"
              >
                <template #append-inner>
                  <v-icon v-if="userStatus === 'ACTIVE'" color="success" size="22" title="Username verified">mdi-check-circle</v-icon>
                  <v-icon v-else-if="passwordBlocked" color="error" size="22">mdi-close-circle</v-icon>
                </template>
              </v-text-field>

              <v-text-field
                v-model="form.password"
                label="Password"
                prepend-inner-icon="mdi-lock"
                :type="showPwd ? 'text' : 'password'"
                :append-inner-icon="showPwd ? 'mdi-eye-off' : 'mdi-eye'"
                density="compact"
                variant="outlined"
                class="mb-4"
                :disabled="passwordBlocked"
                :error-messages="errors.password"
                autocomplete="current-password"
                @click:append-inner="showPwd = !showPwd"
                @keyup.enter="doLogin"
              />

              <!-- Account locked after 3 wrong passwords -->
              <v-card v-if="accountLocked" variant="flat" rounded="lg" class="locked-card mb-4">
                <div class="d-flex align-start ga-3 pa-4">
                  <v-icon color="error" size="30">mdi-account-lock</v-icon>
                  <div>
                    <div class="text-subtitle-1 font-weight-bold text-error">Account locked</div>
                    <div class="text-body-2 mt-1">
                      Your account has been locked because the wrong password was entered 3 times.
                    </div>
                    <div class="text-body-2 mt-2">
                      To unlock it, contact a sysadmin, or reset your password. Resetting your password unlocks the account.
                    </div>
                    <v-btn color="error" variant="flat" size="small" rounded="lg" class="mt-3" to="/forgot-password">
                      <v-icon start size="16">mdi-lock-reset</v-icon>Reset Password
                    </v-btn>
                  </div>
                </div>
              </v-card>

              <v-alert v-else-if="userStatus === 'INACTIVE'" type="warning" variant="tonal" density="compact" class="mb-4">
                This account is deactivated. Please contact a sysadmin.
              </v-alert>

              <v-alert v-else-if="loginError" type="error" variant="tonal" density="compact" class="mb-4" closable @click:close="loginError = ''">
                {{ loginError }}
              </v-alert>

              <v-btn color="primary" variant="flat" block size="large" rounded="lg" :loading="loading" :disabled="passwordBlocked" @click="doLogin">
                <v-icon start>mdi-login</v-icon>Sign In
              </v-btn>

              <div class="d-flex justify-space-between align-center mt-4">
                <router-link to="/forgot-password" class="text-primary text-body-2 font-weight-bold" style="text-decoration: none">
                  Forgot Password?
                </router-link>
                <div>
                  <span class="text-medium-emphasis text-body-2">New user?</span>
                  <router-link to="/register" class="text-primary text-body-2 font-weight-bold ml-1" style="text-decoration: none">
                    Register
                  </router-link>
                </div>
              </div>
            </template>

            <!-- Step 2: Security Context -->
            <template v-else>
              <v-select
                v-model="selectedContext"
                :items="securityContexts"
                item-title="label"
                item-value="value"
                label="Security Context"
                prepend-inner-icon="mdi-shield-account"
                density="compact"
                variant="outlined"
                class="mb-4"
                :error-messages="errors.context"
              />

              <v-alert v-if="loginError" type="error" variant="tonal" density="compact" class="mb-4" closable @click:close="loginError = ''">
                {{ loginError }}
              </v-alert>

              <v-btn
                color="primary" variant="flat" block size="large" rounded="lg"
                :loading="loading" :disabled="!selectedContext" @click="proceed"
              >
                <v-icon start>mdi-arrow-right-circle</v-icon>Go to Dashboard
              </v-btn>

            </template>

          </div>

        </v-col>

      </v-row>
    </v-main>

  </v-app>
</template>

<script setup>
// Login is local DB (MS SQL) authentication only.
// 3DX authentication happens on demand per package content search, against the
// PLM environment(s) linked to the package (fresh auth -> search -> logout).
import { ref, reactive, computed } from 'vue'
import { useRouter } from 'vue-router'
import { authApi } from '../composables/useAuthApi.js'
import { clearCurrentProgram } from '../composables/useProgram.js'
import SupplierCollabIcon from './SupplierCollabIcon.vue'

const router = useRouter()
const emit = defineEmits(['logged-in'])

const step             = ref(1)
const loading          = ref(false)
const loginError       = ref('')
const showPwd          = ref(false)
const accountLocked    = ref(false)
// Kept for template compatibility (step 2 is no longer used)
const securityContexts = ref([])
const selectedContext  = ref('')

const form   = reactive({ username: '', password: '' })
const errors = reactive({ username: '', password: '', context: '' })

function validate () {
  errors.username  = form.username.trim() ? '' : 'Username is required'
  errors.password  = form.password        ? '' : 'Password is required'
  return !errors.username && !errors.password
}

// Username check: runs when the username is entered, before the password
const userStatus   = ref('')      // '' (not checked) | ACTIVE | LOCKED | INACTIVE | NOT_FOUND
const checkingUser = ref(false)
let lastChecked = ''
const passwordBlocked = computed(() => ['LOCKED', 'INACTIVE', 'NOT_FOUND'].includes(userStatus.value))

function onUsernameInput () {
  userStatus.value = ''
  accountLocked.value = false
  loginError.value = ''
  errors.username = ''
  lastChecked = ''
}

async function checkUser () {
  const name = form.username.trim()
  if (!name || name === lastChecked) return
  lastChecked = name
  checkingUser.value = true
  try {
    const res = await authApi.post('/login/status', { username: name })
    userStatus.value = res.data?.data?.status || ''
    accountLocked.value = userStatus.value === 'LOCKED'
    if (userStatus.value === 'NOT_FOUND') errors.username = 'No account found for this username'
    if (passwordBlocked.value) form.password = ''
  } catch {
    // Status check is a convenience only: if it fails, the normal sign-in still decides
    userStatus.value = ''
    lastChecked = ''
  } finally {
    checkingUser.value = false
  }
}

async function doLogin () {
  if (!validate()) return
  if (!userStatus.value) await checkUser()
  if (passwordBlocked.value) return
  loading.value    = true
  loginError.value = ''
  accountLocked.value = false
  try {
    const res = await authApi.post('/login', { username: form.username, password: form.password })
    const d = res.data || {}
    if (!d.token) {
      loginError.value = d.error || 'Local authentication failed.'
      return
    }

    const fullName = `${d.user?.firstName || ''} ${d.user?.lastName || ''}`.trim() || form.username

    // Clear any leftover 3DX login-session state from older versions
    ;['spaceUrl', 'passportUrl', 'plmPlatform', 'plmServerName'].forEach(k => localStorage.removeItem(k))

    localStorage.setItem('authToken', d.token)
    if (d.refreshToken) localStorage.setItem('refreshToken', d.refreshToken)
    localStorage.setItem('sessionId', d.sessionId || '')
    localStorage.setItem('username', fullName)
    localStorage.setItem('userFullName', fullName)
    localStorage.setItem('loginUsername', form.username)
    localStorage.setItem('email', d.user?.email || '')
    if (d.user?.role) localStorage.setItem('userRole', d.user.role)
    // Program is chosen after login on the Programs page
    clearCurrentProgram()
    // Marker: 3DX auth is done per search on the package's linked PLM env
    localStorage.setItem('securityContext', 'on-demand')

    emit('logged-in', { username: fullName, email: d.user?.email || '', sessionId: d.sessionId || '' })
    router.push('/programs')
  } catch (e) {
    const msg = e.response?.data?.error || e.response?.data?.message || e.message
    if (e.response?.status === 403 && String(msg).startsWith('ACCOUNT_LOCKED')) {
      accountLocked.value = true
      userStatus.value = 'LOCKED'
      form.password = ''
    } else {
      loginError.value = `Login failed: ${msg}`
    }
  } finally {
    loading.value = false
  }
}

function proceed () { router.push('/programs') }
</script>

<style scoped>
.login-main {
  background: #f5f7fa;
}
.left-panel {
  background: linear-gradient(160deg, #003c5a 0%, #005685 55%, #54b3d6 100%);
  min-height: 100vh; padding-top: 48px; padding-bottom: 40px;
}
.right-panel {
  min-height: 100vh; padding-top: 48px; padding-bottom: 40px;
}
@media (max-width: 959px) {
  .left-panel  { min-height: 200px; }
  .right-panel { min-height: unset; }
}

.locked-card { background: #fef2f2; border: 1px solid #f5c2c0; border-left: 4px solid #e53935; }

.boeing-right-footer {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 16px 0 8px;
  margin-top: auto;
  color: #999;
  font-size: 11px;
}

.boeing-sm-logo {
  height: 16px;
  opacity: 0.5;
  filter: invert(40%) sepia(10%) saturate(500%) hue-rotate(180deg);
}

</style>
