// Password rules shared by Register and Reset Password.
// Keep in sync with the @Pattern on RegisterRequest / ResetPasswordRequest in the backend.
export const PASSWORD_MIN_LENGTH = 8

export const PASSWORD_RULES = [
  { key: 'length', label: `At least ${PASSWORD_MIN_LENGTH} characters`, test: p => p.length >= PASSWORD_MIN_LENGTH },
  { key: 'upper', label: 'One capital letter (A-Z)', test: p => /[A-Z]/.test(p) },
  { key: 'lower', label: 'One small letter (a-z)', test: p => /[a-z]/.test(p) },
  { key: 'number', label: 'One number (0-9)', test: p => /\d/.test(p) },
  { key: 'special', label: 'One special character: @ - #', test: p => /[@#-]/.test(p) },
  { key: 'allowed', label: 'Only letters, numbers and @ - # (no spaces or other symbols)', test: p => p.length > 0 && /^[A-Za-z\d@#-]+$/.test(p) }
]

export function passwordChecks (password) {
  const p = password || ''
  return PASSWORD_RULES.map(r => ({ key: r.key, label: r.label, ok: r.test(p) }))
}

export function isPasswordValid (password) {
  return passwordChecks(password).every(c => c.ok)
}
