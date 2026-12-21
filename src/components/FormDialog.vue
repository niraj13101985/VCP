<template>
  <v-dialog
    :model-value="dialog"
    :max-width="maxWidth"
    persistent
    scrollable
    :z-index="2500"
    @update:model-value="$emit('close')"
  >
    <v-card rounded="lg">
      <v-toolbar :color="color" density="compact" flat>
        <v-icon class="ml-3" color="white">{{ icon }}</v-icon>
        <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">
          {{ title }}
        </v-toolbar-title>
        <v-spacer />
        <v-btn icon color="white" size="small" @click="$emit('close')">
          <v-icon>mdi-close</v-icon>
        </v-btn>
      </v-toolbar>

      <v-card-text class="pa-5" style="max-height: 65vh; overflow-y: auto">
        <slot />
      </v-card-text>

      <v-divider />

      <v-card-actions class="pa-4">
        <v-spacer />
        <v-btn variant="outlined" @click="$emit('close')">Cancel</v-btn>
        <v-btn
          color="primary"
          variant="flat"
          :loading="loading"
          @click="$emit('submit')"
        >
          <v-icon start>mdi-check</v-icon>{{ submitText }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
defineProps({
  dialog:     { type: Boolean, default: false },
  title:      { type: String,  default: 'Form' },
  maxWidth:   { type: String,  default: '600px' },
  loading:    { type: Boolean, default: false },
  color:      { type: String,  default: 'secondary' },
  icon:       { type: String,  default: 'mdi-form-select' },
  submitText: { type: String,  default: 'Submit' }
})

defineEmits(['close', 'submit'])
</script>
