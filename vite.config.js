import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import fs from 'node:fs'
import path from 'node:path'

// HTTPS: when vcp-local-auth-backend/certs/ssl.properties exists, the dev server serves https with the
// same certificate as the Spring Boot backend, and the proxy calls the backend over https.
// Delete or rename that file to go back to http for both.
function loadHttps () {
  const certDir = path.resolve(__dirname, 'vcp-local-auth-backend/certs')
  const propsFile = path.join(certDir, 'ssl.properties')
  const pfxFile = path.join(certDir, 'vcp-dev.p12')
  if (!fs.existsSync(propsFile) || !fs.existsSync(pfxFile)) return null
  const props = fs.readFileSync(propsFile, 'utf8')
  const enabled = /^server\.ssl\.enabled\s*=\s*true\s*$/m.test(props)
  const pw = (props.match(/^server\.ssl\.key-store-password\s*=\s*(.+)$/m) || [])[1]
  if (!enabled || !pw) return null
  return { pfx: fs.readFileSync(pfxFile), passphrase: pw.trim() }
}

const https = loadHttps()
const backend = (https ? 'https' : 'http') + '://localhost:3001'
// secure:false lets the proxy accept the self-signed development certificate of the backend
const proxyEntry = (extra = {}) => ({ target: backend, changeOrigin: true, secure: false, ...extra })

// Spring Boot backend API calls for the local DB and 3DX auth
export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    // Always 5173: the backend CORS list and the certificate URLs expect this port.
    // If 5173 is busy (an old dev server still running) Vite stops with an error instead of moving to 5174.
    port: 5173,
    strictPort: true,
    // Only the frontend source needs watching. The project folder also holds large non-frontend folders
    // (webapps ~126k files, javaserver, logs, backend); watching them stalled the dev server for seconds.
    watch: {
      ignored: [
        '**/webapps/**',
        '**/javaserver_26X_OOTB/**',
        '**/vcp-local-auth-backend/**',
        '**/logsImport/**',
        '**/logsExport/**',
        '**/logsMFTSEmails/**',
        '**/SI_METI_4/**',
        '**/BOE3DXMLExtrator/**',
        '**/JAR_FILE/**',
        '**/com/**',
        '**/docs/**',
        '**/dist/**',
        '**/localInbondFolder/**',
        '**/READ_INBOND_SDDP_CRON_JOB/**',
        '**/READ_MFTS_EMAILS_CRON_JOB/**',
        '**/MFTS_CRON_JOB/**',
        '**/CameoData/**',
        '**/%TEMP%/**'
      ]
    },
    ...(https ? { https } : {}),
    proxy: {
      '/api/local-auth': proxyEntry(),
      '/api/auth': proxyEntry(),
      '/api/proxy': proxyEntry({ timeout: 120000, proxyTimeout: 120000 }),
      '/api/health': proxyEntry(),
      '/config': proxyEntry()
    }
  }
})
