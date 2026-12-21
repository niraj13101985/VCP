# Injects the shared navigation bar, a document-control strip and a glossary into every VCP document,
# and writes docs\index.html. Safe to re-run: existing blocks (between the VCP markers) are replaced.
# Edit the three document-control values below when the set is revised.
$DocVersion = '1.3'
$DocDate    = '2026-12-14'
$DocOwner   = 'VCP engineering team (named owner to be confirmed)'
$DocStatus  = 'Draft for engineering review'

$docs = $PSScriptRoot
$items = @(
  @{ n='1. Management Summary';    f='VCP_Management_Summary.html';  t='Management Summary' },
  @{ n='2. Requirements';          f='VCP_Requirements.html';        t='Requirements Specification' },
  @{ n='3. Architecture Diagram';  f='VCP_Architecture_Diagram.html';t='Architecture Diagram (zones)' },
  @{ n='4. Full Architecture';     f='VCP_Full_Architecture.html';   t='Full Architecture' },
  @{ n='5. DDP Export Flow';       f='VCP_DDP_Export_Flow.html';     t='DDP Export and Re-Export Flow' },
  @{ n='6. SDDP Import Flow';      f='VCP_SDDP_Import_Flow.html';    t='SDDP Import Flow' },
  @{ n='7. DB Schema';             f='jbdta_vcp_schema.html';        t='Database Schema' },
  @{ n='8. Path To Production';    f='VCP_Path_To_Production.html'; t='Path To Production' },
  @{ n='9. HLD';                   f='VCP_HLD.html';                 t='High Level Design' },
  @{ n='10. LLD';                   f='VCP_LLD.html';                 t='Low Level Design' },
  @{ n='11. API Sequence Flows';    f='VCP_API_Sequence_Flows.html';  t='API Sequence Flows' }
)
$desc = @{
 'VCP_Management_Summary.html'='One-page view: scope and status';
 'VCP_Path_To_Production.html'='Phases to production, production-readiness requirements, decisions needed and top risks';
 'VCP_Requirements.html'='Business requirements (what) and technical requirements (how), with traceability';
 'VCP_Architecture_Diagram.html'='Zones: user, application server, database server and external systems, with numbered protocols';
 'VCP_Full_Architecture.html'='Layered architecture with database tables, connection map, sequence, program access and deployment';
 'VCP_HLD.html'='High level design: context, components, flows, security, reliability, operations, deployment';
 'VCP_LLD.html'='Low level design: classes, REST API, 3DX call steps, config, jobs, known gaps';
 'VCP_API_Sequence_Flows.html'='Sequence diagrams for every API flow, from register and login to export, check-in and purge';
 'VCP_DDP_Export_Flow.html'='DDP lifecycle, MFTS export, supplier tracking and re-export';
 'VCP_SDDP_Import_Flow.html'='SDDP import from supplier SFTP by cron job, review statuses and configuration';
 'jbdta_vcp_schema.html'='Database design: ER diagrams and table details'
}

$navCss = '<style>#vcpnav{background:#001f66;padding:0 16px;display:flex;flex-wrap:wrap;align-items:center;font:14px Segoe UI,Arial,sans-serif;position:relative;z-index:9999}#vcpnav a{color:#cfd8ef;text-decoration:none;padding:10px 12px;display:inline-block}#vcpnav a:hover{background:#0033a0;color:#fff}#vcpnav a.cur{background:#fff;color:#0033a0;font-weight:600}#vcpnav a.home{color:#fff;font-weight:700;margin-right:10px;border-right:1px solid #3a56a0}#vcpdoc{background:#eef2fa;border-bottom:1px solid #cfd8e6;padding:6px 18px;font:12.5px Segoe UI,Arial,sans-serif;color:#33415c;display:flex;flex-wrap:wrap;gap:6px 22px}#vcpdoc b{color:#0033a0}#vcpgloss{max-width:1400px;margin:18px auto;padding:8px 18px;background:#fff;border:1px solid #cfd8e6;border-radius:8px;font:13px Segoe UI,Arial,sans-serif;color:#1f2933}#vcpgloss summary{cursor:pointer;font-weight:700;color:#0033a0;font-size:14px}#vcpgloss table{border-collapse:collapse;width:100%;margin-top:8px}#vcpgloss th,#vcpgloss td{border:1px solid #d5dbe3;padding:4px 9px;text-align:left;vertical-align:top}#vcpgloss th{background:#e8eef9;width:190px}</style>'

