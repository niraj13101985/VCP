<template>
  <div class="pwd-checklist mb-3">
    <div class="pwd-title">Password must contain</div>
    <div v-for="c in checks" :key="c.key" class="pwd-item" :class="{ ok: c.ok }">
      <v-icon size="16" :color="c.ok ? 'success' : 'grey'">{{ c.ok ? 'mdi-check-circle' : 'mdi-circle-outline' }}</v-icon>
      <span>{{ c.label }}</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { passwordChecks } from '../composables/usePasswordRules.js'

const props = defineProps({ password: { type: String, default: '' } })
const checks = computed(() => passwordChecks(props.password))
</script>

<style scoped>
.pwd-checklist { background: #f8fafc; border: 1px solid #e3e8ee; border-radius: 8px; padding: 10px 14px; }
.pwd-title { font-size: 12px; font-weight: 700; color: #003c5a; margin-bottom: 6px; }
.pwd-item { display: flex; align-items: center; gap: 8px; font-size: 12px; color: #777; line-height: 1.9; }
.pwd-item.ok { color: #2e7d32; font-weight: 600; }
</style>
