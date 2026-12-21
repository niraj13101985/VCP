<template>
  <div class="ws-root">
    <div class="ws-tabs">
      <v-btn-toggle v-model="tab" mandatory density="compact" rounded="lg" class="ws-toggle">
        <v-btn value="viewer" size="small"><v-icon start size="16">mdi-cube-scan</v-icon>CAD Viewer</v-btn>
        <v-btn value="compare" size="small"><v-icon start size="16">mdi-compare</v-icon>CAD Compare</v-btn>
      </v-btn-toggle>
    </div>
    <div class="ws-body">
      <CadViewerPage v-show="tab === 'viewer'" />
      <CadComparePage v-show="tab === 'compare'" />
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import CadViewerPage from './CadViewerPage.vue'
import CadComparePage from './CadComparePage.vue'

const tab = ref('viewer')
</script>

<style scoped>
.ws-root { display: flex; flex-direction: column; height: calc(100vh - 64px); background: #f0f4f8; }
.ws-tabs { padding: 6px 12px; background:azure; border-bottom: 1px solid #dde3ea; }
.ws-body { flex: 1; min-height: 0; overflow: auto; }
.ws-toggle :deep(.v-btn) { text-transform: none; font-weight: 600; color: #005685; }
.ws-toggle :deep(.v-btn--active) { background: linear-gradient(135deg, #003c5a, #0288d1); color: #fff; }
</style>
