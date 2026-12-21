// Generates the draw.io files for the VCP documents. Run:  node make-drawio.js
// Open the .drawio files in diagrams.net (app.diagrams.net) or the draw.io desktop / VS Code extension.
// To refresh the ER pages from the database, re-export schema-columns.txt and schema-fks.txt first
// (see README.txt), then run this script again.
'use strict'
const fs = require('fs')
const path = require('path')
const { fileXml } = require('./lib')
const arch = require('./pages-arch')
const flows = require('./pages-flows')
const seq = require('./pages-seq')
const er = require('./pages-er')

const dir = __dirname
const erOut = er.pages(dir)
const files = {
  'VCP_Architecture.drawio': [arch.zones(), arch.layers(), arch.deployment(), arch.programAccess()],
  'VCP_DDP_Export_Flow.drawio': [flows.ddpLifecycle(), flows.ddpExport()],
  'VCP_SDDP_Import_Flow.drawio': [flows.sddpImport()],
  'VCP_API_Sequence_Flows.drawio': seq.pages(),
  'VCP_DB_Schema.drawio': erOut.pages
}

for (const [name, pages] of Object.entries(files)) {
  const xml = fileXml(pages)
  fs.writeFileSync(path.join(dir, name), xml, 'utf8')
  console.log(`${name}: ${pages.length} page(s), ${Math.round(xml.length / 1024)} KB`)
}
console.log(`schema: ${erOut.stats.tables} tables, ${erOut.stats.columns} columns, ${erOut.stats.fks} foreign keys`)
