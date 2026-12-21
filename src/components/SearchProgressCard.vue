<template>
  <v-dialog :model-value="modelValue" max-width="460" persistent :z-index="3600">
    <v-card rounded="lg">
      <v-card-title class="d-flex align-center pa-4" style="background:#005685;color:#fff">
        <v-icon class="mr-2" color="white">{{ platform === 'MBSE' ? 'mdi-sitemap' : 'mdi-cloud-search' }}</v-icon>
        <span class="text-subtitle-1 font-weight-bold">
          {{ phase === 'credentials' ? 'Sign in to ' + platformLabel : (title || 'Searching ' + platformLabel) }}
        </span>
      </v-card-title>

      <!-- Step 1 (non-3DX only): ask for the user's own account -->
      <v-card-text v-if="phase === 'credentials'" class="pt-4">
        <div class="text-body-2 mb-3">
          Enter your <b>{{ platformLabel }}</b> user name and password for server
          <b>{{ server }}</b>. They are used for this search only and are not stored.
        </div>
        <v-text-field
          v-model="username"
          label="User name"
          prepend-inner-icon="mdi-account"
          variant="outlined"
          density="comfortable"
          autocomplete="off"
          autofocus
          hide-details
          class="mb-3"
          @keyup.enter="submit"
        />
        <v-text-field
          v-model="password"
          label="Password"
          prepend-inner-icon="mdi-lock"
          :type="showPassword ? 'text' : 'password'"
          :append-inner-icon="showPassword ? 'mdi-eye-off' : 'mdi-eye'"
          variant="outlined"
          density="comfortable"
          autocomplete="new-password"
          hide-details
          @click:append-inner="showPassword = !showPassword"
          @keyup.enter="submit"
        />
      </v-card-text>

      <!-- Progress steps -->
      <v-card-text v-else class="pt-4">
        <div class="text-body-2 mb-3">
          Server: <b>{{ server }}</b>
        </div>
        <div v-for="s in steps" :key="s.key" class="d-flex align-center mb-3">
          <div style="width:28px" class="d-flex justify-center">
            <v-progress-circular v-if="s.status === 'active'" indeterminate size="20" width="3" color="amber-darken-1" />
            <v-icon v-else-if="s.status === 'done'" color="#4CAF50" size="24">mdi-check-circle</v-icon>
            <v-icon v-else-if="s.status === 'error'" color="#F44336" size="24">mdi-close-circle</v-icon>
            <v-icon v-else color="grey-lighten-1" size="22">mdi-circle-outline</v-icon>
          </div>
          <span
            class="ml-2 text-body-2"
            :style="{ fontWeight: s.status === 'active' || s.status === 'error' ? 600 : 400,
                      color: s.status === 'error' ? '#F44336' : (s.status === 'pending' ? '#9e9e9e' : '#222') }"
          >{{ s.label }}</span>
        </div>
        <v-alert v-if="error" type="error" variant="tonal" density="compact" class="mt-2" rounded="lg">{{ error }}</v-alert>
      </v-card-text>

      <v-card-actions v-if="phase === 'credentials'" class="px-4 pb-4">
        <v-spacer />
        <v-btn variant="text" @click="cancel">Cancel</v-btn>
        <v-btn color="primary" variant="flat" :disabled="!username.trim() || !password" @click="submit">OK</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  phase: { type: String, default: 'progress' },       // 'credentials' | 'progress'
  platform: { type: String, default: '3DX' },         // '3DX' | 'MBSE'
  server: { type: String, default: '' },
  steps: { type: Array, default: () => [] },          // [{ key, label, status: pending|active|done|error }]
  error: { type: String, default: '' },
  title: { type: String, default: '' }                // heading while steps run; default is "Searching <platform>"
})
const emit = defineEmits(['submit', 'cancel'])

const username = ref('')
const password = ref('')
const showPassword = ref(false)

const platformLabel = computed(() => props.platform === 'MBSE' ? 'MBSE / Cameo' : '3DX')

// Never keep typed credentials after the card closes
watch(() => props.modelValue, (open) => {
  if (!open) { username.value = ''; password.value = ''; showPassword.value = false }
})

function submit () {
  if (!username.value.trim() || !password.value) return
  emit('submit', { username: username.value.trim(), password: password.value })
  password.value = ''
}
function cancel () { emit('cancel') }
</script>
