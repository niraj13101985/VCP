// ER pages from the live schema export (schema-columns.txt, schema-fks.txt). One page per area plus an overview.
'use strict'
const fs = require('fs')
const path = require('path')
const { Page, esc } = require('./lib')

const AREAS = {
  'Users & Security': ['Users', 'Roles', 'Permissions', 'Sessions', 'PasswordResetTokens', 'AuditLog', 'AppSettings'],
  'Programs & Access': ['Programs', 'ProgramUserGroups', 'ProgramUserGroupMembers', 'ProgramPurgeRequests', 'ProgramPurgeHistory', 'PurgeApproverMembers', 'ChatMessages'],
  'DDP Packages': ['Packages', 'PackageContents', 'PackageFiles', 'PackageHistory', 'PackageWorkflow', 'PackageStateTransitions', 'PackagePLMEnvironments'],
  'Approvals & User Groups': ['ApprovalRoutes', 'ApprovalTasks', 'UserGroups', 'UserGroupMembers'],
  'Exchange (MFTS)': ['PackageExchangeStatus'],
  'Supplier Packages (SDDP)': ['SupplierPackages', 'SupplierPackageFiles', 'SupplierPackageHistory'],
  'PLM Environments': ['PLMEnvironments', 'PurgeRequests', 'PurgeHistory']
}
const COLORS = ['#1565C0', '#6A1B9A', '#283593', '#00838F', '#EF6C00', '#2E7D32', '#5D4037']
// Logical links used by the application but not enforced as foreign keys
const LOGICAL = [['Packages', 'ProgramId', 'Programs'], ['SupplierPackages', 'ProgramId', 'Programs'], ['UserGroups', 'ProgramId', 'Programs'],
  ['PackageContents', 'PLMEnvironmentId', 'PLMEnvironments'], ['PackagePLMEnvironments', 'PackageId', 'Packages'],
  ['ProgramUserGroupMembers', 'UserId', 'Users'], ['Packages', 'CreatedBy', 'Users'],
  ['ChatMessages', 'ProgramId', 'Programs'], ['ChatMessages', 'SenderId', 'Users'], ['ChatMessages', 'RecipientId', 'Users']]

function load (dir) {
  const rows = f => fs.readFileSync(path.join(dir, f), 'utf8').split(/\r?\n/).filter(l => l.includes('|')).map(l => l.split('|').map(s => s.trim()))
  const tables = {}
  for (const [t, c, type, pk, fk] of rows('schema-columns.txt')) (tables[t] = tables[t] || []).push({ c, type, pk: pk === 'PK', fk: fk === 'FK' })
  const fks = rows('schema-fks.txt').map(([from, col, to]) => ({ from, col, to, logical: false }))
  for (const [from, col, to] of LOGICAL) if (tables[from] && tables[to] && !fks.some(f => f.from === from && f.col === col)) fks.push({ from, col, to, logical: true })
  return { tables, fks }
}

// Table as a draw.io "table" shape: header + one row per column
function tableShape (p, x, y, name, cols, color, full) {
  const shown = full ? cols : cols.filter(c => c.pk || c.fk)
  const rowH = 20, w = 250
  const id = p.id('t')
  p.cells.push(`<mxCell id="${id}" value="${esc(name)}" style="swimlane;fontStyle=1;childLayout=stackLayout;horizontal=1;startSize=28;fillColor=${color};fontColor=#FFFFFF;strokeColor=${color};horizontalStack=0;resizeParent=1;resizeLast=0;collapsible=1;marginBottom=0;html=1;fontSize=12;" vertex="1" parent="1"><mxGeometry x="${x}" y="${y}" width="${w}" height="${28 + shown.length * rowH}" as="geometry"/></mxCell>`)
  shown.forEach((c, i) => {
    const tag = c.pk ? 'PK ' : c.fk ? 'FK ' : '    '
    p.cells.push(`<mxCell id="${p.id('r')}" value="${esc(`${tag}${c.c} : ${c.type}`)}" style="text;align=left;verticalAlign=middle;spacingLeft=6;html=1;fontSize=11;fontStyle=${c.pk ? 1 : 0};fillColor=#FFFFFF;strokeColor=#E0E0E0;fontFamily=Consolas;" vertex="1" parent="${id}"><mxGeometry y="${28 + i * rowH}" width="${w}" height="${rowH}" as="geometry"/></mxCell>`)
  })
  return { id, h: 28 + shown.length * rowH, w }
}

function relEdge (p, a, b, f) {
  p.cells.push(`<mxCell id="${p.id('f')}" value="${esc(f.col)}" style="edgeStyle=entityRelationEdgeStyle;html=1;endArrow=ERmany;startArrow=ERone;endFill=0;startFill=0;strokeColor=${f.logical ? '#90A4AE' : '#37474F'};${f.logical ? 'dashed=1;' : ''}fontSize=10;labelBackgroundColor=#FFFFFF;" edge="1" parent="1" source="${a}" target="${b}"><mxGeometry relative="1" as="geometry"/></mxCell>`)
}

function pages (dir) {
  const { tables, fks } = load(dir)
  const out = []
  Object.entries(AREAS).forEach(([area, list], ai) => {
    const p = new Page('ER ' + area)
    p.text(40, 10, 1500, 36, `${area} - all columns (grey = table from another area, dashed = logical link)`, { size: 16, bold: true, align: 'left', font: '#0B4F9C' })
    const own = list.filter(t => tables[t])
    const ext = [...new Set(fks.filter(f => own.includes(f.from) !== own.includes(f.to) && (own.includes(f.from) || own.includes(f.to))).map(f => own.includes(f.from) ? f.to : f.from))]
    const ids = {}
    let x = 40, y = 70, colMax = 0
    for (const t of own) {
      const s = tableShape(p, x, y, t, tables[t], COLORS[ai], true)
      ids[t] = s.id; colMax = Math.max(colMax, s.h)
      x += 300; if (x > 1300) { x = 40; y += colMax + 60; colMax = 0 }
    }
    y += colMax + 80; x = 40
    for (const t of ext) {
      const s = tableShape(p, x, y, t, tables[t], '#90A4AE', false)
      ids[t] = s.id; x += 300; if (x > 1300) { x = 40; y += 200 }
    }
    for (const f of fks) if (ids[f.from] && ids[f.to] && (own.includes(f.from) || own.includes(f.to))) relEdge(p, ids[f.to], ids[f.from], f)
    out.push(p)
  })
  // Overview: every table with key columns only
  const p = new Page('ER Overview')
  p.text(40, 10, 1500, 36, 'jbdta_vcp - overview (key columns only)', { size: 16, bold: true, align: 'left', font: '#0B4F9C' })
  const ids = {}
  let x = 40
  Object.entries(AREAS).forEach(([area, list], ai) => {
    p.text(x, 50, 260, 24, area, { bold: true, font: COLORS[ai], align: 'left' })
    let y = 80
    for (const t of list.filter(t => tables[t])) { const s = tableShape(p, x, y, t, tables[t], COLORS[ai], false); ids[t] = s.id; y += s.h + 30 }
    x += 300
  })
  for (const f of fks) if (ids[f.from] && ids[f.to]) relEdge(p, ids[f.to], ids[f.from], f)
  out.unshift(p)
  return { pages: out, stats: { tables: Object.keys(tables).length, columns: Object.values(tables).reduce((n, c) => n + c.length, 0), fks: fks.filter(f => !f.logical).length } }
}

module.exports = { pages }
