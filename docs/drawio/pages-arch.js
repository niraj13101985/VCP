// Architecture pages: zones diagram, full layered architecture, deployment, program access.
'use strict'
const { C, Page } = require('./lib')

// ---------- 1. Architecture Diagram (zones, numbered connections) ----------
function zones () {
  const p = new Page('Architecture - Zones')
  p.text(40, 10, 1500, 36, 'VCP web application: zones, connections and protocols', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })

  p.zone(40, 60, 1560, 130, 'ZONE 1 - USER (corporate network)', C.user)
  const browser = p.box(70, 100, 220, 70, 'Browser\nEdge / Chrome / Firefox', { fill: '#EF6C00', stroke: '#EF6C00', font: '#FFFFFF', bold: true })
  p.box(330, 100, 380, 70, 'Users\nsysadmin, program user, approver', { fill: '#FB8C00', stroke: '#FB8C00', font: '#FFFFFF', bold: true })
  const idp = p.box(1180, 100, 380, 70, 'Identity provider (planned)\nOAuth2 / OIDC + JWT, pending IdP details', { fill: '#FFF8E1', stroke: '#EF6C00', font: '#B26A00', dashed: true, bold: true })

  p.zone(40, 220, 820, 430, 'ZONE 2 - APPLICATION SERVER (single node, 10.37.9.26)', C.be)
  const spa = p.box(70, 270, 240, 170, 'Vue 3 + Vuetify SPA\nVite dev server https :5173\n\nLogin, Programs, Dashboard, Packages, Generate, Exchange, Inbox, Groups, Admin, CAD viewer\n\nJWT kept in localStorage', { fill: '#2E7D32', stroke: '#2E7D32', font: '#FFFFFF', size: 11 })
  const be = p.box(370, 270, 460, 210, 'Spring Boot 3.2 backend https :3001\nTLS 1.2 / 1.3, dev CA certificate (certs/)\n\nFilters: CORS, rate limit, JwtAuthFilter, ProgramContext\nAuth | Programs | Packages | Check-in API\n3DX proxy | MBSE proxy | Groups\nExchange | Supplier | Live events (SSE)\n\nLocal accounts, BCrypt, lockout after 5 failures', { fill: '#1565C0', stroke: '#1565C0', font: '#FFFFFF', size: 11 })
  const cron = p.box(370, 520, 200, 100, 'Cron jobs\nSDDP import (60 s)\nMFTS email status\nPurge flag (daily)', { fill: '#F9A825', stroke: '#F9A825', font: '#3A2E00', size: 11 })
  const files = p.box(610, 520, 220, 100, 'File store\nStorePath (package files)\nlogsImport / logsExport', { fill: '#6D4C41', stroke: '#6D4C41', font: '#FFFFFF', size: 11 })

  p.zone(40, 680, 820, 200, 'ZONE 3 - DATABASE SERVER', C.db)
  const db = p.box(370, 730, 460, 120, 'SQL Server  jbdta_vcp\nUsers, roles, sessions, programs, packages, exchange, supplier, settings, audit', { fill: '#4527A0', stroke: '#4527A0', font: '#FFFFFF', bold: true })
  p.box(70, 730, 260, 120, 'Backup and restore\npolicy and test: to be defined\nno replica / HA today', { fill: '#FFFFFF', stroke: '#7E57C2', font: '#4527A0', dashed: true })

  p.zone(900, 220, 700, 660, 'ZONE 4 - EXTERNAL SYSTEMS (outside VCP)', C.ext)
  const tdx = p.box(930, 270, 640, 90, '3DEXPERIENCE (per environment, e.g. DEV001)\n3DPassport sign-in, 3DSpace data, JBDTA services\nfresh per-call sign-in as the logged-in user, then logout', { fill: '#1565C0', stroke: '#1565C0', font: '#FFFFFF', size: 11 })
  const naf = p.box(930, 390, 640, 70, 'NAF 3DX (SI_METI_4)\ngenerates 3DXML / STEP, posts the file back to VCP', { fill: '#AD1457', stroke: '#AD1457', font: '#FFFFFF', size: 11 })
  const mbse = p.box(930, 490, 640, 70, 'MBSE / Cameo servers\nuser credentials typed in the search card, or service account', { fill: '#0277BD', stroke: '#0277BD', font: '#FFFFFF', size: 11 })
  const sftp = p.box(930, 590, 640, 70, 'SFTP server / MFTS\n/Boeing_Inbound (import)  |  MFTS outbound (export)', { fill: '#37474F', stroke: '#37474F', font: '#FFFFFF', size: 11 })
  const sup = p.box(930, 760, 640, 80, 'Supplier (external organisation)\nsends SDDP ZIPs, receives DDP packages', { fill: '#00796B', stroke: '#00796B', font: '#FFFFFF', size: 11 })

  p.edge(browser, spa, { label: '1  HTTPS :5173', both: true })
  p.edge(spa, be, { label: '2  HTTPS REST + JWT + X-Program-Id', both: true })
  p.edge(be, spa, { label: '3  SSE /events/stream', dashed: true, exit: 'exitX=0;exitY=0.8;', entry: 'entryX=1;entryY=0.8;' })
  p.edge(be, db, { label: '4  JDBC :1433', both: true })
  p.edge(be, files, { label: '5  file I/O', both: true })
  p.edge(cron, be, { label: 'internal https', dashed: true })
  p.edge(be, tdx, { label: '6  HTTPS (per-call user sign-in)', both: true })
  p.edge(tdx, naf, { label: '7  request published' })
  p.edge(naf, be, { label: '8  HTTPS check-in + X-VCP-Checkin-Key', color: '#2E7D32' })
  p.edge(be, mbse, { label: '9  HTTPS basic auth' })
  p.edge(cron, sftp, { label: '10  SFTP :22, key auth', both: true })
  p.edge(sftp, sup, { label: '11  MFTS delivery', both: true })
  p.edge(browser, idp, { label: '12  planned', dashed: true, color: '#EF6C00' })
  return p
}

