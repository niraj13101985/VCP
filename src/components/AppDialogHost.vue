<template>
  <v-dialog :model-value="dialogState.show" persistent max-width="440" :z-index="10000"
            @keydown.esc="onCancel" @keydown.enter="onOk">
    <v-card rounded="lg" class="text-center pa-6">
      <v-avatar :color="meta.color" size="64" class="mb-4">
        <v-icon size="36" color="white">{{ meta.icon }}</v-icon>
      </v-avatar>
      <div class="text-h6 font-weight-bold mb-2">{{ dialogState.title }}</div>
      <div class="text-body-2 text-grey-darken-1 mb-5 dlg-msg">{{ dialogState.message }}</div>
      <div class="d-flex ga-2">
        <v-btn v-if="dialogState.confirm" variant="outlined" rounded="lg" class="flex-grow-1" @click="onCancel">
          {{ dialogState.cancelText }}
        </v-btn>
        <v-btn :color="meta.color" variant="flat" rounded="lg" class="flex-grow-1" autofocus @click="onOk">
          {{ dialogState.okText }}
        </v-btn>
      </div>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { computed } from 'vue'
import { dialogState, closeDialog } from '../composables/useDialog.js'

const META = {
  info: { color: 'primary', icon: 'mdi-information-outline' },
  success: { color: 'success', icon: 'mdi-check-circle-outline' },
  warning: { color: 'warning', icon: 'mdi-alert-outline' },
  error: { color: 'error', icon: 'mdi-alert-circle-outline' }
}
const meta = computed(() => META[dialogState.type] || META.info)
const onOk = () => closeDialog(true)
const onCancel = () => closeDialog(false)
</script>

<style scoped>
.dlg-msg { white-space: pre-line; word-break: break-word; }
</style>