$glossRows = @(
 @('DDP','Digital Data Package. An outbound package built in VCP and sent to a supplier.'),
 @('SDDP','Supplier Digital Data Package. An inbound package received from a supplier and reviewed in the Supplier Inbox.'),
 @('Program','A workspace. All packages, groups and inbox items belong to one program and are filtered by the X-Program-Id header.'),
 @('PLM Environment','A configured 3DX or MBSE server (for example DEV001) that packages can pull content from.'),
 @('3DX','3DEXPERIENCE platform: 3DPassport (sign-in) and 3DSpace (data).'),
 @('JBDTA','The custom 3DX services (boejbdtaservices) used to search and to request 3DXML / STEP exports.'),
 @('NAF','The 3DX-side service that generates the 3DXML / STEP file and posts it back to the VCP check-in API.'),
 @('MFTS','The managed file transfer service used to deliver packages to suppliers. VCP uploads to it over SFTP.'),
 @('MBSE / Cameo','Model-based systems engineering servers that can be a content source for a package.'),
 @('SFTP','SSH file transfer protocol, used for supplier import and MFTS export.'),
 @('SSE','Server-Sent Events. One-way stream from backend to browser used for live updates.'),
 @('JWT','JSON Web Token. The signed token the backend issues at login and checks on every request.'),
 @('OAuth2 / OIDC / IdP','Standard sign-in protocols and the identity provider that performs them. Planned for production, not built yet.'),
 @('TLS / HTTPS','Encryption of network traffic. Enabled in development with a local VCP CA certificate; production needs a company-issued certificate.'),
 @('Dev CA','The local VCP development certificate authority (vcp-dev-ca.cer). Each client PC and the NAF server must trust it.'),
 @('HA','High availability: more than one server so a single failure does not stop the service.'),
 @('MFA','Multi-factor authentication.'),
 @('ITAR / EAR','US export-control regulations that can apply to technical data in packages.'),
 @('Model manifest','XML file that describes one package content item (CAD, Architecture, Requirement or Behavioral model) for the consuming application. Attached to the package.'),
 @('Consuming application','The supplier tool that will open the delivered data (for example a CAD system). Chosen per content item before a manifest is generated.'),
 @('PLM Analytics','Read-only page with package, approval, supplier and job figures for the current program.')
)
$glossHtml = '<tr><th>Term</th><th>Meaning</th></tr>' + (($glossRows | ForEach-Object { '<tr><td><b>' + $_[0] + '</b></td><td>' + $_[1] + '</td></tr>' }) -join '')
$glossBlock = '<!--VCPGLOSS--><details id="vcpgloss"><summary>Glossary</summary><table>' + $glossHtml + '</table></details><!--/VCPGLOSS-->'

