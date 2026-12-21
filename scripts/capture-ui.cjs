/**
 * Captures screenshots of the VCP UI with headless Microsoft Edge (Chrome DevTools Protocol, no extra packages).
 *
 *   node scripts/capture-ui.cjs                       -> public pages only (login, register, forgot password)
 *   set VCP_USER=...  &  set VCP_PASS=...             -> also every page after sign-in
 *   node scripts/capture-ui.cjs
 *
 * Optional env: VCP_URL (default https://localhost:5173), VCP_PROGRAM (program name to open, default first),
 *               VCP_OUT (default docs/screens), VCP_EDGE (path to msedge.exe).
 * Needs Node 22+ (built-in WebSocket / fetch). The password is only used to sign in; it is never written to disk.
 */
const { spawn } = require('child_process')
const fs = require('fs')
const os = require('os')
const path = require('path')

const BASE = process.env.VCP_URL || 'https://localhost:5173'
const OUT = path.resolve(process.env.VCP_OUT || 'docs/screens')
const USER = process.env.VCP_USER
const PASS = process.env.VCP_PASS
const WANT_PROGRAM = process.env.VCP_PROGRAM || ''
const EDGE = process.env.VCP_EDGE || [
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
].find(p => fs.existsSync(p))
const PORT = 9333
const W = 1440, H = 900
const sleep = ms => new Promise(r => setTimeout(r, ms))

if (!EDGE) { console.error('No Edge/Chrome found. Set VCP_EDGE.'); process.exit(1) }
fs.mkdirSync(OUT, { recursive: true })

let ws, nextId = 1
const pending = new Map()
function send (method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = nextId++
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
async function evaluate (expr) {
  const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true })
  if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description || r.exceptionDetails.text)
  return r.result.value
}
async function goto (url, wait = 1800) {
  await send('Page.navigate', { url })
  await sleep(wait)
}
async function shot (name, wait = 1500) {
  await sleep(wait)
  const r = await send('Page.captureScreenshot', { format: 'png' })
  fs.writeFileSync(path.join(OUT, name + '.png'), Buffer.from(r.data, 'base64'))
  console.log('  saved', name + '.png')
  return name
}

const manifest = []
async function capture (id, title, description, wait) {
  await shot(id, wait)
  manifest.push({ id, title, description })
}

