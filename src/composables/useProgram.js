/**
 * Current program (workspace) helpers.
 * The selected program is kept in localStorage; useAuthApi.js sends it as X-Program-Id
 * on every request, so all DDP / SDDP / Exchange data is scoped to it.
 */
export function setCurrentProgram (p) {
  localStorage.setItem('programId', p.Id)
  localStorage.setItem('programCode', p.Code || '')
  localStorage.setItem('programName', p.Name || '')
}

export function clearCurrentProgram () {
  ;['programId', 'programCode', 'programName'].forEach(k => localStorage.removeItem(k))
}
