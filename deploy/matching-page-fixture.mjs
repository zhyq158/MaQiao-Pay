// Local browser fixture. No real QR codes, credentials or production requests.
import http from 'node:http'
import fs from 'node:fs/promises'
import path from 'node:path'
const root = path.resolve(import.meta.dirname, '../fastpay-merchant/dist')
const calls = new Map()
http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://127.0.0.1:58007')
  if (url.pathname === '/done') { res.end('Fixture merchant return successful'); return }
  if (url.pathname.startsWith('/fastpay-server/api/pay/')) {
    const order = url.pathname.split('/').at(-1)
    const isStatus = url.pathname.includes('/status/')
    if (isStatus) calls.set(order, (calls.get(order) || 0) + 1)
    const status = isStatus && (calls.get(order) || 0) >= 2 ? (order === 'CLOSED' ? 3 : 1) : 0
    const data = { orderNo: order, outTradeNo: 'FIXTURE_' + order, merchantNo: 'FIXTURE', amount: 1,
      payAmount: status === 1 ? 1 : null, status, qrcodeUrl: 'fixture-not-a-payment-code',
      qrcodeType: 'FIXED', fixedAmount: 1, shopName: '本地回归测试', subject: '仅测试页面，不可付款',
      payType: 'wxpay', expireTime: new Date(Date.now() + 600000).toISOString(),
      returnUrl: order === 'RETURN' ? 'http://127.0.0.1:58007/done' : '' }
    res.setHeader('Content-Type', 'application/json; charset=utf-8')
    res.end(JSON.stringify({ code: 200, data })); return
  }
  let file = path.resolve(root, url.pathname.replace(/^\/fastpay-merchant\//, '') || 'index.html')
  if (!file.startsWith(root + path.sep)) { res.writeHead(403); res.end(); return }
  try { await fs.access(file) } catch { file = path.join(root, 'index.html') }
  const types = { '.js': 'text/javascript', '.css': 'text/css', '.html': 'text/html', '.svg': 'image/svg+xml' }
  try { res.setHeader('Content-Type', types[path.extname(file)] || 'application/octet-stream'); res.end(await fs.readFile(file)) }
  catch { res.writeHead(404); res.end() }
}).listen(58007, '127.0.0.1', () => console.log('Isolated browser fixture: http://127.0.0.1:58007'))
