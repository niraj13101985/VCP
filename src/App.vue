<template>
  <router-view />
  <AppDialogHost />
</template>

<script setup>
// App.vue is a thin shell — routing handles login/register/forgot-password/dashboard.
// AppDialogHost renders the shared message cards (see composables/useDialog.js).
import AppDialogHost from './components/AppDialogHost.vue'
</script>
