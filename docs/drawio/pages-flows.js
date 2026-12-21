// Flow pages: DDP lifecycle + MFTS pipeline, DDP export / re-export, SDDP import.
'use strict'
const { C, Page } = require('./lib')

function chain (p, x, y, items, o = {}) {
  const w = o.w || 170, h = o.h || 70, gap = o.gap || 40
  const ids = items.map((it, i) => p.box(x + i * (w + gap), y, w, h, it[0], { fill: it[1], stroke: it[2] || it[1], font: it[3] || '#FFFFFF', bold: true, size: 11 }))
  for (let i = 0; i < ids.length - 1; i++) p.edge(ids[i], ids[i + 1], { color: '#78909C' })
  return ids
}

// ---------- DDP lifecycle and distribution tracking ----------
function ddpLifecycle () {
  const p = new Page('DDP Lifecycle')
  p.text(40, 10, 1500, 36, 'The DDP Exchange Journey: from creation to supplier delivery', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  p.zone(40, 60, 1200, 170, 'Maturity path (PackageStateTransitions)', C.be, { dashed: false })
  const st = chain(p, 70, 110, [
    ['DRAFT\nPrivate to creator', '#7E8FB5'], ['IN WORK\nContent and files', '#F59E0B'],
    ['IN APPROVAL\nApprovers notified', '#0EA5A4'], ['RELEASED\nReady to send', '#1D6FE0'], ['EXCHANGE\nSent to supplier', '#5B3FD0']
  ])
  const obs = p.box(1270, 110, 170, 70, 'OBSOLETE', { fill: '#D32F2F', stroke: '#B71C1C', font: '#FFFFFF', bold: true })
  p.edge(st[3], obs, { label: 'Obsolete', dashed: true, color: '#B71C1C' }); p.edge(st[4], obs, { label: 'Obsolete', dashed: true, color: '#B71C1C' })
  p.edge(st[2], st[1], { label: 'reject = Demote', dashed: true, color: '#B71C1C', exit: 'exitX=0.5;exitY=1;', entry: 'entryX=0.5;entryY=1;' })

  p.zone(40, 290, 1400, 220, 'MFTS distribution pipeline (PackageExchangeStatus)', ['#DCECFF', '#1D6FE0'], { dashed: false })
  const pipe = chain(p, 70, 350, [
    ['SENT TO MFTS\nSentToMFTS = 1', C.ok[0]], ['RECEIVED BY MFTS\nSentToSupplier = 1', C.ok[0]],
    ['RECEIVED BY SUPPLIER\nReceivedBySupplier = 1', C.ok[0]]
  ], { w: 220, gap: 60 })
  const fail = p.box(950, 350, 220, 70, 'FAILED\nFailedToReceive = 1', { fill: C.bad[0], stroke: C.bad[1], font: '#FFFFFF', bold: true, size: 11 })
  p.edge(pipe[1], fail, { label: 'delivery failed', color: '#B71C1C' })
  p.edge(st[3], pipe[0], { label: 'Export to MFTS' })

  p.text(40, 540, 600, 24, 'Status colours', { bold: true, align: 'left' })
  p.box(40, 570, 200, 40, 'Success / Received #4CAF50', { fill: C.ok[0], stroke: C.ok[1], font: '#FFFFFF', size: 11 })
  p.box(260, 570, 200, 40, 'Failed / Rejected #F44336', { fill: C.bad[0], stroke: C.bad[1], font: '#FFFFFF', size: 11 })
  p.box(480, 570, 200, 40, 'In progress / Pending #FFC107', { fill: C.pend[0], stroke: C.pend[1], font: '#3A2E00', size: 11 })
  return p
}

// ---------- DDP export and re-export (swim lanes) ----------
function ddpExport () {
  const p = new Page('DDP Export and Re-Export')
  p.text(40, 10, 1500, 36, 'DDP Export to MFTS (Released to Exchange) and Re-Export', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  const lanes = [['User', C.user], ['VCP Backend', C.be], ['File store', C.fs], ['MFTS / SFTP', C.ext], ['SQL Server', C.db]]
  const laneY = {}; let y = 60
  for (const [n, col] of lanes) { p.zone(40, y, 1560, 110, n, col, { dashed: false }); laneY[n] = y + 35; y += 120 }
  const u1 = p.box(200, laneY.User, 220, 60, '1. Click Export to MFTS\n(Released package)', { fill: '#FFFFFF', stroke: C.user[1], size: 11 })
  const b2 = p.box(200, laneY['VCP Backend'], 200, 60, '2. Check Released +\npermission', { fill: '#FFFFFF', stroke: C.be[1], size: 11 })
  const b3 = p.box(430, laneY['VCP Backend'], 200, 60, '3. Select files\n*Boeing_81205_*', { fill: '#FFFFFF', stroke: C.be[1], size: 11 })
  const f4 = p.box(430, laneY['File store'], 200, 60, '4. Copy to MFTS\noutbound folder', { fill: '#FFFFFF', stroke: C.fs[1], size: 11 })
  const x6 = p.box(660, laneY['MFTS / SFTP'], 220, 60, '6. SFTP upload\n(success text in output)', { fill: '#FFFFFF', stroke: C.ext[1], size: 11 })
  const b5 = p.box(660, laneY['VCP Backend'], 220, 60, '5. Run jbdtasvc_SFTP_DDP_File_Transfer\n(inside the request)', { fill: '#FFFFFF', stroke: C.be[1], size: 11 })
  const b8 = p.box(920, laneY['VCP Backend'], 240, 60, '8. Success: Status = Exchange,\nhistory EXPORTED_MFTS, live update', { fill: '#E8F5E9', stroke: '#2E7D32', size: 11 })
  const d8 = p.box(920, laneY['SQL Server'], 240, 60, 'Packages, PackageWorkflow,\nPackageExchangeStatus (new row)', { fill: '#FFFFFF', stroke: C.db[1], size: 11 })
  const fail = p.box(1190, laneY['VCP Backend'], 240, 60, 'Failure: stays Released,\nhistory EXPORT_MFTS_FAILED', { fill: '#FFEBEE', stroke: '#B71C1C', size: 11 })
  const u9 = p.box(920, laneY.User, 240, 60, '9. Sees result and status', { fill: '#FFFFFF', stroke: C.user[1], size: 11 })
  p.edge(u1, b2); p.edge(b2, b3); p.edge(b3, f4); p.edge(f4, b5); p.edge(b5, x6, { both: true })
  p.edge(b5, b8, { color: '#2E7D32' }); p.edge(b5, fail, { color: '#B71C1C', dashed: true }); p.edge(b8, d8); p.edge(b8, u9)

  const ry = 680
  p.zone(40, ry, 1560, 240, 'Re-Export (package already in Exchange)', ['#F3E5F5', '#6A1B9A'], { dashed: false })
  const r = chain(p, 60, ry + 45, [
    ['Click Re-Export', '#EF6C00'], ['Must be Exchange\nelse 400', '#1565C0'], ['Files Boeing_81205_*\nnone = 400', '#1565C0'],
    ['Copy + SFTP job\nreexchange_*.log', '#00796B'], ['Clean up outbound', '#1565C0']
  ], { w: 190, gap: 50 })
  const ok = p.box(60, ry + 150, 330, 60, 'Success: update the exchange row,\nclear supplier flags, history RE_EXCHANGED', { fill: '#4CAF50', stroke: '#2E7D32', font: '#FFFFFF', size: 11 })
  const ko = p.box(430, ry + 150, 330, 60, 'Failure: history RE_EXCHANGE_FAILED,\nexchange row unchanged', { fill: '#F44336', stroke: '#B71C1C', font: '#FFFFFF', size: 11 })
  p.box(800, ry + 150, 600, 60, 'Gap: the earlier exchange record is overwritten (Path To Production PR-33)', { fill: '#FFF3E0', stroke: '#EF6C00', size: 11 })
  p.edge(r[4], ok, { color: '#2E7D32' }); p.edge(r[4], ko, { color: '#B71C1C', dashed: true })
  return p
}

// ---------- SDDP import ----------
function sddpImport () {
  const p = new Page('SDDP Import')
  p.text(40, 10, 1500, 36, 'SDDP Import: from supplier SFTP to reviewed package', { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  p.zone(40, 60, 560, 420, 'Supplier and scheduler', C.ext, { dashed: false })
  const sup = p.box(70, 110, 220, 80, 'Supplier\ndrops ZIP package\n(manifest XML + sources)', { fill: '#00796B', stroke: '#00796B', font: '#FFFFFF', size: 11 })
  const sftp = p.box(340, 110, 220, 80, 'SFTP server\n/Boeing_Inbound', { fill: '#37474F', stroke: '#37474F', font: '#FFFFFF', size: 11 })
  const cron = p.box(70, 240, 490, 90, 'SddpInboundCronJob - every 60 s\ncompiles and runs jbdtasvc_SFTP_DDP_Import_File_Transfer,\nVCP_SDDPImportProcessor, BOE_SDDPCreationEmailSender', { fill: '#F9A825', stroke: '#F9A825', font: '#3A2E00', size: 11 })
  const inb = p.box(70, 380, 220, 70, 'localInbondFolder\ndownloaded ZIPs', { fill: '#6D4C41', stroke: '#6D4C41', font: '#FFFFFF', size: 11 })
  const log = p.box(340, 380, 220, 70, 'logsImport\nrun log (empty runs deleted)', { fill: '#6D4C41', stroke: '#6D4C41', font: '#FFFFFF', size: 11 })
  p.edge(sup, sftp); p.edge(sftp, cron, { label: 'download (via Staging)' }); p.edge(cron, inb); p.edge(cron, log)

  p.zone(640, 60, 960, 420, 'Import pipeline', ['#DCECFF', '#1D6FE0'], { dashed: false })
  const s = chain(p, 670, 120, [
    ['DOWNLOADED\nFROM SFTP', C.ok[0]], ['MANIFEST\nPARSED', C.ok[0]], ['SDDP CREATED\ncron-create + cron-upload', C.ok[0]], ['EMAIL SENT\nreviewers', C.ok[0]]
  ], { w: 190, gap: 40 })
  const err = p.box(900, 260, 280, 70, 'ERROR\nfile moved to /Boeing_Inbound_Failed', { fill: C.bad[0], stroke: C.bad[1], font: '#FFFFFF', size: 11 })
  p.box(670, 370, 900, 80, 'SQL Server: SupplierPackages (SDDP-#########, ProgramId from program code or default), SupplierPackageFiles, SupplierPackageHistory (CREATED by SDDP Cron Job). Archive on success: /Boeing_Inbound_Archive.', { fill: '#FFFFFF', stroke: C.db[1], size: 11 })
  p.edge(cron, s[0], { label: 'run' }); p.edge(s[1], err, { color: '#B71C1C', dashed: true, label: 'invalid' })

  p.zone(40, 520, 1560, 200, 'Review status in the Supplier Inbox (SupplierPackages.ImportStatus)', C.be, { dashed: false })
  const r = chain(p, 70, 570, [
    ['PENDING', C.pend[0], C.pend[1], '#3A2E00'], ['IN REVIEW\ncannot delete', '#0288D1'], ['READY FOR IMPORT\ncannot delete', '#00897B'], ['IMPORTED', C.ok[0]]
  ], { w: 200, gap: 50 })
  const rej = p.box(1100, 570, 200, 70, 'REJECTED\nwith a reason', { fill: C.bad[0], stroke: C.bad[1], font: '#FFFFFF', bold: true, size: 11 })
  const fl = p.box(1340, 570, 200, 70, 'FAILED', { fill: C.bad[0], stroke: C.bad[1], font: '#FFFFFF', bold: true, size: 11 })
  p.edge(r[1], rej, { color: '#B71C1C', dashed: true }); p.edge(r[2], fl, { color: '#B71C1C', dashed: true })
  return p
}

module.exports = { ddpLifecycle, ddpExport, sddpImport }