// ---------- 2. Full layered architecture ----------
function layers () {
  const p = new Page('Full Architecture - Layers')
  p.text(40, 10, 1500, 36, 'VCP Supplier Collaboration - full architecture with database connections', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  const rows = [
    ['1. Users and clients', C.user, ['System administrator', 'Program user', 'Approver / notified user', 'Browser (Edge, Chrome, Firefox)']],
    ['2. Frontend - Vue 3 + Vuetify + Vite (https :5173)', C.fe, ['Login / Register', 'Programs page', 'Dashboard', 'Package dialogs', 'Generate page', 'CAD viewer / MBSE graph', 'Exchange / Inbox / Groups', 'Admin views', 'useAuthApi / useProgram / useLiveUpdates']],
    ['3. Security pipeline', C.sec, ['TLS 1.2 / 1.3', 'CORS (exact origins)', 'RateLimitConfig', 'JwtAuthFilter + Sessions', 'ProgramContext', 'Check-in key check', 'ChangeEventInterceptor']],
    ['4. Backend - Spring Boot 3.2 (https :3001)', C.be, ['Auth', 'Programs + purge', 'Packages + states', 'Check-in', '3DX proxy', 'MBSE proxy', 'PLM environments', 'User groups', 'Exchange / Supplier', 'Live events (SSE)', 'SchemaMigrator']],
    ['5. Scheduled jobs', C.job, ['SddpInboundCronJob (60 s)', 'MftsEmailCronJob', 'Program purge flag (daily)', 'Approval reminders']],
    ['6. Database - SQL Server jbdta_vcp', C.db, ['Users & Security', 'Programs & Access', 'DDP Packages', 'Approvals & Groups', 'Exchange (MFTS)', 'Supplier (SDDP)', 'PLM Environments']],
    ['7. File storage', C.fs, ['StorePath (package files)', 'logsImport / logsExport', 'Backups (to be defined)']],
    ['8. External systems', C.ext, ['3DPassport', '3DSpace + JBDTA', 'NAF 3DX (SI_METI_4)', 'MBSE / Cameo', 'SFTP / MFTS', 'Supplier']]
  ]
  let y = 60; const ids = []
  for (const [title, col, blocks] of rows) {
    const h = 110
    const z = p.zone(40, y, 1560, h, title, col, { dashed: false })
    const bw = Math.min(170, Math.floor((1520 - (blocks.length - 1) * 10) / blocks.length))
    blocks.forEach((b, i) => p.box(60 + i * (bw + 10), y + 40, bw, 56, b, { fill: col[1], stroke: col[1], font: col === C.job ? '#3A2E00' : '#FFFFFF', size: 11, bold: true }))
    ids.push(z); y += h + 30
  }
  const labels = ['HTTPS page load', 'HTTPS REST + JWT | SSE', 'routes to controllers', 'scheduled triggers', 'JDBC (pool 100)', 'file I/O', 'HTTPS / SFTP']
  for (let i = 0; i < ids.length - 1; i++) p.edge(ids[i], ids[i + 1], { label: labels[i], both: i > 0 })
  return p
}

// ---------- 3. Deployment ----------
function deployment () {
  const p = new Page('Deployment')
  p.text(40, 10, 1200, 36, 'Deployment view (development)', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  p.zone(40, 60, 300, 260, 'Client PCs', C.user)
  const br = p.box(70, 120, 240, 70, 'Browser\ntrusts vcp-dev-ca.cer', { fill: '#EF6C00', stroke: '#EF6C00', font: '#FFFFFF' })
  p.zone(400, 60, 520, 400, 'Application server 10.37.9.26', C.be)
  const vite = p.box(430, 110, 220, 70, 'Vite frontend\nhttps :5173', { fill: '#2E7D32', stroke: '#2E7D32', font: '#FFFFFF' })
  const sb = p.box(670, 110, 220, 70, 'Spring Boot\nhttps :3001', { fill: '#1565C0', stroke: '#1565C0', font: '#FFFFFF' })
  const disk = p.box(430, 220, 220, 70, 'StorePath, logs', { fill: '#6D4C41', stroke: '#6D4C41', font: '#FFFFFF' })
  p.box(670, 220, 220, 70, 'certs/\nvcp-dev.p12, ssl.properties\n(not in git)', { fill: '#FCE4EC', stroke: '#C2185B', font: '#880E4F', size: 11 })
  p.box(430, 330, 460, 100, 'Firewall: inbound TCP 5173 and 3001\nDomain + Private profiles (certs/open-firewall.cmd)', { fill: '#FFFFFF', stroke: '#1565C0', dashed: true, size: 11 })
  p.zone(980, 60, 300, 200, 'Database server', C.db)
  const sql = p.box(1010, 120, 240, 80, 'SQL Server\njbdta_vcp', { fill: '#4527A0', stroke: '#4527A0', font: '#FFFFFF', bold: true })
  p.zone(980, 300, 600, 300, 'External', C.ext)
  const plm = p.box(1010, 350, 260, 60, '3DX environments (DEV001, DEV017)', { fill: '#1565C0', stroke: '#1565C0', font: '#FFFFFF', size: 11 })
  const mb = p.box(1290, 350, 260, 60, 'MBSE servers', { fill: '#0277BD', stroke: '#0277BD', font: '#FFFFFF', size: 11 })
  const sf = p.box(1010, 450, 260, 60, 'SFTP / MFTS', { fill: '#37474F', stroke: '#37474F', font: '#FFFFFF', size: 11 })
  const nf = p.box(1290, 450, 260, 60, 'NAF 3DX', { fill: '#AD1457', stroke: '#AD1457', font: '#FFFFFF', size: 11 })
  p.edge(br, vite, { label: 'https :5173' }); p.edge(vite, sb, { label: 'proxy https' }); p.edge(sb, sql, { label: 'JDBC' })
  p.edge(sb, disk); p.edge(sb, plm, { label: 'https' }); p.edge(sb, mb, { label: 'https' }); p.edge(sb, sf, { label: 'SFTP' })
  p.edge(nf, sb, { label: 'https check-in', color: '#2E7D32' })
  return p
}

// ---------- 4. Program-scoped access ----------
function programAccess () {
  const p = new Page('Program Access')
  p.text(40, 10, 1000, 36, 'Program-scoped access (every request)', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  const a = p.box(60, 70, 300, 60, 'Login - local account (MS SQL)', { fill: '#E8F5E9', stroke: '#2E7D32', bold: true })
  const b = p.box(60, 170, 300, 60, 'Programs page: GET /programs/mine', { fill: '#E3F2FD', stroke: '#1565C0' })
  const c = p.box(60, 270, 300, 60, 'Select program, store programId', { fill: '#E3F2FD', stroke: '#1565C0' })
  const d = p.box(60, 370, 300, 60, 'Request with X-Program-Id', { fill: '#E3F2FD', stroke: '#1565C0' })
  const e = p.box(60, 470, 300, 100, 'Program Active and\nuser is a member?', { shape: 'rhombus', fill: '#FFF8E1', stroke: '#F9A825', bold: true })
  const ok = p.box(460, 490, 260, 60, 'Return program data', { fill: '#4CAF50', stroke: '#2E7D32', font: '#FFFFFF', bold: true })
  const no = p.box(60, 630, 300, 60, '403 Forbidden', { fill: '#F44336', stroke: '#B71C1C', font: '#FFFFFF', bold: true })
  p.edge(a, b); p.edge(b, c); p.edge(c, d); p.edge(d, e)
  p.edge(e, ok, { label: 'yes, or sysadmin', color: '#2E7D32' }); p.edge(e, no, { label: 'no', color: '#B71C1C' })
  return p
}

module.exports = { zones, layers, deployment, programAccess }
