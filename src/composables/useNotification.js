import { ref } from 'vue'

export function useNotification() {
  const snackbar = ref({ show: false, message: '', color: 'success' })

  const showSuccess = (message) => {
    snackbar.value = { show: true, message, color: 'success' }
  }

  const showError = (message) => {
    snackbar.value = { show: true, message, color: 'error' }
  }

  const showWarning = (message) => {
    snackbar.value = { show: true, message, color: 'warning' }
  }

  return { snackbar, showSuccess, showError, showWarning }
}
