<template>
  <v-app>
    <v-main class="reset-main">
      <v-row no-gutters style="min-height: 100vh">

        <!-- Left branding panel -->
        <v-col cols="12" md="6" class="left-panel d-flex flex-column justify-center align-center pa-10">
          <SupplierCollabIcon :size="88" class="mb-4" />
          <div class="text-h4 font-weight-bold text-white mb-2">Supplier Collaboration</div>
          <div class="text-body-1 text-white mb-8" style="opacity: .8">Integrated Platform</div>

          <v-divider color="white" style="opacity: .2; width: 60%" class="mb-8" />

          <div class="d-flex flex-column ga-4" style="width: 70%">
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-lock-reset</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Set New Password</div>
                <div class="text-caption text-white" style="opacity: .7">Choose a strong password</div>
              </div>
            </div>
          </div>
        </v-col>

        <!-- Right form panel -->
        <v-col cols="12" md="6" class="right-panel d-flex flex-column justify-center align-center pa-10">
          <div style="width: 100%; max-width: 420px">

            <div class="d-flex align-center ga-2 mb-6">
              <v-icon color="primary" size="32">mdi-lock-reset</v-icon>
              <div>
                <div class="text-h6 font-weight-bold text-secondary">Reset Password</div>
                <div class="text-caption text-medium-emphasis">Enter your new password below</div>
              </div>
            </div>

            <template v-if="!success">
              <v-text-field
                v-model="form.password"
                label="New Password"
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
                label="Confirm New Password"
                prepend-inner-icon="mdi-lock-check"
                :type="showConfirmPwd ? 'text' : 'password'"
                density="compact"
                variant="outlined"
                class="mb-4"
                :error-messages="errors.confirmPassword"
                @keyup.enter="doReset"
              >
                <template #append-inner>
                  <v-icon v-if="passwordsMatch" color="success" size="20" class="mr-2">mdi-check-circle</v-icon>
                  <v-icon v-else-if="passwordsMismatch" color="error" size="20" class="mr-2">mdi-close-circle</v-icon>
                  <v-icon class="cursor-pointer" @click="showConfirmPwd = !showConfirmPwd">{{ showConfirmPwd ? 'mdi-eye-off' : 'mdi-eye' }}</v-icon>
                </template>
              </v-text-field>

              <v-alert
                v-if="resetError"
                type="error"
                variant="tonal"
                density="compact"
                class="mb-4"
                closable
                @click:close="resetError = ''"
              >
                {{ resetError }}
              </v-alert>

              <v-btn
                color="primary"
                variant="flat"
                block
                size="large"
                rounded="lg"
                :loading="loading"
                @click="doReset"
              >
                <v-icon start>mdi-check-circle</v-icon>Reset Password
              </v-btn>
            </template>

            <template v-else>
              <v-alert type="success" variant="tonal" class="mb-4">
                <div class="font-weight-bold mb-1">Password reset successful</div>
                <div class="text-body-2">You can now sign in with your new password.</div>
              </v-alert>

              <v-btn
                color="primary"
                variant="flat"
                block
                size="large"
                rounded="lg"
                @click="$router.push('/login')"
              >
                <v-icon start>mdi-login</v-icon>Go to Sign In
              </v-btn>
            </template>

            <div class="text-center mt-4">
              <router-link to="/login" class="text-primary text-body-2 font-weight-bold" style="text-decoration: none">
                <v-icon size="16" class="mr-1">mdi-arrow-left</v-icon>Back to Sign In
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
import { useRoute } from 'vue-router'
import SupplierCollabIcon from './SupplierCollabIcon.vue'
import { authApi } from '../composables/useAuthApi.js'
import { isPasswordValid } from '../composables/usePasswordRules.js'
import PasswordChecklist from './PasswordChecklist.vue'

const route = useRoute()

const loading = ref(false)
const success = ref(false)
const showPwd = ref(false)
const showConfirmPwd = ref(false)
const resetError = ref('')
const token = ref('')

const form = reactive({
  password: '',
  confirmPassword: ''
})

// Green tick on both password fields once they match
const passwordsMatch = computed(() => !!form.password && form.password === form.confirmPassword)
// Red X on the confirm field once something is typed that does not match
const passwordsMismatch = computed(() => !!form.confirmPassword && form.password !== form.confirmPassword)

const errors = reactive({
  password: '',
  confirmPassword: ''
})

onMounted(() => {
  token.value = route.query.token || ''
  if (!token.value) {
    resetError.value = 'Invalid or missing reset token. Please request a new password reset.'
  }
})

function validate () {
  let valid = true
  errors.password = ''
  errors.confirmPassword = ''

  if (!form.password) {
    errors.password = 'Password is required'
    valid = false
  } else if (!isPasswordValid(form.password)) {
    errors.password = 'Password does not meet all the requirements below'
    valid = false
  }

  if (form.password !== form.confirmPassword) {
    errors.confirmPassword = 'Passwords do not match'
    valid = false
  }

  return valid
}

async function doReset () {
  if (!validate()) return
  if (!token.value) {
    resetError.value = 'Invalid or missing reset token.'
    return
  }

  loading.value = true
  resetError.value = ''
  try {
    const res = await authApi.post('/reset-password', {
      token: token.value,
      password: form.password
    })
    if (res.status === 200) {
      success.value = true
    } else {
      resetError.value = res.data?.error || 'Password reset failed.'
    }
  } catch (e) {
    const msg = e.response?.data?.error || e.response?.data?.message || e.message
    resetError.value = msg
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.reset-main {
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
