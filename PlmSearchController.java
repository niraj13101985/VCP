<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>VCP - API Sequence Flows</title>
<style>
body{font-family:Segoe UI,Arial,sans-serif;margin:0;background:#f4f6f9;color:#1f2933}
header{background:#0033a0;color:#fff;padding:20px 32px}header h1{margin:0;font-size:24px}header p{margin:4px 0 0;opacity:.85}
.toc{background:#fff;border-bottom:1px solid #d5dbe3;padding:8px 32px;font-size:13.5px;line-height:1.9}
.toc a{color:#0033a0;text-decoration:none;margin-right:14px;white-space:nowrap}
main{max-width:1250px;margin:0 auto;padding:20px 28px}
section{background:#fff;border:1px solid #d5dbe3;border-radius:6px;padding:14px 22px;margin-bottom:20px;overflow:auto}
h2{color:#0033a0;border-bottom:2px solid #0033a0;padding-bottom:4px;margin:0 0 8px;font-size:19px}
.meta{font-size:13px;color:#33415c;margin:4px 0 10px}
.meta code{background:#eef1f6;padding:1px 5px;border-radius:3px}
.mermaid{text-align:center}
table{border-collapse:collapse;width:100%;font-size:13px;margin-top:8px}th,td{border:1px solid #d5dbe3;padding:5px 9px;text-align:left;vertical-align:top}th{background:#e8eef9}
.gap{background:#fff3e0;border:1px solid #ef6c00;border-radius:5px;padding:6px 12px;font-size:12.5px;margin-top:8px}
.rule{background:#e8f5e9;border:1px solid #66bb6a;border-radius:5px;padding:6px 12px;font-size:12.5px;margin-top:8px}
</style>
<script src="https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js"></script>
<script>mermaid.initialize({startOnLoad:true,securityLevel:'loose',theme:'default',sequence:{useMaxWidth:false,wrap:true,width:170,messageMargin:28,actorMargin:40}});</script>
</head><body><!--VCPNAV--><style>#vcpnav{background:#001f66;padding:0 16px;display:flex;flex-wrap:wrap;align-items:center;font:14px Segoe UI,Arial,sans-serif;position:relative;z-index:9999}#vcpnav a{color:#cfd8ef;text-decoration:none;padding:10px 12px;display:inline-block}#vcpnav a:hover{background:#0033a0;color:#fff}#vcpnav a.cur{background:#fff;color:#0033a0;font-weight:600}#vcpnav a.home{color:#fff;font-weight:700;margin-right:10px;border-right:1px solid #3a56a0}#vcpdoc{background:#eef2fa;border-bottom:1px solid #cfd8e6;padding:6px 18px;font:12.5px Segoe UI,Arial,sans-serif;color:#33415c;display:flex;flex-wrap:wrap;gap:6px 22px}#vcpdoc b{color:#0033a0}#vcpgloss{max-width:1400px;margin:18px auto;padding:8px 18px;background:#fff;border:1px solid #cfd8e6;border-radius:8px;font:13px Segoe UI,Arial,sans-serif;color:#1f2933}#vcpgloss summary{cursor:pointer;font-weight:700;color:#0033a0;font-size:14px}#vcpgloss table{border-collapse:collapse;width:100%;margin-top:8px}#vcpgloss th,#vcpgloss td{border:1px solid #d5dbe3;padding:4px 9px;text-align:left;vertical-align:top}#vcpgloss th{background:#e8eef9;width:190px}</style><div id="vcpnav"><a class="home" href="index.html">VCP Documents</a><a href="VCP_Management_Summary.html">1. Management Summary</a><a href="VCP_Requirements.html">2. Requirements</a><a href="VCP_Architecture_Diagram.html">3. Architecture Diagram</a><a href="VCP_Full_Architecture.html">4. Full Architecture</a><a href="VCP_HLD.html">5. HLD</a><a href="VCP_LLD.html">6. LLD</a><a class="cur" href="VCP_API_Sequence_Flows.html">7. API Sequence Flows</a><a href="VCP_DDP_Export_Flow.html">8. DDP Export Flow</a><a href="VCP_SDDP_Import_Flow.html">9. SDDP Import Flow</a><a href="jbdta_vcp_schema.html">10. DB Schema</a></div><div id="vcpdoc"><span><b>Document:</b> API Sequence Flows</span><span><b>Version:</b> 1.1</span><span><b>Status:</b> Draft for engineering review</span><span><b>Date:</b> 2026-12-11</span><span><b>Owner:</b> VCP engineering team (named owner to be confirmed)</span></div><!--/VCPNAV-->
<header><h1>VCP - API Sequence Flows</h1><p>From sign-in to supplier exchange. Every flow shows the browser, the backend filters, the database and the external systems. Base path of all VCP APIs: <code>/api/local-auth</code> unless noted.</p></header>
<div class="toc">
<a href="#c">Common request pipeline</a>
<a href="#f1">1 Register</a><a href="#f2">2 Login</a><a href="#f3">3 Token refresh</a><a href="#f4">4 Forgot / reset password</a><a href="#f5">5 Logout</a>
<a href="#f6">6 Programs page and switch</a><a href="#f7">7 Live updates (SSE)</a><a href="#f8">8 Create package</a><a href="#f9">9 Search 3DX content</a><a href="#f10">10 MBSE search</a>
<a href="#f11">11 Upload files</a><a href="#f12">12 State transition</a><a href="#f13">13 Approval</a><a href="#f14">14 Generate 3DXML/STEP</a><a href="#f15">15 NAF check-in</a>
<a href="#f16">16 Export to MFTS</a><a href="#f17">17 Re-export</a><a href="#f18">18 MFTS status</a><a href="#f19">19 SDDP import</a><a href="#f20">20 SDDP review</a>
<a href="#f21">21 User group</a><a href="#f22">22 Program members</a><a href="#f23">23 Program purge</a><a href="#f24">24 PLM environments</a><a href="#f25">25 Cron job control</a>
</div>
<main>

<section id="c"><h2>Common request pipeline (applies to every call below)</h2>
<div class="meta">The numbered flows show these steps as one box named <b>Filters</b> to stay readable.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser (SPA)
  participant F as Filters
  participant C as Controller
  participant S as Service
  participant D as SQL Server
  B->>F: HTTP request + Authorization: Bearer JWT + X-Program-Id
  F->>F: CORS check, rate limit (auth endpoints only)
  F->>D: JwtAuthFilter: load Sessions row (IsRevoked, ExpiresAt)
  D-->>F: session valid
  F->>C: authenticated user (role, permissions)
  C->>C: @RequirePermission check
  C->>S: call service with user and programId
  S->>D: ProgramContext.requireActive (program Active and member, sysadmin exempt)
  S->>D: business SQL
  D-->>S: rows
  S-->>C: result
  C-->>B: JSON (and ChangeEventInterceptor publishes a live-update topic after a successful write)
</div>
<div class="rule">Errors: 401 invalid, revoked or expired session. 403 missing permission, not a program member, inactive program or not the owner. 404 not found or in another program.</div></section>

<section id="f1"><h2>1. Register</h2>
<div class="meta"><code>POST /register</code> (public, rate limited). Rate limit 500 requests/min per client.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant A as AuthController / AuthService
  participant D as SQL Server
  participant M as Email (SMTP)
  U->>B: fill registration form
  B->>A: POST /register (username, email, password, names, roleId?)
  A->>D: SELECT Users WHERE Username or Email
  alt username or email exists
    D-->>A: conflict row
    A-->>B: 409 username or email already exists
  else new user
    A->>A: BCrypt hash (12 rounds)
    A->>D: INSERT Users (default role if none given)
    A-->>B: 201 created
    A-)M: welcome email to user and notice to admin (async, not blocking)
  end
</div>
<div class="gap">Gap: registration needs no authentication or approval (Requirements PR-02).</div></section>

<section id="f2"><h2>2. Login</h2>
<div class="meta"><code>POST /login</code> (public, rate limited). Local MS SQL account only; there is no 3DX sign-in at login.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant A as AuthController / AuthService
  participant J as JwtService
  participant D as SQL Server
  U->>B: username or email, password
  B->>A: POST /login
  A->>D: SELECT user + role WHERE Username or Email
  alt user not found, inactive or password wrong
    A->>D: FailedLogins + 1 (lock at 5)
    A-->>B: 401 invalid credentials (or locked message)
  else account locked
    A-->>B: 403 locked, reset your password
  else valid
    A->>D: FailedLogins = 0, LastLoginAt = now
    A->>J: create access token (30 min) and refresh token (24 h)
    A->>D: INSERT Sessions (hashes, ExpiresAt)
    A-->>B: token, refreshToken, sessionId, user (role, permissions)
    B->>B: store token and user data in localStorage
    B->>B: route to /programs
  end
</div></section>

<section id="f3"><h2>3. Token refresh and current user</h2>
<div class="meta"><code>POST /refresh</code>, <code>GET /me</code>, <code>PUT /me/profile</code>, <code>GET /roles</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant A as AuthController / AuthService
  participant D as SQL Server
  B->>A: any API call with expired access token
  A-->>B: 401
  B->>A: POST /refresh (refreshToken)
  A->>D: find session by refresh token, check not revoked and not expired
  alt valid
    A->>D: update Sessions with new token hashes
    A-->>B: new access token (and refresh token)
    B->>A: retry the original call
  else invalid
    A-->>B: 401
    B->>B: clear localStorage, go to login
  end
  B->>A: GET /me
  A->>D: user, role, permissions
  A-->>B: profile
</div></section>

<section id="f4"><h2>4. Forgot and reset password</h2>
<div class="meta"><code>POST /forgot-password</code>, <code>POST /reset-password</code> (both public, rate limited)</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant A as AuthService
  participant D as SQL Server
  participant M as Email (SMTP)
  U->>B: enter email
  B->>A: POST /forgot-password
  A->>D: find user, INSERT PasswordResetTokens (hashed token, expiry)
  A-)M: email with reset link
  A-->>B: generic success message
  U->>B: open link, enter new password
  B->>A: POST /reset-password (token, newPassword)
  A->>D: validate token not used or expired
  A->>D: UPDATE Users PasswordHash, IsLocked = 0, FailedLogins = 0, mark token used
  A-->>B: success, go to login
</div></section>

<section id="f5"><h2>5. Logout</h2>
<div class="meta"><code>POST /logout</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant A as AuthService
  participant D as SQL Server
  participant E as ChangeEventService
  B->>A: POST /logout (sessionId, token)
  A->>D: UPDATE Sessions SET IsRevoked = 1
  A-->>B: ok
  B->>E: close SSE stream (stopLiveUpdates)
  B->>B: clear localStorage, route to login
</div></section>

<section id="f6"><h2>6. Programs page and program switch</h2>
<div class="meta"><code>GET /programs/mine</code>, <code>GET /programs/active</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant F as Filters
  participant P as ProgramController
  participant D as SQL Server
  B->>F: GET /programs/mine
  F->>P: authenticated user
  alt sysadmin
    P->>D: all Active programs with DDP/SDDP counts, group name, member count
  else other roles
    P->>D: only programs where the user is a member of the program user group
  end
  P-->>B: program rows
  U->>B: click program name
  B->>B: localStorage.programId = id, route to dashboard
  Note over B,F: from now on useAuthApi adds X-Program-Id to every call
  U->>B: choose another program in the header dropdown
  B->>B: replace programId, restart live updates, reload dashboard data
</div></section>

<section id="f7"><h2>7. Live updates (SSE with polling fallback)</h2>
<div class="meta"><code>POST /events/ticket</code>, <code>GET /events/stream?ticket=</code> (public path), <code>GET /events/version</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant E as ChangeEventController
  participant S as ChangeEventService
  participant W as Any write API
  B->>E: POST /events/ticket (JWT + X-Program-Id)
  E-->>B: one-time ticket (60 s)
  B->>E: GET /events/stream?ticket=...
  E->>S: subscribe(programId)
  loop every 25 s
    S-->>B: heartbeat
  end
  W->>S: publish(programId, topic) after a successful write
  S-->>B: event(topic, version)
  B->>B: onLiveChange reloads the matching view
  Note over B,E: if the stream drops the browser polls GET /events/version and reloads when the version changes
</div></section>

<section id="f8"><h2>8. Create package (DDP)</h2>
<div class="meta"><code>POST /packages</code>. Single or multi source, Automatic or Manual.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant F as Filters
  participant P as PackageController / PackageService
  participant D as SQL Server
  U->>B: fill Create Package form (sources, mode)
  B->>F: POST /packages (+ X-Program-Id)
  F->>P: user, programId
  alt mode is Automatic
    P->>D: requireActiveEnvironments (each PLMEnvironments.Status)
    D-->>P: all Active?
    P-->>B: 400 if an environment is missing or Inactive
  end
  P->>D: INSERT Packages (Name DDP-nnnnnnnnn from identity, ProgramId, owner)
  P->>D: INSERT PackagePLMEnvironments (one row per source)
  P->>D: INSERT PackageWorkflow (Create) and PackageHistory (CREATED)
  P->>D: UPDATE Status = In Work (auto-promote), workflow and history rows
  P-->>B: 201 package (Name, Status In Work)
  Note over P,B: ChangeEventInterceptor publishes "packages" so other users see it
</div></section>

<section id="f9"><h2>9. Search 3DX content (per-call 3DX sign-in)</h2>
<div class="meta"><code>POST /plm/search</code>, <code>POST /plm/jbdta-get</code>. Fresh 3DX sign-in as the logged-in user on every call, then logout.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant P as PlmSearchController
  participant T as ThreeDxService
  participant D as SQL Server
  participant PP as 3DPassport
  participant SP as 3DSpace / JBDTA
  B->>P: POST /plm/search (serverName, query)
  P->>D: PLMEnvironments by ServerName (URLs, service name, secret)
  P->>P: whitelist check on the target path (read-only)
  P->>T: getHttpAuthForServer(username, server)
  T->>PP: login ticket then TGT
  T->>PP: service ticket for 3DSpace
  T->>SP: redirect with ticket, then CSRF token
  T->>SP: pno/person, resolve preferred security context
  alt user has no 3DX account
    P-->>B: 403 You don't have a 3DX User Account on (X)
  else server unreachable
    P-->>B: 503 The 3DX server (X) is not reachable or is down
  else ok
    P->>SP: read-only search or boejbdtaservices get*
    SP-->>P: JSON
    P->>PP: logout 3DSpace and 3DPassport
    P-->>B: result
  end
</div></section>

<section id="f10"><h2>10. MBSE (Cameo) search and graph</h2>
<div class="meta"><code>POST /plm/mbse-search</code>, <code>GET /cameo/graph</code>, <code>GET /cameo/packages</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant M as MbseSearchController
  participant D as SQL Server
  participant X as MBSE / Cameo server
  B->>M: POST /plm/mbse-search (server, query)
  M->>D: PLMEnvironments WHERE Platform = MBSE (URL and credentials)
  M->>X: HTTPS request with basic auth
  X-->>M: JSON
  M-->>B: result
  B->>M: GET /cameo/graph
  M-->>B: graph nodes and edges for the MBSE graph view
</div></section>

<section id="f11"><h2>11. Upload files and download</h2>
<div class="meta"><code>POST /files/{packageId}/upload</code> (permission <code>package.upload</code>), <code>GET /files/{packageId}</code>, <code>GET /files/download/{fileId}</code>, <code>GET /files/raw/{fileId}</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant F as Filters
  participant P as PackageFileController
  participant FS as File store (StorePath)
  participant D as SQL Server
  B->>F: POST /files/{packageId}/upload (multipart)
  F->>P: user with package.upload
  P->>FS: save each file (any size, 10 MB in-memory threshold)
  P->>D: INSERT PackageFiles (name, path, size, format)
  P->>D: INSERT PackageHistory (FILES_UPLOADED)
  P-->>B: N file(s) uploaded
  B->>P: GET /files/download/{fileId}
  P->>D: file path
  P->>FS: read file
  P-->>B: file stream
</div>
<div class="gap">Gap: no malware scan on upload (Requirements PR-21).</div></section>

<section id="f12"><h2>12. State transition</h2>
<div class="meta"><code>GET /packages/{id}/transitions</code>, <code>POST /packages/{id}/transition</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant B as Browser
  participant P as PackageService
  participant D as SQL Server
  B->>P: GET /packages/{id}/transitions
  P->>D: PackageStateTransitions WHERE FromState = current
  P-->>B: allowed next states
  B->>P: POST /packages/{id}/transition (toState, comments)
  P->>D: current Status
  P->>D: transition allowed? (FromState, ToState)
  alt not allowed
    P-->>B: 400 Invalid transition
  else demote and user is not admin or sysadmin
    P-->>B: 403 Only Admin or System Admin can demote
  else ok
    P->>D: UPDATE Packages.Status
    P->>D: INSERT PackageWorkflow and PackageHistory (STATE_CHANGE)
    P-->>B: message, fromState, toState
  end
</div></section>

<section id="f13"><h2>13. Approval route and task</h2>
<div class="meta"><code>POST /approvals/{pkgId}</code>, <code>PUT /approvals/tasks/{taskId}</code>, <code>PUT /approvals/{routeId}/cancel</code>, <code>GET /approvals/{pkgId}</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor O as Owner
  actor R as Approver
  participant B as Browser
  participant A as ApprovalService
  participant D as SQL Server
  participant M as EmailService
  O->>B: create approval route with approvers
  B->>A: POST /approvals/{pkgId}
  A->>D: INSERT ApprovalRoutes
  loop each approver with an email
    A->>D: INSERT ApprovalTasks
    A-)M: task assignment email
    A->>D: UPDATE EmailSentAt
  end
  A->>D: package Draft or In Work becomes In Approval (workflow and history rows)
  A-->>B: route created
  R->>B: open task, choose Approved or Rejected with comments
  B->>A: PUT /approvals/tasks/{taskId}
  A->>D: UPDATE ApprovalTasks (status, comments, ActionDate)
  alt approved, mode Any
    A->>D: cancel remaining pending tasks, complete route, package becomes Released
  else approved, mode All
    A->>D: wait until every task is approved, then complete route and Released
  else rejected (either mode)
    A->>D: cancel pending tasks, complete route, package In Approval returns to In Work (Demote)
  end
  A-)M: result email to owner
  A-->>B: updated route
</div>
</section>

<section id="f14"><h2>14. Generate 3DXML / STEP</h2>
<div class="meta"><code>GET /files/checkin-info/{packageId}</code>, <code>POST /plm/jbdta-export</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser (Generate page)
  participant K as PackageCheckinController
  participant P as PlmSearchController
  participant T as ThreeDxService
  participant SP as 3DSpace + JBDTA
  U->>B: click Generate export on a package row
  B->>K: GET /files/checkin-info/{packageId} (package.upload)
  K-->>B: vcpPackageId, vcpCheckinUrl, vcpCheckinKey
  B->>B: add vcp* values to the request fields
  B->>P: POST /plm/jbdta-export (multipart, serverName, packageId, fields)
  P->>T: fresh 3DX sign-in as the user (see flow 9)
  P->>P: overwrite vcp* fields with server-side values
  P->>SP: POST postRequestToExtract3DXMLStepXMLManifest
  SP-->>P: response (empty = Failed to publish request on Kafka)
  P->>T: logout 3DSpace and 3DPassport
  P-->>B: 3DX server message (green success or red error)
  Note over SP: 3DX / NAF generates the file asynchronously, completion is known only at check-in (flow 15)
</div>
<div class="gap">Gaps: the check-in key is returned to the browser and the callback uses HTTP (PR-11, PR-12); no stored request status or retry (PR-31).</div></section>

<section id="f15"><h2>15. NAF check-in of the generated file</h2>
<div class="meta"><code>POST /files/checkin/{packageIdOrName}</code> (public path, key required). Header <code>X-VCP-Checkin-Key</code>; fields <code>file</code>, <code>requestedBy</code>, <code>sourceEnv</code>.</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant N as NAF 3DX
  participant K as PackageCheckinController
  participant KP as CheckinKeyProvider
  participant FS as File store
  participant D as SQL Server
  participant E as ChangeEventService
  participant B as Browser (open package)
  N->>K: POST /files/checkin/{packageIdOrName} (multipart + X-VCP-Checkin-Key)
  K->>KP: compare key (property, env var or AppSettings checkin.api-key)
  alt key missing or wrong
    K-->>N: 401 or 403
  else
    K->>D: resolve package by Id or Name
    K->>K: extension in 3dxml, stp, step, stpx, stepx, zip?
    K->>FS: save file
    K->>D: INSERT PackageFiles, PackageHistory
    K->>E: publish(programId, "packages")
    K-->>N: 200 saved
    E-->>B: SSE event, file list refreshes
  end
</div></section>

<section id="f16"><h2>16. Export to MFTS (Released to Exchange)</h2>
<div class="meta"><code>POST /packages/{id}/export-mfts</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant P as PackageService.exportToMfts
  participant FS as File store
  participant J as JavaProcessRunner
  participant SF as SFTP / MFTS
  participant D as SQL Server
  U->>B: click Export to MFTS
  B->>P: POST /packages/{id}/export-mfts (exportedAt)
  P->>D: package must be Released
  P->>D: PackageFiles named *Boeing_81205_*
  P->>FS: copy files to MFTS outbound folder
  P->>J: compile and run jbdtasvc_SFTP_DDP_File_Transfer (inside this request)
  J->>SF: SFTP upload
  SF-->>J: output text
  P->>FS: delete outbound copies
  alt success text found, or job file missing (dev mode simulates success)
    P->>D: Packages.Status = Exchange
    P->>D: INSERT PackageWorkflow, PackageHistory (EXPORTED_MFTS)
    P->>D: INSERT PackageExchangeStatus (SentToMFTS = 1, ExportFileName)
    P-->>B: success, newStatus Exchange
  else failure
    P->>D: PackageHistory EXPORT_MFTS_FAILED
    P-->>B: error, package stays Released
  end
</div>
<div class="gap">Gaps: runs inside the user's request and can simulate success (PR-30, PR-32).</div></section>

<section id="f17"><h2>17. Re-export (package already in Exchange)</h2>
<div class="meta"><code>POST /packages/{id}/re-exchange</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor U as User
  participant B as Browser
  participant P as PackageService.reExchange
  participant J as JavaProcessRunner
  participant SF as SFTP / MFTS
  participant D as SQL Server
  U->>B: click Re-Export
  B->>P: POST /packages/{id}/re-exchange
  P->>D: package must be in Exchange (else 400)
  P->>D: PackageFiles named *Boeing_81205_* (none = 400)
  P->>J: copy to outbound, run SFTP job, write reexchange_*.log
  J->>SF: SFTP upload
  alt success
    P->>D: UPDATE PackageExchangeStatus (SentToMFTS = 1, supplier and received flags cleared, comments)
    P->>D: PackageHistory RE_EXCHANGED
    P-->>B: success
  else failure
    P->>D: PackageHistory RE_EXCHANGE_FAILED
    P-->>B: error
  end
</div>
<div class="gap">Gap: the earlier exchange record is overwritten (PR-33).</div></section>

<section id="f18"><h2>18. MFTS status update (supplier receipt)</h2>
<div class="meta"><code>POST /exchange/mfts-status</code> (called by the MFTS email-reading cron job)</div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant C as READ_MFTS_EMAILS cron job
  participant X as ExchangeController / ExchangeService
  participant D as SQL Server
  participant E as ChangeEventService
  participant B as Browser (Exchange screen)
  C->>C: read MFTS notification emails
  C->>X: POST /exchange/mfts-status (package, success or failed)
  X->>D: UPDATE PackageExchangeStatus (SentToSupplier / ReceivedBySupplier = 1 with timestamps, or FailedToReceive = 1)
  X->>E: publish(programId, "exchange")
  E-->>B: SSE event, status icons refresh
</div></section>

<section id="f19"><h2>19. SDDP import by cron job</h2>
<div class="meta"><code>POST /supplier-packages/cron-create</code>, <code>POST /supplier-packages/{id}/cron-upload</code>, <code>POST /supplier-packages/parse-zip</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant S as Supplier
  participant SF as SFTP /Boeing_Inbound
  participant C as SddpInboundCronJob
  participant J as SFTP downloader + VCP_SDDPImportProcessor
  participant API as SupplierController / SupplierService
  participant D as SQL Server
  participant E as ChangeEventService
  S->>SF: place ZIP package
  loop every 60 s
    C->>J: compile and run with -D settings
    J->>SF: list and download ZIPs (via Staging folder)
    J->>J: open ZIP, read manifest XML (ConsumingApplication, Sender, Project)
    J->>API: POST /supplier-packages/cron-create
    API->>D: INSERT SupplierPackages (SDDP-nnnnnnnnn, ProgramId from code or default)
    API->>D: INSERT SupplierPackageHistory (CREATED by SDDP Cron Job)
    J->>API: POST /supplier-packages/{id}/cron-upload (ZIP)
    API->>D: INSERT SupplierPackageFiles
    API->>E: publish(programId, "supplier")
    J->>SF: move to Archive (ok) or Failed (error)
    J-)J: creation email via BOE_SDDPCreationEmailSender
  end
  C->>C: keep log in logsImport, delete empty logs
</div>
<div class="gap">Gaps: jobs compile Java each cycle (PR-34); supplier is not checked and the program comes from the file or a default (PR-23).</div></section>

<section id="f20"><h2>20. SDDP review in the Supplier Inbox</h2>
<div class="meta"><code>GET /supplier-packages</code> (list), <code>GET /{id}/files</code>, <code>GET /download/{fileId}</code>, <code>POST /mark-reviewed/{fileId}</code>, <code>PUT /supplier-packages/{id}</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor R as Reviewer
  participant B as Browser
  participant S as SupplierService
  participant D as SQL Server
  B->>S: GET /supplier-packages (X-Program-Id)
  S->>D: SupplierPackages for the program (plus cron-imported ones with no creator)
  S-->>B: list with ImportStatus
  R->>B: open files
  B->>S: GET /supplier-packages/{id}/files, GET /download/{fileId}
  R->>B: mark file reviewed
  B->>S: POST /mark-reviewed/{fileId}
  S->>D: ImportStatus = In Review (history entry)
  R->>B: accept or reject
  B->>S: PUT /supplier-packages/{id} (importStatus, rejectionComment)
  S->>D: Ready For Import, Imported, Rejected or Failed (history entry)
  S-->>B: Updated
  Note over S,D: DELETE is refused while status is In Review or Ready For Import
</div></section>

<section id="f21"><h2>21. User group (approval and notify) per program</h2>
<div class="meta"><code>GET /groups/type/{type}</code>, <code>PUT /groups/{id}</code>, <code>POST /groups/{id}/members</code>, <code>DELETE /groups/members/{memberId}</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor O as Group owner
  participant B as Browser
  participant G as GroupController / GroupService
  participant D as SQL Server
  B->>G: GET /groups/type/{type} (X-Program-Id)
  G->>D: UserGroups WHERE ProgramId = current
  G-->>B: groups with CanEdit flag
  O->>B: add a member
  B->>G: POST /groups/{id}/members
  G->>D: requireGroup(id, programId, user, requireOwner = true)
  alt group is in another program
    G-->>B: 404
  else caller is not the owner
    G-->>B: 403
  else
    G->>D: INSERT UserGroupMembers
    G-->>B: ok (SSE refreshes other users)
  end
</div></section>

<section id="f22"><h2>22. Program membership (sysadmin)</h2>
<div class="meta"><code>GET /programs/{id}/members</code>, <code>POST /programs/{id}/members</code>, <code>DELETE /programs/{id}/members/{userId}</code>, <code>GET /users/search</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor A as Sysadmin
  participant B as Browser (Program group dialog)
  participant P as ProgramController / ProgramGroupService
  participant D as SQL Server
  B->>P: GET /programs/{id}/members
  P->>D: ProgramUserGroupMembers for the program group
  P-->>B: members (members can view, only sysadmin can change)
  A->>B: search a user and click Add
  B->>P: GET /users/search?q=...
  B->>P: POST /programs/{id}/members (userId)
  P->>D: sysadmin check, INSERT ProgramUserGroupMembers
  P-->>B: ok
  A->>B: remove a user
  B->>P: DELETE /programs/{id}/members/{userId}
  P->>D: DELETE member
  P-->>B: ok
  Note over P,D: Setting a program Inactive (PUT /programs/{id}/status) removes all members and logs MEMBERS_AUTO_REMOVED
</div></section>

<section id="f23"><h2>23. Program purge workflow</h2>
<div class="meta"><code>GET /program-purge-requests</code>, <code>PUT /program-purge-requests/{id}/decide</code>, <code>POST /program-purge-requests/{id}/execute</code>, <code>GET /program-purge-history</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  participant C as Daily purge job
  actor A as Sysadmin
  participant B as Browser
  participant P as ProgramController / ProgramPurgeService
  participant D as SQL Server
  C->>D: programs older than 180 days
  C->>D: INSERT ProgramPurgeRequests (pending)
  A->>B: open Boeing Programs, Purge requests
  B->>P: GET /program-purge-requests
  P-->>B: pending requests
  A->>B: approve, reject or extend, with comments
  B->>P: PUT /program-purge-requests/{id}/decide
  P->>D: UPDATE request, INSERT ProgramPurgeHistory
  A->>B: execute an approved request
  B->>P: POST /program-purge-requests/{id}/execute
  P->>D: delete the program's packages, files, supplier data (program row kept)
  P->>D: Programs: PurgedBy, PurgedAt, PurgedDDP/SDDPCount, INSERT ProgramPurgeHistory
  P-->>B: summary
</div></section>

<section id="f24"><h2>24. PLM environments and server list</h2>
<div class="meta"><code>GET /config/server-urls</code>, <code>GET/POST /plm-environments</code>, <code>PUT /plm-environments/{id}</code>, <code>PUT /plm-environments/{id}/status</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor A as Sysadmin
  participant B as Browser
  participant P as PLMEnvironmentController
  participant D as SQL Server
  B->>P: GET /plm-environments
  P->>D: PLMEnvironments (Platform, ServerName, URLs, Status)
  P-->>B: list
  A->>B: add or edit an environment
  B->>P: POST or PUT /plm-environments
  P->>D: INSERT or UPDATE
  A->>B: set Active or Inactive
  B->>P: PUT /plm-environments/{id}/status
  P->>D: UPDATE Status
  Note over P,D: Inactive environments are rejected for new Automatic packages (flow 8)
  B->>P: GET /config/server-urls
  P-->>B: Active 3DX entries (Label|passportUrl|spaceUrl|serviceName|serviceSecret), batch service identifier and security context, MBSE server names only
</div>
<div class="gap">Gap: <code>GET /config/server-urls</code> returns each 3DX service name and secret to the browser. MBSE credentials stay on the server. Secrets should stay server-side (Requirements PR-10, PR-13).</div></section>

<section id="f25"><h2>25. Cron job control and health</h2>
<div class="meta"><code>POST /admin/cron/{jobName}/enable | disable | toggle</code>, <code>GET /api/health</code></div>
<div class="mermaid">
sequenceDiagram
  autonumber
  actor A as Sysadmin
  participant B as Browser
  participant C as CronJobController
  participant M as CronJobManager
  participant J as Scheduled jobs
  A->>B: switch a job on or off
  B->>C: POST /admin/cron/{jobName}/toggle
  C->>M: set enabled flag
  M-->>C: new state
  C-->>B: state
  loop each schedule tick
    J->>M: isEnabled(job)?
    M-->>J: yes runs, no returns at once
  end
  B->>C: GET /api/health
  C->>C: SELECT 1 on the database
  C-->>B: status ok, database connected
</div>
<div class="gap">The health endpoint checks the database only. It does not check SFTP, 3DX or the cron jobs (PR-40).</div>
</section>

</main><!--VCPGLOSS--><details id="vcpgloss"><summary>Glossary</summary><table><tr><th>Term</th><th>Meaning</th></tr><tr><td><b>DDP</b></td><td>Digital Data Package. An outbound package built in VCP and sent to a supplier.</td></tr><tr><td><b>SDDP</b></td><td>Supplier Digital Data Package. An inbound package received from a supplier and reviewed in the Supplier Inbox.</td></tr><tr><td><b>Program</b></td><td>A workspace. All packages, groups and inbox items belong to one program and are filtered by the X-Program-Id header.</td></tr><tr><td><b>PLM Environment</b></td><td>A configured 3DX or MBSE server (for example DEV001) that packages can pull content from.</td></tr><tr><td><b>3DX</b></td><td>3DEXPERIENCE platform: 3DPassport (sign-in) and 3DSpace (data).</td></tr><tr><td><b>JBDTA</b></td><td>The custom 3DX services (boejbdtaservices) used to search and to request 3DXML / STEP exports.</td></tr><tr><td><b>NAF</b></td><td>The 3DX-side service that generates the 3DXML / STEP file and posts it back to the VCP check-in API.</td></tr><tr><td><b>MFTS</b></td><td>The managed file transfer service used to deliver packages to suppliers. VCP uploads to it over SFTP.</td></tr><tr><td><b>MBSE / Cameo</b></td><td>Model-based systems engineering servers that can be a content source for a package.</td></tr><tr><td><b>SFTP</b></td><td>SSH file transfer protocol, used for supplier import and MFTS export.</td></tr><tr><td><b>SSE</b></td><td>Server-Sent Events. One-way stream from backend to browser used for live updates.</td></tr><tr><td><b>JWT</b></td><td>JSON Web Token. The signed token the backend issues at login and checks on every request.</td></tr><tr><td><b>OAuth2 / OIDC / IdP</b></td><td>Standard sign-in protocols and the identity provider that performs them. Planned for production, not built yet.</td></tr><tr><td><b>TLS</b></td><td>Encryption of network traffic (HTTPS). Not yet enabled on the application endpoints.</td></tr><tr><td><b>HA</b></td><td>High availability: more than one server so a single failure does not stop the service.</td></tr><tr><td><b>MFA</b></td><td>Multi-factor authentication.</td></tr><tr><td><b>ITAR / EAR</b></td><td>US export-control regulations that can apply to technical data in packages.</td></tr></table></details><!--/VCPGLOSS--></body></html>
