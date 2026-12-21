import { reactive } from 'vue'

/**
 * App-wide message cards (replaces the browser alert() / confirm()).
 *   await showAlert('Text', { title, type })          -> resolves when the user presses OK
 *   if (await showConfirm('Text', { title, ... }))    -> true = confirmed, false = cancelled
 * type: 'info' | 'success' | 'warning' | 'error'
 * Rendered by <AppDialogHost /> (mounted once in App.vue).
 */
export const dialogState = reactive({
  show: false,
  title: '',
  message: '',
  type: 'info',
  confirm: false,
  okText: 'OK',
  cancelText: 'Cancel',
  _resolve: null
})

function open (message, opts, confirm) {
  // A new dialog replaces an open one (the old one counts as cancelled)
  if (dialogState._resolve) dialogState._resolve(false)
  return new Promise(resolve => {
    dialogState.title = opts.title || (confirm ? 'Please confirm' : opts.type === 'error' ? 'Error' : 'Information')
    dialogState.message = String(message ?? '')
    dialogState.type = opts.type || (confirm ? 'warning' : 'info')
    dialogState.confirm = confirm
    dialogState.okText = opts.okText || (confirm ? 'Confirm' : 'OK')
    dialogState.cancelText = opts.cancelText || 'Cancel'
    dialogState._resolve = resolve
    dialogState.show = true
  })
}

export function showAlert (message, opts = {}) { return open(message, opts, false) }
export function showConfirm (message, opts = {}) { return open(message, opts, true) }

export function closeDialog (result) {
  const r = dialogState._resolve
  dialogState._resolve = null
  dialogState.show = false
  if (r) r(result)
}
