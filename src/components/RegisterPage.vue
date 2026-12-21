<template>
  <v-app>
    <v-main class="register-main">
      <v-row no-gutters style="min-height: 100vh">

        <!-- Left branding panel -->
        <v-col cols="12" md="6" class="left-panel d-flex flex-column justify-center align-center pa-10">
          <SupplierCollabIcon :size="88" class="mb-4" />
          <div class="text-h4 font-weight-bold text-white mb-2">Supplier Collaboration</div>
          <div class="text-body-1 text-white mb-8" style="opacity: .8">Integrated Platform</div>

          <v-divider color="white" style="opacity: .2; width: 60%" class="mb-8" />

          <div class="d-flex flex-column ga-4" style="width: 70%">
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-account-plus</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Create Your Account</div>
                <div class="text-caption text-white" style="opacity: .7">Join The Collaboration Platform</div>
              </div>
            </div>
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-package-variant-closed</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Digital Data Packages</div>
                <div class="text-caption text-white" style="opacity: .7">Manage & Exchnage DDPs</div>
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
              <v-icon color="accent" size="28">mdi-shield-check</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Secure Access</div>
                <div class="text-caption text-white" style="opacity: .7">Role Based Security Access</div>
              </div>
            </div>
          </div>
        </v-col>

        <!-- Right form panel -->
        <v-col cols="12" md="6" class="right-panel d-flex flex-column justify-center align-center pa-10">
          <div style="width: 100%; max-width: 420px">

            <div class="d-flex align-center ga-2 mb-6">
              <v-icon color="primary" size="32">mdi-account-plus</v-icon>
              <div>
                <div class="text-h6 font-weight-bold text-secondary">Create Account</div>
                <div class="text-caption text-medium-emphasis">Register for a new account</div>
              </div>
            </div>

            <v-text-field
              v-model="form.firstName"
              label="First Name"
              prepend-inner-icon="mdi-account"
              density="compact"
              variant="outlined"
              class="mb-3"
              :error-messages="errors.firstName"
            />

            <v-text-field
              v-model="form.lastName"
              label="Last Name"
              prepend-inner-icon="mdi-account"
              density="compact"
              variant="outlined"
              class="mb-3"
              :error-messages="errors.lastName"
            />

            <v-text-field
              v-model="form.email"
              label="Email"
              prepend-inner-icon="mdi-email"
              density="compact"
              variant="outlined"
              class="mb-3"
              type="email"
              :error-messages="errors.email"
            />

            <v-text-field
              v-model="form.username"
              label="Username"
              prepend-inner-icon="mdi-account-circle"
              density="compact"
              variant="outlined"
              class="mb-3"
              :error-messages="errors.username"
            />

            <v-text-field
              v-model="form.password"
              label="Password"
              prepend-inner-icon="mdi-lock"
              :type="showPwd ? 'text' : 'password'"
              density="compact"
              variant="outlined"
              class="mb-3"
              :error-messages="errors.password"
            >
              <template #append-inner>
                <v-icon v-if="passwordsMatch" color="success" size="20" class="mr-2">mdi-check-circle</v-icon>
                <v-icon class="cursor-pointer" @click="showPwd = !showPwd">{{ showPwd ? 'mdi-eye-off' : 'mdi-eye' }}</v-icon>
              </template>
            </v-text-field>

            <PasswordChecklist :password="form.password" />

            <v-text-field
              v-model="form.confirmPassword"
              label="Confirm Password"
              prepend-inner-icon="mdi-lock-check"
              :type="showConfirmPwd ? 'text' : 'password'"
              density="compact"
              variant="outlined"
              class="mb-4"
              :error-messages="errors.confirmPassword"
              @keyup.enter="doRegister"
            >
              <template #append-inner>
                <v-icon v-if="passwordsMatch" color="success" size="20" class="mr-2">mdi-check-circle</v-icon>
                <v-icon v-else-if="passwordsMismatch" color="error" size="20" class="mr-2">mdi-close-circle</v-icon>
                <v-icon class="cursor-pointer" @click="showConfirmPwd = !showConfirmPwd">{{ showConfirmPwd ? 'mdi-eye-off' : 'mdi-eye' }}</v-icon>
              </template>
            </v-text-field>

            <v-select
              v-model="form.roleId"
              :items="availableRoles"
              item-title="label"
              item-value="Id"
              label="Role"
              prepend-inner-icon="mdi-shield-account"
              density="compact"
              variant="outlined"
              class="mb-4"
              hint="Select your role. Defaults to Viewer if not selected."
              persistent-hint
              clearable
            />

            <v-alert
              v-if="registerError"
              type="error"
              variant="tonal"
              density="compact"
              class="mb-4"
              closable
              @click:close="registerError = ''"
            >
              {{ registerError }}
            </v-alert>

            <v-alert
              v-if="registerSuccess"
              type="success"
              variant="tonal"
              density="compact"
              class="mb-4"
            >
              {{ registerSuccess }}
            </v-alert>

            <v-btn
              color="primary"
              variant="flat"
              block
              size="large"
              rounded="lg"
              :loading="loading"
              @click="doRegister"
            >
              <v-icon start>mdi-account-plus</v-icon>Register
            </v-btn>

            <div class="text-center mt-4">
              <span class="text-medium-emphasis text-body-2">Already have an account?</span>
              <router-link to="/login" class="text-primary text-body-2 font-weight-bold ml-1" style="text-decoration: none">
                Sign In
              </router-link>
            </div>

          </div>
        </v-col>

      </v-row>
    </v-main>

    </v-app>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import SupplierCollabIcon from './SupplierCollabIcon.vue'
