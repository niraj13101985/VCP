// API sequence pages (one page per flow). Same flows as VCP_API_Sequence_Flows.html.
'use strict'
const { Page, sequence } = require('./lib')

const D = { dashed: true }
const flows = [
  ['01 Login', ['User', 'Browser', 'AuthController / AuthService', 'JwtService', 'SQL Server'], [
    [0, 1, 'user name and password'], [1, 2, 'POST /login'], [2, 4, 'SELECT user + role'],
    { note: 'wrong password: FailedLogins + 1, lock at 5 -> 401 / 403' },
    [2, 4, 'FailedLogins = 0, LastLoginAt = now'], [2, 3, 'create access (30 min) + refresh (24 h) token'],
    [2, 4, 'INSERT Sessions'], [2, 1, 'token, refreshToken, sessionId, user', D], [1, 1, 'store in localStorage, go to /programs']]],
  ['02 Register', ['User', 'Browser', 'AuthService', 'SQL Server', 'Email (SMTP)'], [
    [0, 1, 'fill registration form'], [1, 2, 'POST /register'], [2, 3, 'username / email exists?'],
    { note: 'exists -> 409' }, [2, 2, 'BCrypt hash (12 rounds)'], [2, 3, 'INSERT Users'], [2, 1, '201 created', D], [2, 4, 'welcome email (async)', D]]],
  ['03 Token refresh', ['Browser', 'AuthService', 'SQL Server'], [
    [0, 1, 'API call with expired token'], [1, 0, '401', D], [0, 1, 'POST /refresh'], [1, 2, 'session valid, not revoked?'],
    [1, 2, 'update token hashes'], [1, 0, 'new access token', D], [0, 1, 'retry original call']]],
  ['04 Forgot / reset password', ['User', 'Browser', 'AuthService', 'SQL Server', 'Email (SMTP)'], [
    [0, 1, 'enter email'], [1, 2, 'POST /forgot-password'], [2, 3, 'INSERT PasswordResetTokens (hashed)'], [2, 4, 'reset link', D],
    [0, 1, 'open link, new password'], [1, 2, 'POST /reset-password'], [2, 3, 'token valid?'], [2, 3, 'new hash, unlock, FailedLogins = 0'], [2, 1, 'success', D]]],
  ['05 Logout', ['Browser', 'AuthService', 'SQL Server', 'ChangeEventService'], [
    [0, 1, 'POST /logout'], [1, 2, 'Sessions.IsRevoked = 1'], [1, 0, 'ok', D], [0, 3, 'close SSE stream'], [0, 0, 'clear localStorage, go to login']]],
  ['06 Programs and switch', ['User', 'Browser', 'ProgramController', 'SQL Server'], [
    [1, 2, 'GET /programs/mine'], { note: 'sysadmin: all Active programs | others: member programs only' }, [2, 3, 'programs, counts, group, members'],
    [2, 1, 'program rows', D], [0, 1, 'click program'], [1, 1, 'programId -> X-Program-Id on every call'], [0, 1, 'switch in header'], [1, 1, 'restart live updates, reload data']]],
  ['07 Live updates (SSE)', ['Browser', 'ChangeEventController', 'ChangeEventService', 'Any write API'], [
    [0, 1, 'POST /events/ticket'], [1, 0, 'one-time ticket (60 s)', D], [0, 1, 'GET /events/stream?ticket='], [1, 2, 'subscribe(programId)'],
    [2, 0, 'heartbeat every 25 s', D], [3, 2, 'publish(programId, topic)'], [2, 0, 'event (topic, version)', D],
    { note: 'stream lost -> poll GET /events/version' }]],
  ['08 Create package', ['User', 'Browser', 'PackageService', 'SQL Server'], [
    [0, 1, 'fill Create Package form'], [1, 2, 'POST /packages (+ X-Program-Id)'], { note: 'Automatic: every source environment must be Active, else 400' },
    [2, 3, 'INSERT Packages (DDP-#########)'], [2, 3, 'INSERT PackagePLMEnvironments'], [2, 3, 'workflow + history, auto-promote to In Work'], [2, 1, '201 package', D]]],
  ['09 Search 3DX', ['Browser', 'PlmSearchController', 'ThreeDxService', '3DPassport', '3DSpace / JBDTA'], [
    [0, 0, 'progress card: Validating user'], [0, 1, 'POST /plm/search'], [1, 2, 'sign in as logged-in user'], [2, 3, 'TGT + service ticket'],
    [2, 4, 'session, CSRF, pno/person'], { note: 'no account -> 403 (authenticate) | server down -> 503 (validate)' },
    [1, 4, 'read-only search'], [4, 1, 'JSON', D], [1, 3, 'logout'], [1, 0, 'result, card closes', D]]],
  ['10 Search MBSE', ['Browser', 'MbseSearchController', 'SQL Server', 'MBSE / Cameo'], [
    [0, 0, 'card asks user name + password'], [0, 1, 'POST /plm/mbse-search (+ credentials)'], [1, 2, 'PLMEnvironments (URL, fallback account)'],
    [1, 3, 'HTTPS basic auth with user credentials'], { note: '401/403 -> "You do not have an account on MBSE environment (X)"' }, [3, 1, 'JSON', D], [1, 0, 'result', D]]],
  ['11 Upload files', ['Browser', 'PackageFileController', 'File store', 'SQL Server'], [
    [0, 1, 'POST /files/{id}/upload (multipart)'], [1, 2, 'save file (any size)'], [1, 3, 'INSERT PackageFiles, history'], [1, 0, 'N file(s) uploaded', D]]],
  ['12 State transition', ['Browser', 'PackageService', 'SQL Server'], [
    [0, 1, 'GET /packages/{id}/transitions'], [1, 2, 'PackageStateTransitions'], [0, 1, 'POST /packages/{id}/transition'],
    { note: 'not allowed -> 400 | demote by non-admin -> 403' }, [1, 2, 'UPDATE Status, workflow, history'], [1, 0, 'from / to state', D]]],
  ['13 Approval', ['Owner', 'Approver', 'Browser', 'ApprovalService', 'SQL Server', 'Email'], [
    [0, 2, 'create route'], [2, 3, 'POST /approvals/{pkgId}'], [3, 4, 'ApprovalRoutes + ApprovalTasks'], [3, 5, 'task emails', D],
    [3, 4, 'package -> In Approval'], [1, 2, 'Approve or Reject'], [2, 3, 'PUT /approvals/tasks/{id}'],
    { note: 'Any: first approval releases | All: every task | Reject: back to In Work' }, [3, 5, 'result to owner', D]]],
  ['14 Generate 3DXML / STEP', ['User', 'Browser', 'PackageCheckinController', 'PlmSearchController', '3DSpace + JBDTA'], [
    [0, 1, 'click Generate'], [1, 3, 'jbdta-get settings (steps card)'], [1, 2, 'GET /files/checkin-info/{id}'], [2, 1, 'vcpPackageId, vcpCheckinUrl, vcpCheckinKey', D],
    [1, 3, 'POST /plm/jbdta-export'], [3, 4, 'postRequestToExtract3DXMLStepXMLManifest'], [4, 3, 'published (empty = Kafka error)', D], [3, 1, 'server message', D]]],
  ['15 NAF check-in', ['NAF 3DX', 'PackageCheckinController', 'File store', 'SQL Server', 'Browser'], [
    [0, 1, 'POST /files/checkin/{pkg} + X-VCP-Checkin-Key'], { note: 'wrong key -> 401/403 | extension not allowed -> 400' },
    [1, 2, 'save file'], [1, 3, 'PackageFiles, history'], [1, 0, '200 saved', D], [1, 4, 'SSE event, file list refreshes', D]]],
  ['16 Export to MFTS', ['User', 'Browser', 'PackageService', 'SFTP / MFTS', 'SQL Server'], [
    [0, 1, 'Export to MFTS'], [1, 2, 'POST /packages/{id}/export-mfts'], [2, 4, 'must be Released'], [2, 3, 'SFTP upload (in request)'],
    { note: 'job file missing -> dev mode simulates success (PR-30)' }, [2, 4, 'Status = Exchange, exchange row'], [2, 1, 'success / error', D]]],
  ['17 Re-export', ['User', 'Browser', 'PackageService', 'SFTP / MFTS', 'SQL Server'], [
    [0, 1, 'Re-Export'], [1, 2, 'POST /packages/{id}/re-exchange'], [2, 4, 'must be Exchange'], [2, 3, 'SFTP upload'],
    [2, 4, 'update exchange row, reset flags'], [2, 1, 'success / error', D]]],
  ['18 MFTS status', ['MFTS email cron', 'ExchangeService', 'SQL Server', 'Browser'], [
    [0, 0, 'read MFTS emails (IMAP)'], [0, 1, 'POST /exchange/mfts-status'], [1, 2, 'sent / received / failed + timestamps'], [1, 3, 'SSE event', D]]],
  ['19 SDDP import', ['Supplier', 'SFTP', 'Cron job', 'SupplierService', 'SQL Server'], [
    [0, 1, 'ZIP to /Boeing_Inbound'], [2, 1, 'download (every 60 s)'], [2, 2, 'parse manifest'], [2, 3, 'POST /supplier-packages/cron-create'],
    [3, 4, 'SupplierPackages (SDDP-#########)'], [2, 3, 'POST /{id}/cron-upload'], [3, 4, 'SupplierPackageFiles'], [2, 1, 'move to Archive / Failed']]],
  ['20 SDDP review', ['Reviewer', 'Browser', 'SupplierService', 'SQL Server'], [
    [1, 2, 'GET /supplier-packages'], [2, 3, 'program SDDPs'], [0, 1, 'open files'], [1, 2, 'POST /mark-reviewed/{fileId}'],
    [2, 3, 'ImportStatus = In Review'], [0, 1, 'accept / reject'], [1, 2, 'PUT /supplier-packages/{id}'], [2, 3, 'Ready / Imported / Rejected']]],
  ['21 User groups', ['Owner', 'Browser', 'GroupService', 'SQL Server'], [
    [1, 2, 'GET /groups/type/{type}'], [2, 1, 'groups + CanEdit', D], [0, 1, 'add member'], [1, 2, 'POST /groups/{id}/members'],
    { note: 'other program -> 404 | not owner -> 403' }, [2, 3, 'INSERT UserGroupMembers']]],
  ['22 Program members', ['Sysadmin', 'Browser', 'ProgramGroupService', 'SQL Server'], [
    [1, 2, 'GET /programs/{id}/members'], [0, 1, 'add user'], [1, 2, 'POST /programs/{id}/members'], [2, 3, 'INSERT member (sysadmin only)'],
    { note: 'program set Inactive -> all members removed, MEMBERS_AUTO_REMOVED' }]],
  ['23 Program purge', ['Daily job', 'Sysadmin', 'Browser', 'ProgramPurgeService', 'SQL Server'], [
    [0, 4, 'programs older than 180 days -> ProgramPurgeRequests'], [1, 2, 'open purge requests'], [2, 3, 'PUT /{id}/decide'],
    [3, 4, 'decision + ProgramPurgeHistory'], [2, 3, 'POST /{id}/execute'], [3, 4, 'delete program data, keep summary']]],
  ['24 PLM environments', ['Sysadmin', 'Browser', 'PLMEnvironmentController', 'SQL Server'], [
    [1, 2, 'GET /plm-environments'], [0, 1, 'add / edit'], [1, 2, 'POST or PUT'], [1, 2, 'PUT /{id}/status'], [2, 3, 'UPDATE PLMEnvironments'],
    { note: 'gap: GET /config/server-urls returns 3DX service secrets to the browser' }]],
  ['25 Cron job control', ['Sysadmin', 'Browser', 'CronJobController', 'CronJobManager', 'Scheduled jobs'], [
    [0, 1, 'switch a job on or off'], [1, 2, 'POST /admin/cron/{job}/toggle'], [2, 3, 'set flag (AppSettings cron.<job>.enabled)'],
    [3, 2, 'new state', D], [4, 3, 'isEnabled(job)? each tick'], { note: 'disabled -> job returns at once; markRun() records last run in memory' }]],
  ['26 Generate model manifest', ['User', 'Browser', 'PackageController / PackageService', '3DX (batch login)', 'File store', 'SQL Server'], [
    [0, 1, 'pick Consuming App, click Generate Manifest'], { note: 'no Consuming App -> blocked in the browser' },
    [1, 2, 'POST /packages/{id}/generate-manifest'], [2, 5, 'UPDATE Packages.ModelManifestType'],
    [2, 3, 'batch TGT, token, redirect, CSRF, Context (optional)'], [2, 2, 'build CAD / Architecture / Requirement / Behavioral XML'],
    [2, 4, 'store <Type>Manifest_<part>.xml (+ .html)'], [2, 5, 'INSERT PackageFiles, history MANIFEST_GENERATED'], [2, 1, 'message, Attachments refresh', D]]],
  ['27 Chat', ['User A', 'Browser A', 'ChatController / ChatService', 'SQL Server', 'Browser B'], [
    [1, 2, 'POST /chat/heartbeat (every 20 s)'], [2, 1, 'contacts: online in program + unread', D], [0, 1, 'type message'],
    [1, 2, 'POST /chat/messages {to, body}'], { note: 'recipient offline (no heartbeat for 90 s) -> 409' },
    [2, 3, 'INSERT ChatMessages'], [2, 4, 'SSE event "chat" to recipient', D], [4, 2, 'GET /chat/messages?with=A'],
    [1, 2, 'POST /chat/close'], { note: 'both users closed -> conversation deleted' }]],
  ['28 PLM Analytics', ['User', 'Browser', 'AnalyticsController', 'AnalyticsService', 'SQL Server'], [
    [0, 1, 'open PLM Analytics, pick range'], [1, 2, 'GET /analytics/overview?days=&agingDays='],
    { note: 'needs analytics.view and program membership (X-Program-Id)' },
    [2, 3, 'overview(programId, days, agingDays)'], [3, 4, 'summary, cycle time, throughput, aging, approvers, suppliers (read only)'],
    [3, 3, 'cron health from CronJobManager'], { note: 'a failing block returns null; the others still load' }, [2, 1, 'one JSON payload', D], [1, 1, 'cards, charts, tables, CSV export']]]
]

function pages () {
  return flows.map(([name, actors, steps]) => {
    const p = new Page('Seq ' + name)
    sequence(p, name.replace(/^\d+ /, ''), actors, steps, { colW: actors.length > 5 ? 230 : 260 })
    return p
  })
}

module.exports = { pages }