function Build-Nav($current, $title) {
  $links = foreach ($it in $items) {
    $cls = if ($it.f -eq $current) { ' class="cur"' } else { '' }
    '<a' + $cls + ' href="' + $it.f + '">' + $it.n + '</a>'
  }
  $homeLink = '<a class="home" href="index.html">VCP Documents</a>'
  $doc = '<div id="vcpdoc"><span><b>Document:</b> ' + $title + '</span><span><b>Version:</b> ' + $DocVersion + '</span><span><b>Status:</b> ' + $DocStatus + '</span><span><b>Date:</b> ' + $DocDate + '</span><span><b>Owner:</b> ' + $DocOwner + '</span></div>'
  return '<!--VCPNAV-->' + $navCss + '<div id="vcpnav">' + $homeLink + ($links -join '') + '</div>' + $doc + '<!--/VCPNAV-->'
}
function Inject($path, $nav) {
  $t = [IO.File]::ReadAllText($path)
  $t = [regex]::Replace($t, '(?s)<!--VCPNAV-->.*?<!--/VCPNAV-->', '')
  $t = [regex]::Replace($t, '(?s)<!--VCPGLOSS-->.*?<!--/VCPGLOSS-->', '')
  $t = [regex]::Replace($t, '(?i)(<body[^>]*>)', { param($m) $m.Groups[1].Value + $nav }, 1)
  $idx = $t.LastIndexOf('</body>')
  if ($idx -ge 0) { $t = $t.Insert($idx, $glossBlock) } else { $t = $t + $glossBlock }
  [IO.File]::WriteAllText($path, $t, (New-Object Text.UTF8Encoding($false)))
}

# Landing page (rebuilt each run)
$cards = foreach ($it in $items) {
  '<a class="card" href="' + $it.f + '"><h3>' + $it.n + '</h3><p>' + $desc[$it.f] + '</p></a>'
}
$index = '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>VCP Documents</title><style>body{font-family:Segoe UI,Arial,sans-serif;margin:0;background:#eef1f6;color:#1f2933}header{background:#0033a0;color:#fff;padding:22px 32px}header h1{margin:0;font-size:26px}header p{margin:4px 0 0;opacity:.85}main{max-width:1000px;margin:24px auto;padding:0 24px;display:grid;grid-template-columns:repeat(auto-fill,minmax(290px,1fr));gap:16px}.card{display:block;background:#fff;border:1px solid #d5dbe3;border-left:6px solid #0033a0;border-radius:6px;padding:14px 18px;text-decoration:none;color:inherit}.card:hover{box-shadow:0 2px 8px rgba(0,0,0,.2)}.card h3{margin:0 0 6px;color:#0033a0}.card p{margin:0;font-size:14px}</style></head><body><header><h1>VCP Supplier Collaboration - Documents</h1><p>Management summary, requirements, architecture, design, flows and database</p></header><main>' + ($cards -join '') + '</main><section style="max-width:1000px;margin:0 auto 30px;padding:0 24px"><h2 style="color:#0033a0;font-size:18px">Editable diagrams (draw.io)</h2><p style="font-size:14px">Open in diagrams.net, the draw.io desktop app or the VS Code extension. Each file has several pages.</p><ul style="font-size:14px;line-height:1.8"><li><a href="drawio/VCP_Architecture.drawio">VCP_Architecture.drawio</a> - zones, layers, deployment, program access</li><li><a href="drawio/VCP_DDP_Export_Flow.drawio">VCP_DDP_Export_Flow.drawio</a> - DDP lifecycle, export and re-export</li><li><a href="drawio/VCP_SDDP_Import_Flow.drawio">VCP_SDDP_Import_Flow.drawio</a> - SDDP import and review</li><li><a href="drawio/VCP_API_Sequence_Flows.drawio">VCP_API_Sequence_Flows.drawio</a> - 28 API sequence diagrams</li><li><a href="drawio/VCP_DB_Schema.drawio">VCP_DB_Schema.drawio</a> - ER overview and one page per area</li></ul></section></body></html>'
[IO.File]::WriteAllText((Join-Path $docs 'index.html'), $index, (New-Object Text.UTF8Encoding($false)))
Inject (Join-Path $docs 'index.html') (Build-Nav 'index.html' 'Document index')

foreach ($it in $items) {
  $p = Join-Path $docs $it.f
  if (Test-Path $p) { Inject $p (Build-Nav $it.f $it.t) } else { Write-Output ('missing: ' + $it.f) }
}
Write-Output 'done'
