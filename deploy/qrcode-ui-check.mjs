// Local UI fixture only. Never connects to a payment service or creates real orders.
import http from 'node:http'
import fs from 'node:fs/promises'
import path from 'node:path'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
const root = path.resolve(import.meta.dirname, '..')
const require = createRequire(path.join(root, 'fastpay-merchant/package.json'))
await fs.mkdir(path.join(root, 'output/playwright'), { recursive: true })
await require('qrcode').toFile(path.join(root, 'output/playwright/fixture-qr.png'), 'wxp://fixture-not-payable', { width: 300 })
const records = []
const shops = [{ id: 12, merchantId: 7, shopName: '本地界面测试店铺', merchantName: '测试商户', shopNo: 'TEST', status: 1 }]
const channels = [{ id: 1, merchantId: 7, channelName: '本地微信通道', payType: 'wxpay', status: 1 }]
http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url, 'http://localhost')
    if (url.pathname.startsWith('/fastpay-server/api/')) {
      let data = {}
      if (url.pathname.endsWith('/shop/page')) data = { records: shops, total: 1 }
      else if (url.pathname.endsWith('/shop/list')) data = shops
      else if (url.pathname.endsWith('/merchant/list')) data = [{ id: 7, merchantName: '测试商户' }]
      else if (url.pathname.endsWith('/channel/list')) data = channels
      else if (url.pathname.endsWith('/qrcode/page')) {
        const type = url.searchParams.get('qrcodeType')
        const list = records.filter(r => !type || r.qrcodeType === type)
        data = { records: list, total: list.length }
      } else if (url.pathname.endsWith('/qrcode') && req.method === 'POST') {
        let body = ''
        for await (const chunk of req) body += chunk
        data = JSON.parse(body)
        assert.equal(data.channelId, 1)
        assert.equal(data.qrcodeUrl, 'wxp://fixture-not-payable')
        assert.equal(data.shopId, 12)
        assert.ok(data.qrcodeType === 'NORMAL' ? data.fixedAmount === null : data.fixedAmount === 0.01)
        data.id = records.length + 1
        data.status = 1
        data.shopName = shops[0].shopName
        records.push(data)
      }
      res.setHeader('Content-Type', 'application/json; charset=utf-8')
      res.end(JSON.stringify({ code: 200, data }))
      return
    }
    if (url.pathname === '/fixture-results') {
      res.setHeader('Content-Type', 'application/json; charset=utf-8')
      res.end(JSON.stringify(records.map(({ qrcodeType, fixedAmount, channelId, shopId }) => ({ qrcodeType, fixedAmount, channelId, shopId }))))
      return
    }
    const match = /^\/(fastpay-merchant|fastpay-admin)\/(.*)$/.exec(url.pathname)
    if (!match) { res.writeHead(404); res.end(); return }
    const base = path.join(root, match[1], 'dist')
    let file = path.resolve(base, match[2] || 'index.html')
    if (!file.startsWith(base + path.sep)) throw new Error('Invalid path')
    try { await fs.access(file) } catch { file = path.join(base, 'index.html') }
    const types = { '.js': 'text/javascript', '.css': 'text/css', '.html': 'text/html', '.svg': 'image/svg+xml', '.png': 'image/png' }
    res.setHeader('Content-Type', types[path.extname(file)] || 'application/octet-stream')
    res.end(await fs.readFile(file))
  } catch (error) {
    res.writeHead(400, { 'Content-Type': 'application/json' })
    res.end(JSON.stringify({ code: 400, message: error.message }))
  }
}).listen(58006, '127.0.0.1', () => console.log('Local QR upload fixture: http://127.0.0.1:58006'))
