// Runs the real payment component script with a fake clock and API; never contacts production.
import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { test } from 'node:test'

const file = new URL('../fastpay-merchant/src/views/pay/index.vue', import.meta.url)
const source = fs.readFileSync(file, 'utf8').split('<script setup>')[1].split('</script>')[0]
  .replace(/^import .*$/gm, '')

async function open(returnUrl = '') {
  const intervals = new Map()
  const timeouts = []
  const listeners = new Map()
  let nextId = 0
  let status = 0
  let unmount
  let socket
  let statusCalls = 0
  class Socket {
    static OPEN = 1
    constructor() { socket = this; this.readyState = 1 }
    close() { this.readyState = 3 }
    send() {}
  }
  const window = { location: { protocol: 'https:', host: 'fixture.invalid', href: '' },
    addEventListener: (key, fn) => listeners.set('window:' + key, fn),
    removeEventListener: key => listeners.delete('window:' + key) }
  const document = { visibilityState: 'visible',
    addEventListener: (key, fn) => listeners.set('document:' + key, fn),
    removeEventListener: key => listeners.delete('document:' + key) }
  const context = { ref: value => ({ value }), computed: fn => ({ get value() { return fn() } }),
    useRoute: () => ({ params: { orderNo: 'FIXTURE' } }), useRouter: () => ({ push() {} }),
    onMounted() {}, onUnmounted: fn => { unmount = fn }, showToast() {}, console: { log() {}, error() {} },
    QRCode: { toDataURL: async () => 'data:image/png;base64,fixture' }, WebSocket: Socket,
    getPayPageData: async () => ({ code: 200, data: { orderNo: 'FIXTURE', outTradeNo: 'OUT', merchantNo: 'M',
      amount: 1, status: 0, expireTime: new Date(Date.now() + 600000).toISOString(), qrcodeUrl: 'fixture', returnUrl } }),
    getPayStatus: async () => { statusCalls++; return { code: 200, data: { status, payAmount: status === 1 ? 1 : null } } },
    setInterval: (fn, ms) => { const id = ++nextId; intervals.set(id, { fn, ms }); return id },
    clearInterval: id => intervals.delete(id), setTimeout: fn => timeouts.push(fn), clearTimeout() {},
    window, document }
  vm.runInNewContext(source + '\nglobalThis.component = { loadPayData, payData };', context)
  await context.component.loadPayData()
  await new Promise(setImmediate)
  return { ...context.component, intervals, timeouts, window, listeners,
    socket, unmount: () => unmount(), setStatus: value => { status = value }, calls: () => statusCalls }
}

test('automatically shows committed success even with no WebSocket delivery', async () => {
  const app = await open()
  const poll = [...app.intervals.values()].find(timer => timer.ms >= 2000 && timer.ms <= 5000)
  assert.ok(poll, 'missing automatic status query fallback')
  app.setStatus(1)
  await poll.fn()
  assert.equal(app.payData.value.status, 1)
  assert.equal(app.intervals.size, 0)
  assert.equal(app.socket.readyState, 3)
})

test('WebSocket success hint must be checked against persisted order', async () => {
  const app = await open()
  await app.socket.onmessage({ data: JSON.stringify({ type: 'PAY_SUCCESS', payAmount: '1.00' }) })
  await new Promise(setImmediate)
  assert.equal(app.payData.value.status, 0, 'unconfirmed push must not display payment success')
})

test('confirmed success redirects once when a return URL exists', async () => {
  const app = await open('https://merchant.invalid/complete')
  const poll = [...app.intervals.values()].find(timer => timer.ms >= 2000 && timer.ms <= 5000)
  assert.ok(poll)
  app.setStatus(1)
  await poll.fn()
  await poll.fn()
  assert.equal(app.timeouts.length, 1)
  app.timeouts[0]()
  assert.match(app.window.location.href, /^https:\/\/merchant.invalid\/complete\?order_no=FIXTURE&/)
})

test('unmount stops every interval and browser listener', async () => {
  const app = await open()
  app.socket.onopen()
  app.unmount()
  assert.equal(app.intervals.size, 0)
  assert.equal(app.listeners.size, 0)
  assert.equal(app.socket.readyState, 3)
})