async function main () {
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'vcp-capture-'))
  const edge = spawn(EDGE, [
    '--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`,
    '--ignore-certificate-errors', '--hide-scrollbars', `--window-size=${W},${H}`, 'about:blank'
  ], { stdio: 'ignore' })
  try {
    let target
    for (let i = 0; i < 40 && !target; i++) {
      await sleep(500)
      try {
        const list = await (await fetch(`http://127.0.0.1:${PORT}/json`)).json()
        target = list.find(t => t.type === 'page')
      } catch { /* not up yet */ }
    }
    if (!target) throw new Error('Edge did not start')
    ws = new WebSocket(target.webSocketDebuggerUrl)
    await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej })
    ws.onmessage = ev => {
      const m = JSON.parse(ev.data)
      if (m.id && pending.has(m.id)) {
        const p = pending.get(m.id); pending.delete(m.id)
        m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result)
      }
    }
    await send('Page.enable')
    await send('Runtime.enable')
    await send('Emulation.setDeviceMetricsOverride', { width: W, height: H, deviceScaleFactor: 1, mobile: false })

    // ── Public pages ──
    console.log('Public pages')
    await goto(BASE + '/login')
    await capture('01-login', 'Sign in', 'Username check, password and links to register and password reset.')
    await goto(BASE + '/register')
    await capture('02-register', 'Register', 'New user form. The role list shows role names only; Admin and Sysadmin cannot be chosen.')
    await goto(BASE + '/forgot-password')
    await capture('03-forgot-password', 'Forgot password', 'Request a reset link by e-mail.')

    if (!USER || !PASS) {
      console.log('\nVCP_USER / VCP_PASS not set: pages after sign-in were skipped.')
    } else {
      await goto(BASE + '/login')
      const login = await evaluate(`(async () => {
        const r = await fetch('/api/local-auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ username: ${JSON.stringify(USER)}, password: ${JSON.stringify(PASS)} }) })
        const j = await r.json().catch(() => ({}))
        const d = j.data || j
        if (!r.ok || !d.token) return { ok: false, status: r.status, message: j.message || j.error || '' }
        const fullName = [d.user?.firstName, d.user?.lastName].filter(Boolean).join(' ') || d.user?.username || ${JSON.stringify(USER)}
        localStorage.setItem('authToken', d.token)
        if (d.refreshToken) localStorage.setItem('refreshToken', d.refreshToken)
        localStorage.setItem('sessionId', d.sessionId || '')
        localStorage.setItem('username', fullName)
        localStorage.setItem('userFullName', fullName)
        localStorage.setItem('loginUsername', ${JSON.stringify(USER)})
        localStorage.setItem('email', d.user?.email || '')
        if (d.user?.role) localStorage.setItem('userRole', d.user.role)
        // Only so the CAD menu entry (shown for 3DX users) appears in the screenshots; no 3DX sign-in is made
        localStorage.setItem('securityContext', ${JSON.stringify(process.env.VCP_SECURITY_CONTEXT || 'ctx::capture')})
        return { ok: true, role: d.user?.role }
      })()`)
      if (!login.ok) throw new Error('Sign-in failed: ' + JSON.stringify(login))
      console.log('\nSigned in, role:', login.role)

      await goto(BASE + '/programs', 2500)
      await capture('04-select-program', 'Select a program', 'Programs the user may open. Choosing a program scopes all data to it.')

      const opened = await evaluate(`(() => {
        const links = [...document.querySelectorAll('a.prog-link')].filter(a => !a.querySelector('.mdi'))
        const want = ${JSON.stringify(WANT_PROGRAM)}.toLowerCase()
        const a = (want && links.find(l => l.textContent.trim().toLowerCase() === want)) || links[0]
        if (!a) return null
        const name = a.textContent.trim(); a.click(); return name
      })()`)
      if (!opened) throw new Error('No program link found on /programs')
      console.log('Program:', opened)
      await sleep(3500)

      const navCount = await evaluate(`document.querySelectorAll('.sidebar .nav-btn').length`)
      const labels = await evaluate(`[...document.querySelectorAll('.sidebar .nav-btn')].map(b => b.textContent.trim() || b.title || '')`)
      console.log('Menu entries:', navCount)
      // Keep the sidebar expanded in the screenshots
      await evaluate(`document.querySelector('.v-app-bar-nav-icon')?.click()`)
      await sleep(600)
      const names = await evaluate(`[...document.querySelectorAll('.sidebar .nav-btn .nav-label')].map(b => b.textContent.trim())`)
      const descr = {
        'Dashboard': 'Package and supplier dashboards: KPI cards and charts for the current program.',
        'Packages': 'Digital Data Packages (DDP) of the program with state, owner and actions.',
        'Exchanged': 'Packages sent to suppliers and their exchange status.',
        'Supplier Inbox': 'Supplier Digital Data Packages (SDDP) received from suppliers, with review status.',
        'MBSE Graph': 'Graph of an MBSE / Cameo model.',
        'CAD Viewer & Compare': 'View a STEP file in 3D, or compare a previous and a new file and create a PDF report.',
        'User Groups': 'Approval, notify and review groups of the program.',
        'Analytics': 'PLM analytics: KPIs, cycle time per state, throughput, aging, approvers and suppliers.',
        'App Privileges': 'RBAC permissions, user management, environments, programs and cron jobs (admin / sysadmin).'
      }
      for (let i = 0; i < navCount; i++) {
        const label = names[i] || labels[i] || ('menu-' + i)
        await evaluate(`document.querySelectorAll('.sidebar .nav-btn')[${i}].click()`)
        await sleep(2500)
        const slug = String(5 + i).padStart(2, '0') + '-' + label.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')
        await capture(slug, label, descr[label] || '', 800)

        if (label === 'App Privileges') {
          const tabs = await evaluate(`[...document.querySelectorAll('.admin-tab-btn')].map(b => b.textContent.trim())`)
          for (let t = 0; t < tabs.length; t++) {
            await evaluate(`document.querySelectorAll('.admin-tab-btn')[${t}].click()`)
            await sleep(1800)
            await capture(slug + '-' + String(t + 1) + '-' + tabs[t].toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, ''),
              'App Privileges: ' + tabs[t], '', 600)
          }
        }
      }

      // Package details of the first package
      await evaluate(`[...document.querySelectorAll('.sidebar .nav-btn')].find(b => /Packages/.test(b.textContent))?.click()`)
      await sleep(2500)
      const clicked = await evaluate(`(() => { const a = document.querySelector('a.pkg-link, .v-data-table tbody tr a'); if (a) { a.click(); return true } const r = document.querySelector('.v-data-table tbody tr'); if (r) { r.click(); return true } return false })()`)
      if (clicked) {
        await sleep(3500)
        await capture('20-package-details', 'Package details', 'Properties, contents, files, approval routes, workflow diagram and history of one package.', 800)
      }
    }
    fs.writeFileSync(path.join(OUT, 'manifest.json'), JSON.stringify(manifest, null, 2))
    console.log('\nDone:', manifest.length, 'screenshots in', OUT)
  } finally {
    try { ws?.close() } catch {}
    edge.kill()
    try { fs.rmSync(profile, { recursive: true, force: true }) } catch {}
  }
}
main().catch(e => { console.error('FAILED:', e.message); process.exit(1) })