import { authApi } from '../composables/useAuthApi.js'
import { isPasswordValid } from '../composables/usePasswordRules.js'
import PasswordChecklist from './PasswordChecklist.vue'

const router = useRouter()

const loading = ref(false)
const showPwd = ref(false)
const showConfirmPwd = ref(false)
const registerError = ref('')
const registerSuccess = ref('')
const availableRoles = ref([])

const form = reactive({
  firstName: '',
  lastName: '',
  email: '',
  username: '',
  password: '',
  confirmPassword: '',
  roleId: null
})

// Green tick on both password fields once they match
const passwordsMatch = computed(() => !!form.password && form.password === form.confirmPassword)
// Red X on the confirm field once something is typed that does not match
const passwordsMismatch = computed(() => !!form.confirmPassword && form.password !== form.confirmPassword)

const errors = reactive({
  firstName: '',
  lastName: '',
  email: '',
  username: '',
  password: '',
  confirmPassword: ''
})

function validate() {
  let valid = true
  errors.firstName = form.firstName.trim() ? '' : 'First name is required'
  errors.lastName = form.lastName.trim() ? '' : 'Last name is required'
  errors.email = form.email.trim() ? '' : 'Email is required'
  errors.username = form.username.trim() ? '' : 'Username is required'
  errors.password = form.password ? '' : 'Password is required'

  if (form.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) {
    errors.email = 'Please enter a valid email address'
    valid = false
  }
  if (form.password && !isPasswordValid(form.password)) {
    errors.password = 'Password does not meet all the requirements below'
    valid = false
  }
  if (form.password !== form.confirmPassword) {
    errors.confirmPassword = 'Passwords do not match'
    valid = false
  } else {
    errors.confirmPassword = ''
  }

  if (errors.firstName || errors.lastName || errors.email || errors.username || errors.password) {
    valid = false
  }
  return valid
}

async function doRegister() {
  if (!validate()) return
  loading.value = true
  registerError.value = ''
  registerSuccess.value = ''
  try {
    const res = await authApi.post('/register', {
      firstName: form.firstName,
      lastName: form.lastName,
      email: form.email,
      username: form.username,
      password: form.password,
      roleId: form.roleId || null
    })
    if (res.status === 200 || res.status === 201) {
      registerSuccess.value = res.data?.message || 'Account created successfully. Redirecting to login...'
      setTimeout(() => {
        router.push('/login')
      }, 2000)
    } else {
      registerError.value = res.data?.message || 'Registration failed. Please try again.'
    }
  } catch (e) {
    const msg = e.response?.data?.message || e.response?.data?.error || e.message
    registerError.value = `Registration failed: ${msg}`
  } finally {
    loading.value = false
  }
}

async function loadRoles () {
  try {
    const res = await authApi.get('/roles')
    availableRoles.value = (res.data?.data || []).map(r => ({
      ...r,
      label: r.Name.charAt(0).toUpperCase() + r.Name.slice(1)
    }))
  } catch {
    // Fallback roles if API fails
    availableRoles.value = [
      { Id: 2, Name: 'creator', label: 'Creator'},
      { Id: 3, Name: 'leader', label: 'Leader' },
      { Id: 4, Name: 'viewer', label: 'Viewer' },
      { Id: 0, Name: 'empty', label: ' ' }
    ]
  }
}

onMounted(loadRoles)
</script>

<style scoped>
.register-main {
  background: #f5f7fa;
}
.left-panel {
  background: linear-gradient(160deg, #003c5a 0%, #005685 55%, #54b3d6 100%);
  min-height: 100vh;
}
.right-panel {
  min-height: 100vh;
}
@media (max-width: 959px) {
  .left-panel { min-height: 200px; }
  .right-panel { min-height: unset; }
}

</style>
