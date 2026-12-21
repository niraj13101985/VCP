<template>
  <v-snackbar
    :model-value="snackbar.show"
    :color="snackbar.color"
    :timeout="4000"
    location="top right"
    rounded="pill"
    @update:model-value="$emit('close')"
  >
    <v-icon start>
      {{ snackbar.color === 'success' ? 'mdi-check-circle'
       : snackbar.color === 'error'   ? 'mdi-alert-circle'
       : 'mdi-information' }}
    </v-icon>
    {{ snackbar.message }}
    <template #actions>
      <v-btn variant="text" @click="$emit('close')">Close</v-btn>
    </template>
  </v-snackbar>
</template>

<script setup>
defineProps({ snackbar: { type: Object, required: true } })
defineEmits(['close'])
</script>
