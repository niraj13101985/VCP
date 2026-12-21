/**
 * Frontend RBAC — loads permissions from DB via API.
 * Falls back to defaults if API unavailable.
 */
import { ref, computed } from 'vue'
import { authApi } from './useAuthApi.js'

// Default permissions (fallback)
const DEFAULT_PERMS = {
  'package.view':            ['admin','sysadmin','creator','leader','viewer'],
  'package.create':          ['admin','creator','leader'],
  'package.edit':            ['admin','sysadmin','creator','leader'],
  'package.edit.any':        ['admin'],
  'package.delete':          ['admin','sysadmin','creator','leader'],
  'package.upload':          ['admin','creator','leader'],
  'package.contents':        ['admin','creator','leader'],
  'package.promote':         ['admin','creator','leader'],
  'package.demote':          ['admin','sysadmin','leader'],
  'package.demote.released': ['admin','sysadmin'],
  'package.obsolete':        ['admin'],
  'package.revise':          ['admin','sysadmin','creator','leader'],
  'package.compare':         ['admin','sysadmin','creator','leader','viewer'],
  'package.transition':      ['admin','sysadmin','creator','leader'],
  'package.export':          ['admin','sysadmin','creator','leader'],
  'route.create':            ['admin','sysadmin','creator','leader'],
  'route.approve':           ['admin','sysadmin','leader'],
  'route.cancel':            ['admin','sysadmin','leader'],
  'supplier.view':           ['admin','sysadmin','creator','leader','viewer'],
  'supplier.create':         ['admin','creator','leader'],
  'supplier.edit':           ['admin','sysadmin','creator','leader'],
  'supplier.edit.review':    ['admin','sysadmin','creator','leader'],
  'supplier.upload':         ['admin','sysadmin','creator','leader'],
  'supplier.download':       ['admin','sysadmin','creator','leader','viewer'],
  'supplier.review':         ['admin','sysadmin','leader'],
  'supplier.import':         ['admin','sysadmin','creator','leader'],
  'supplier.compare':        ['admin','sysadmin','creator','leader','viewer'],
  'supplier.delete':         ['admin','sysadmin','creator','leader'],
  'user.view':               ['admin','sysadmin'],
  'user.edit.role':          ['admin','sysadmin'],
  'user.edit.status':        ['admin','sysadmin'],
  'user.delete':             ['sysadmin'],
  'user.manage.rbac':        ['admin','sysadmin'],
  'group.view':              ['admin','sysadmin','creator','leader'],
  'group.create':            ['admin','creator','leader'],
  'group.edit':              ['admin','sysadmin','creator','leader'],
  'group.status':            ['admin','sysadmin'],
  'group.delete':            ['admin','sysadmin'],
  'analytics.view':          ['admin','sysadmin','creator','leader'],
  // The assignee of a DDP (Draft / In Work only). A sysadmin switches these on or off in the RBAC screen.
  'assignee.edit':           ['assignee'],
  'assignee.upload':         ['assignee'],
  'assignee.contents':       ['assignee'],
  'assignee.promote':        ['assignee'],
  'assignee.demote':         ['assignee']
}

// Singleton: loaded once, shared across all components
const permissions = ref({ ...DEFAULT_PERMS })
let loaded = false

async function loadPermissions () {
  if (loaded) return
  try {
    const res = await authApi.get('/permissions')
    if (res.data?.data) {
      permissions.value = res.data.data
      loaded = true
    }
  } catch {
    // Use defaults
  }
}

// Load on first import
loadPermissions()

export function useRbac () {
  const role = computed(() => localStorage.getItem('userRole') || 'viewer')

  function can (permission) {
    const allowed = permissions.value[permission]
    if (!allowed) return false
    return allowed.includes(role.value)
  }

  // True when the permission is switched on for the DDP assignee (RBAC role "assignee")
  function canAssignee (permission) {
    return (permissions.value[permission] || []).includes('assignee')
  }

  function isAdmin () { return role.value === 'admin' || role.value === 'sysadmin' }

  // Reload from DB (after admin updates)
  async function reloadPermissions () {
    loaded = false
    await loadPermissions()
  }

  return { role, can, canAssignee, isAdmin, permissions, reloadPermissions }
}
