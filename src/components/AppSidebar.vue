<template>
  <div class="sidebar" :class="{ collapsed: !open, floating: !drawer && hovered }" @mouseenter="hovered = true" @mouseleave="hovered = false">

    <div class="sidebar-header">
      <SupplierCollabIcon :size="28" class="sidebar-logo" />
      <span v-if="open" class="sidebar-title">Supplier Collaboration</span>
    </div>

    

    <nav class="sidebar-nav">
      <button
        v-for="item in navItems"
        :key="item.id"
        type="button"
        class="nav-btn"
        :class="{ active: activeNav === item.id }"
        @click="emit('navigate', item.id)"
      >
        <span :class="`mdi ${item.icon} nav-icon`" />
        <span v-if="open" class="nav-label">{{ item.title }}</span>
      </button>
    </nav>

    <!-- Company footer -->
    <div class="sidebar-footer">
      <img v-if="open" src="/kplmLogo/kplm-logo.svg" alt="KPLM Solutions Pvt Ltd" class="company-logo" />
      <span v-if="open" class="copyright-text">© {{ new Date().getFullYear() }} KPLM Solutions Pvt Ltd. All rights reserved.</span>
      <span v-else class="mdi mdi-airplane copyright-icon" />
    </div>

  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import SupplierCollabIcon from './SupplierCollabIcon.vue'
import { useRbac } from '../composables/useRbac.js'

const { can } = useRbac()

const props = defineProps({
  drawer:    { type: Boolean, default: true },
  activeNav: { type: String,  default: '' }
})

// Collapsed sidebar opens as an overlay while the mouse is over it (page content does not move)
const hovered = ref(false)
const open = computed(() => props.drawer || hovered.value)

const emit = defineEmits(['navigate'])

const isAdmin = computed(() => {
  const role = localStorage.getItem('userRole')
  return role === 'admin' || role === 'sysadmin'
})

const baseNavItems = [
  { id: 'dashboard',     icon: 'mdi-view-dashboard',       title: 'Dashboard' },
  { id: 'packages',      icon: 'mdi-package-variant',      title: 'Packages' },
  { id: 'exchange',      icon: 'mdi-swap-horizontal',      title: 'Exchanged' },
  { id: 'supplierInbox', icon: 'mdi-inbox-arrow-down',     title: 'Supplier Inbox' },
  { id: 'cameoGraph',    icon: 'mdi-graph-outline',        title: 'MBSE Graph' }
]

const has3DXAccess = computed(() => {
  const sc = localStorage.getItem('securityContext') || ''
  return sc !== '' && sc !== 'local-only'
})

const canSeeGroups = computed(() => {
  const role = localStorage.getItem('userRole')
  return ['admin', 'sysadmin', 'creator', 'leader'].includes(role)
})

const navItems = computed(() => {
  const items = [...baseNavItems]
  // Generate 3DXML/STEP moved into Package Details > Contents (per part, on the part's 3DX env)
  if (has3DXAccess.value) {
    // Add CAD Viewer after MBSE Graph
    const afterMbse = items.findIndex(i => i.id === 'cameoGraph')
    const cadItems = [
      { id: 'cadViewer', icon: 'mdi-cube-scan', title: 'CAD Viewer & Compare' }
    ]
    if (afterMbse >= 0) items.splice(afterMbse + 1, 0, ...cadItems)
    else items.push(...cadItems)
  }
  if (canSeeGroups.value) {
    items.push({ id: 'userGroups', icon: 'mdi-account-multiple', title: 'User Groups' })
  }
  if (['admin', 'sysadmin', 'leader'].includes(localStorage.getItem('userRole'))) {
    items.push({ id: 'exceptions', icon: 'mdi-alert-decagram-outline', title: 'Exceptions' })
  }
  if (can('analytics.view')) {
    items.push({ id: 'analytics', icon: 'mdi-chart-box-outline', title: 'Analytics' })
  }
  if (isAdmin.value) {
    items.push({ id: 'vcpPrevillage', icon: 'mdi-shield-lock', title: 'App Privileges' })
  }
  return items
})
</script>

<style scoped>
.sidebar {
  position: fixed;
  top: 56px;
  left: 0;
  width: 260px;
  height: calc(100vh - 56px);
  color: #fff;
  background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%);
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  overflow-x: hidden;
  z-index: 200;
  isolation: isolate;
  transition: width 0.3s ease;
  flex-shrink: 0;
}

.sidebar.floating { box-shadow: 6px 0 24px rgba(0,0,0,.28); }
.sidebar.collapsed {
  width: 56px;
}

.sidebar-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  color: #fff;
  background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%);
  font-weight: 700;
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
}

.sidebar-logo {
  flex-shrink: 0;
  margin-left: -2px;
}

.sidebar-title {
  overflow: hidden;
  text-overflow: ellipsis;
}

.sidebar-divider {
  height: 1px;
  background: rgba(255,255,255,0.15);
  margin: 0 12px 6px;
  flex-shrink: 0;
}

.sidebar-nav {
  display: flex;
  flex-direction: column;
  padding: 4px 8px;
  gap: 6px;
  overflow-y: auto;
  overflow-x: hidden;
}

.nav-btn {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 9px 10px;
  background: transparent;
  border: none;
  border-radius: 6px;
  color: rgba(255,255,255,0.72);
  background: linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%);
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
  text-align: left;
  transition: background 0.15s, color 0.15s;
  pointer-events: auto;
}

.nav-btn:hover {
  background: rgba(255,255,255,0.1);
  color: #fff;
}

.nav-btn.active {
  background: rgba(84,179,214,0.3);
  color: #fff;
  font-weight: 600;
}

.nav-icon {
  font-size: 18px;
  flex-shrink: 0;
  pointer-events: none; /* prevent icon from swallowing the click */
}

.nav-label {
  pointer-events: none;
}

.sidebar-footer {
  margin-top: auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  border-top: 1px solid rgba(255,255,255,0.15);
  flex-shrink: 0;
  background: rgba(0,0,0,0.12);
}
.company-logo { height: 28px; opacity: 0.9; filter: brightness(1.3); }
.copyright-text { font-size: 10px; color: rgba(255,255,255,0.65); text-align: center; line-height: 1.3; }
.copyright-icon { font-size: 18px; color: rgba(255,255,255,0.5); }

</style>
