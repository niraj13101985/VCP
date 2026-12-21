<template>
  <!-- Supplier Collaboration logo: package + two partners + handshake, on a white badge -->
  <span class="sc-icon" :style="{ width: size + 'px', height: size + 'px' }">
    <img :src="src" alt="Supplier Collaboration" :width="inner" :height="inner" />
  </span>
</template>

<script setup>
import { computed } from 'vue'
const props = defineProps({ size: { type: Number, default: 72 } })
const inner = computed(() => Math.round(props.size * 0.8))
// Served from public/ (respects the Vite base path)
const src = import.meta.env.BASE_URL + 'supplier-collab-icon.svg'
</script>

<style scoped>
.sc-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: #fff;
  border-radius: 22%;
  box-shadow: 0 2px 8px rgba(0, 0, 0, .18);
}
.sc-icon img { display: block; }
</style>
