// Minimal static web server for the VCP documents. No dependencies; needs only Node.js.
// Usage:  node serve-docs.js [port] [host]
//   default: port 8088, host 127.0.0.1 (this machine only).
//   To share on the network pass host 0.0.0.0. The documents list security risks, so share only with intended readers.
const http = require('http')
const fs = require('fs')
const path = require('path')

const root = __dirname
const port = parseInt(process.argv[2] || '8088', 10)
const host = process.argv[3] || '127.0.0.1'

const types = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.json': 'application/json; charset=utf-8',
  '.zip': 'application/zip'
}

http.createServer((req, res) => {
  let rel
  try { rel = decodeURIComponent((req.url || '/').split('?')[0]) } catch { rel = '/' }
  if (rel === '/' || rel === '') rel = '/index.html'
  const file = path.normalize(path.join(root, rel))
  // Only serve files inside the docs folder
  if (file !== root && !file.startsWith(root + path.sep)) { res.writeHead(403); return res.end('Forbidden') }
  fs.readFile(file, (err, data) => {
    if (err) { res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' }); return res.end('Not found: ' + rel) }
    res.writeHead(200, {
      'Content-Type': types[path.extname(file).toLowerCase()] || 'application/octet-stream',
      'Cache-Control': 'no-cache'
    })
    res.end(data)
  })
}).listen(port, host, () => {
  console.log('VCP documents: http://' + (host === '0.0.0.0' ? 'localhost' : host) + ':' + port + '/')
})
