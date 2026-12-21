// Small helpers that build draw.io (diagrams.net) XML. Used by make-drawio.js.
'use strict'

const esc = s => String(s)
  .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')

// Colours shared with the HTML documents
const C = {
  user: ['#FFF3E0', '#EF6C00'], fe: ['#E8F5E9', '#2E7D32'], sec: ['#FCE4EC', '#C2185B'],
  be: ['#E3F2FD', '#1565C0'], job: ['#FFF8E1', '#F9A825'], db: ['#EDE7F6', '#4527A0'],
  fs: ['#EFEBE9', '#5D4037'], ext: ['#E0F2F1', '#00796B'], ok: ['#4CAF50', '#2E7D32'],
  bad: ['#F44336', '#B71C1C'], pend: ['#FFC107', '#B28704'], grey: ['#ECEFF1', '#78909C'],
  plan: ['#FFF8E1', '#EF6C00']
}

class Page {
  constructor (name) { this.name = name; this.cells = []; this.n = 0 }
  id (p = 'c') { return `${p}${++this.n}` }

  // Rounded box. opts: fill, stroke, font, bold, size, dashed, shape, align, parent, rounded
  box (x, y, w, h, text, o = {}) {
    const id = o.id || this.id('b')
    const style = [
      o.shape || (o.rounded === false ? '' : 'rounded=1'), 'whiteSpace=wrap', 'html=1',
      `fillColor=${o.fill || '#FFFFFF'}`, `strokeColor=${o.stroke || '#90A4AE'}`,
      `fontColor=${o.font || '#1F2933'}`, `fontSize=${o.size || 12}`,
      o.bold ? 'fontStyle=1' : '', o.dashed ? 'dashed=1' : '',
      o.align ? `align=${o.align}` : '', o.valign ? `verticalAlign=${o.valign}` : '',
      o.arc ? `arcSize=${o.arc}` : 'arcSize=8', o.extra || ''
    ].filter(Boolean).join(';') + ';'
    this.cells.push(`<mxCell id="${id}" value="${esc(text)}" style="${style}" vertex="1" parent="${o.parent || '1'}"><mxGeometry x="${x}" y="${y}" width="${w}" height="${h}" as="geometry"/></mxCell>`)
    return id
  }

  // Zone / container with the title at the top-left
  zone (x, y, w, h, title, colors, o = {}) {
    return this.box(x, y, w, h, title, {
      fill: colors[0], stroke: colors[1], font: colors[1], bold: true, size: 14,
      dashed: o.dashed !== false, align: 'left', valign: 'top', arc: 2,
      extra: 'spacingLeft=10;spacingTop=6;container=1;collapsible=0', ...o
    })
  }

  text (x, y, w, h, text, o = {}) {
    return this.box(x, y, w, h, text, { fill: 'none', stroke: 'none', rounded: false, ...o })
  }

  // Connector. opts: label, color, dashed, both, width, exit/entry points
  edge (src, dst, o = {}) {
    const id = this.id('e')
    const style = [
      'edgeStyle=orthogonalEdgeStyle', 'rounded=1', 'html=1', 'endArrow=block', 'endFill=1',
      o.both ? 'startArrow=block;startFill=1' : '', `strokeColor=${o.color || '#2F5FB3'}`,
      `strokeWidth=${o.width || 2}`, o.dashed ? 'dashed=1' : '', 'fontSize=11',
      'labelBackgroundColor=#FFFFFF', o.exit || '', o.entry || ''
    ].filter(Boolean).join(';') + ';'
    this.cells.push(`<mxCell id="${id}" value="${esc(o.label || '')}" style="${style}" edge="1" parent="1" source="${src}" target="${dst}"><mxGeometry relative="1" as="geometry"/></mxCell>`)
    return id
  }

  // Numbered blue circle (legend references)
  num (x, y, n, color = '#2F5FB3') {
    return this.box(x, y, 24, 24, String(n), { shape: 'ellipse', fill: color, stroke: color, font: '#FFFFFF', bold: true, size: 11 })
  }

  xml () {
    return `<diagram id="${esc(this.name).replace(/\W/g, '')}" name="${esc(this.name)}"><mxGraphModel dx="1400" dy="900" grid="1" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="1" pageScale="1" pageWidth="1654" pageHeight="1169" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>${this.cells.join('')}</root></mxGraphModel></diagram>`
  }
}

function fileXml (pages) {
  return `<?xml version="1.0" encoding="UTF-8"?>\n<mxfile host="app.diagrams.net" type="device" version="24.0.0">${pages.map(p => p.xml()).join('')}</mxfile>\n`
}

// Lifelines + messages for a sequence diagram.
// actors: ['Browser', ...]; steps: [[fromIndex, toIndex, label, {dashed, note}], ...] or {note: 'text'}
function sequence (page, title, actors, steps, o = {}) {
  const x0 = 40, colW = o.colW || 210, top = 70, rowH = 34
  page.text(x0, 10, 1500, 40, title, { size: 18, bold: true, align: 'left', font: '#0B4F9C' })
  const heads = actors.map((a, i) => page.box(x0 + i * colW, top, colW - 40, 44, a, { fill: '#E3F2FD', stroke: '#1565C0', bold: true }))
  const height = (steps.length + 1) * rowH + 30
  actors.forEach((a, i) => {
    const cx = x0 + i * colW + (colW - 40) / 2
    page.box(cx - 1, top + 44, 2, height, '', { fill: '#B0BEC5', stroke: '#B0BEC5', rounded: false })
  })
  steps.forEach((s, k) => {
    const y = top + 60 + k * rowH
    if (!Array.isArray(s)) {
      page.box(x0 + 10, y - 4, actors.length * colW - 60, 26, s.note, { fill: '#FFF8E1', stroke: '#F9A825', size: 11 })
      return
    }
    const [a, b, label, so = {}] = s
    const ax = x0 + a * colW + (colW - 40) / 2, bx = x0 + b * colW + (colW - 40) / 2
    const L = Math.min(ax, bx), W = Math.max(Math.abs(bx - ax), 30)
    const style = `endArrow=${so.dashed ? 'open' : 'block'};endFill=${so.dashed ? 0 : 1};html=1;strokeColor=${so.color || (so.dashed ? '#546E7A' : '#2F5FB3')};strokeWidth=${so.dashed ? 1.5 : 2};${so.dashed ? 'dashed=1;' : ''}fontSize=11;labelBackgroundColor=#FFFFFF;verticalAlign=bottom;`
    const id = page.id('m')
    const sx = a === b ? ax : ax, tx = a === b ? ax + 60 : bx
    page.cells.push(`<mxCell id="${id}" value="${esc(`${k + 1}. ${label}`)}" style="${style}" edge="1" parent="1"><mxGeometry relative="1" as="geometry"><mxPoint x="${sx}" y="${y + 12}" as="sourcePoint"/><mxPoint x="${tx}" y="${y + 12}" as="targetPoint"/>${a === b ? `<Array as="points"><mxPoint x="${ax + 60}" y="${y + 2}"/></Array>` : ''}</mxGeometry></mxCell>`)
    void L; void W
  })
}

module.exports = { esc, C, Page, fileXml, sequence }
