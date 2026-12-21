/**
 * Builds docs/VCP_UI_Screens.html from docs/screens/manifest.json (written by scripts/capture-ui.cjs).
 *   node scripts/build-ui-doc.cjs
 */
const fs = require('fs')
const path = require('path')

const docs = path.resolve('docs')
const manifestPath = path.join(docs, 'screens', 'manifest.json')
if (!fs.existsSync(manifestPath)) { console.error('Run scripts/capture-ui.cjs first.'); process.exit(1) }
const shots = JSON.parse(fs.readFileSync(manifestPath, 'utf8')).filter(s => fs.existsSync(path.join(docs, 'screens', s.id + '.png')))
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const today = new Date().toISOString().slice(0, 10)

const nav = [
  ['index.html', 'VCP Documents', 'home'], ['VCP_Management_Summary.html', '1. Management Summary'], ['VCP_Requirements.html', '2. Requirements'],
  ['VCP_Architecture_Diagram.html', '3. Architecture Diagram'], ['VCP_Full_Architecture.html', '4. Full Architecture'],
  ['VCP_DDP_Export_Flow.html', '5. DDP Export Flow'], ['VCP_SDDP_Import_Flow.html', '6. SDDP Import Flow'], ['jbdta_vcp_schema.html', '7. DB Schema'],
  ['VCP_Path_To_Production.html', '8. Path To Production'], ['VCP_HLD.html', '9. HLD'], ['VCP_LLD.html', '10. LLD'],
  ['VCP_API_Sequence_Flows.html', '11. API Sequence Flows'], ['VCP_UI_Screens.html', '12. UI Screens', 'cur']
].map(([h, t, c]) => `<a${c ? ` class="${c}"` : ''} href="${h}">${t}</a>`).join('')

const toc = shots.map((s, i) => `<li><a href="#s-${s.id}">${i + 1}. ${esc(s.title)}</a></li>`).join('')
const body = shots.map((s, i) => `
<section class="shot" id="s-${s.id}">
  <h2>${i + 1}. ${esc(s.title)}</h2>
  ${s.description ? `<p>${esc(s.description)}</p>` : ''}
  <a href="screens/${s.id}.png" target="_blank"><img src="screens/${s.id}.png" alt="${esc(s.title)}" loading="lazy"></a>
</section>`).join('\n')

const html = `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>VCP UI Screens</title>
<style>
body{font-family:Segoe UI,Arial,sans-serif;margin:0;background:#eef1f6;color:#1f2933}
#vcpnav{background:#001f66;padding:0 16px;display:flex;flex-wrap:wrap;align-items:center;font:14px Segoe UI,Arial,sans-serif}
#vcpnav a{color:#cfd8ef;text-decoration:none;padding:10px 12px;display:inline-block}
#vcpnav a:hover{background:#0033a0;color:#fff}#vcpnav a.cur{background:#fff;color:#0033a0;font-weight:600}
#vcpnav a.home{color:#fff;font-weight:700;margin-right:10px;border-right:1px solid #3a56a0}
#vcpdoc{background:#eef2fa;border-bottom:1px solid #cfd8e6;padding:6px 18px;font:12.5px Segoe UI,Arial,sans-serif;color:#33415c;display:flex;flex-wrap:wrap;gap:6px 22px}
#vcpdoc b{color:#0033a0}
header{background:#0033a0;color:#fff;padding:22px 32px}header h1{margin:0;font-size:26px}header p{margin:4px 0 0;opacity:.85}
main{max-width:1280px;margin:24px auto;padding:0 24px}
.toc{background:#fff;border:1px solid #d5dbe3;border-radius:8px;padding:12px 24px;columns:2;margin-bottom:24px}
.toc a{color:#0033a0;text-decoration:none}.toc a:hover{text-decoration:underline}
.shot{background:#fff;border:1px solid #d5dbe3;border-left:6px solid #0033a0;border-radius:8px;padding:16px 20px;margin-bottom:28px;break-inside:avoid}
.shot h2{margin:0 0 6px;color:#0033a0;font-size:19px}.shot p{margin:0 0 12px;font-size:14px}
.shot img{width:100%;border:1px solid #cfd8e6;border-radius:6px;display:block}
.note{background:#fff8e1;border-left:4px solid #ffc107;padding:10px 14px;border-radius:0 6px 6px 0;font-size:13px;margin-bottom:20px}
@media print{#vcpnav{display:none}.shot{page-break-inside:avoid}}
</style></head><body>
<div id="vcpnav">${nav}</div>
<div id="vcpdoc"><span><b>Document:</b> UI screens</span><span><b>Version:</b> 1.4</span><span><b>Status:</b> Draft for engineering review</span><span><b>Date:</b> ${today}</span><span><b>Source:</b> captured from the running application (scripts/capture-ui.cjs)</span></div>
<header><h1>VCP Supplier Collaboration - UI Screens</h1><p>Screenshots of the application pages</p></header>
<main>
${shots.some(s => !/^0[1-3]-/.test(s.id)) ? '' : '<div class="note"><b>Pages after sign-in are not included yet.</b> Run <code>node scripts/capture-ui.cjs</code> with VCP_USER and VCP_PASS set, then <code>node scripts/build-ui-doc.cjs</code>.</div>'}
<ol class="toc">${toc}</ol>
${body}
</main></body></html>`

fs.writeFileSync(path.join(docs, 'VCP_UI_Screens.html'), html)
console.log('Wrote docs/VCP_UI_Screens.html with', shots.length, 'screens')
