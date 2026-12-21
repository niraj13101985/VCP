<template>
  <v-app>
    <v-main class="forgot-main">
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
                <div class="text-subtitle-2 font-weight-bold text-white">Reset Your Password</div>
                <div class="text-caption text-white" style="opacity: .7">We Will Send You A Recovery Link</div>
              </div>
            </div>
            <div class="d-flex align-center ga-3">
              <v-icon color="accent" size="28">mdi-shield-check</v-icon>
              <div>
                <div class="text-subtitle-2 font-weight-bold text-white">Secure Recovery</div>
                <div class="text-caption text-white" style="opacity: .7">Email Based Password Reset</div>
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
                <div class="text-h6 font-weight-bold text-secondary">Forgot Password</div>
                <div class="text-caption text-medium-emphasis">Enter your details to reset your password</div>
              </div>
            </div>

            <template v-if="!submitted">
              <v-text-field
                v-model="form.email"
                label="Email Address"
                prepend-inner-icon="mdi-email"
                density="compact"
                variant="outlined"
                class="mb-3"
                type="email"
                :error-messages="errors.email"
                :loading="lookingUp"
                :append-inner-icon="emailVerified ? 'mdi-check-circle' : undefined"
                @update:model-value="onEmailInput"
                @blur="lookupEmail"
                @keyup.enter="lookupEmail"
              />

              <v-text-field
                v-model="form.fullName"
                label="Username"
                prepend-inner-icon="mdi-account"
                density="compact"
                variant="outlined"
                class="mb-4 username-locked"
                readonly
                tabindex="-1"
                placeholder="Filled in after the email is verified"
                hint="Looked up from your email address"
                persistent-hint
              />

              <v-alert
                v-if="forgotError"
                type="error"
                variant="tonal"
                density="compact"
                class="mb-4"
                closable
                @click:close="forgotError = ''"
              >
                {{ forgotError }}
              </v-alert>

              <v-btn
                color="primary"
                variant="flat"
                block
                size="large"
                rounded="lg"
                :loading="loading"
                :disabled="!emailVerified"
                @click="doForgotPassword"
              >
                <v-icon start>mdi-email-fast</v-icon>Send Reset Link
              </v-btn>
            </template>

            <template v-else>
              <v-alert type="success" variant="tonal" class="mb-4">
                <div class="font-weight-bold mb-1">Reset link sent</div>
                <div class="text-body-2">
                  If an account exists for <strong>{{ form.email }}</strong>, you will receive a password reset email shortly.
                  Please check your inbox and spam folder.
                </div>
              </v-alert>

              <v-btn
                color="primary"
                variant="flat"
                block
                size="large"
                rounded="lg"
                @click="submitted = false"
              >
                <v-icon start>mdi-refresh</v-icon>Send Again
              </v-btn>
            </template>

            <div class="text-center mt-4">
              <router-link to="/login" class="text-primary text-body-2 font-weight-bold" style="text-decoration: none">
                <v-icon size="16" class="mr-1">mdi-arrow-left</v-icon>Back to Sign In
              </router-link>
            </div>

            <div class="text-center mt-2">
              <span class="text-medium-emphasis text-body-2">Don't have an account?</span>
              <router-link to="/register" class="text-primary text-body-2 font-weight-bold ml-1" style="text-decoration: none">
                Register
              </router-link>
            </div>

          </div>
        </v-col>

      </v-row>
    </v-main>

    </v-app>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import SupplierCollabIcon from './SupplierCollabIcon.vue'

const loading = ref(false)
const submitted = ref(false)
const forgotError = ref('')

const form = reactive({
  email: '',
  username: '',   // real login username, sent to the API
  fullName: ''    // "FirstName LastName", shown in the read-only field
})

const lookingUp = ref(false)
const emailVerified = ref(false)
let lastLookedUp = ''

function onEmailInput () {
  // Any edit invalidates the previous lookup
  emailVerified.value = false
  form.username = ''
  form.fullName = ''
  errors.email = ''
  lastLookedUp = ''
}

async function lookupEmail () {
  const email = form.email.trim()
  if (!email || email === lastLookedUp) return
  if (!validate()) return
  lastLookedUp = email
  lookingUp.value = true
  try {
    const res = await authApi.post('/forgot-password/lookup', { email })
    form.username = res.data?.data?.username || ''
    form.fullName = res.data?.data?.fullName || form.username
    emailVerified.value = true
  } catch (e) {
    emailVerified.value = false
    form.username = ''
    form.fullName = ''
    lastLookedUp = ''
    errors.email = e.response?.status === 404
      ? 'No account found for this email address'
      : (e.response?.data?.error || e.response?.data?.message || 'Could not verify the email. Please try again.')
  } finally {
    lookingUp.value = false
  }
}

const errors = reactive({
  email: ''
})

function validate() {
  errors.email = ''
  if (!form.email.trim()) {
    errors.email = 'Email is required'
    return false
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) {
    errors.email = 'Please enter a valid email address'
    return false
  }
  return true
}

async function doForgotPassword() {
  if (!validate()) return
  if (!emailVerified.value) { await lookupEmail(); if (!emailVerified.value) return }
  loading.value = true
  forgotError.value = ''
  try {
    const res = await authApi.post('/forgot-password', {
      email: form.email,
      username: form.username || undefined
    })
    if (res.status === 200) {
      submitted.value = true
    } else {
      forgotError.value = res.data?.message || 'Request failed. Please try again.'
    }
  } catch (e) {
    const msg = e.response?.data?.message || e.response?.data?.error || e.message
    // For security, don't reveal whether the email exists
    // Show success even on 404 to prevent email enumeration
    if (e.response?.status === 404 || e.response?.status === 200) {
      submitted.value = true
    } else {
      forgotError.value = `Request failed: ${msg}`
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.forgot-main {
  background: #f5f7fa;
}
.left-panel {
  background: linear-gradient(160deg, #003c5a 0%, #005685 55%, #54b3d6 100%);
  min-height: 100vh;
}
.right-panel {
  min-height: 100vh;
}
/* Username is filled in from the email lookup: no click, focus or typing */
.username-locked { pointer-events: none; }
.username-locked :deep(input) { cursor: default; user-select: none; }
@media (max-width: 959px) {
  .left-panel { min-height: 200px; }
  .right-panel { min-height: unset; }
}

</style>
