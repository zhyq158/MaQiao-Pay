import test from 'node:test'
import assert from 'node:assert/strict'
import { createFastpayConfigQr } from '../src/utils/fastpayConfigQr.js'

test('creates a complete expiring setup payload for enabled payment channels', () => {
  const now = 1_800_000_000_000
  const payload = createFastpayConfigQr({
    callbackUrl: 'https://your-domain.example/fastpay-server/api/notify/callback',
    secret: 'test-secret-long-enough',
    wechatChannelId: 11,
    alipayChannelId: 0
  }, now)

  assert.deepEqual(payload, {
    type: 'fastpay-config',
    version: 1,
    expiresAt: now + 120_000,
    callbackUrl: 'https://your-domain.example/fastpay-server/api/notify/callback',
    secret: 'test-secret-long-enough',
    wechatChannelId: 11,
    alipayChannelId: 0
  })
})

test('rejects missing credentials, malformed callback URLs, and disabled channels', () => {
  const valid = {
    callbackUrl: 'https://your-domain.example/fastpay-server/api/notify/callback',
    secret: 'test-secret-long-enough',
    wechatChannelId: 11,
    alipayChannelId: 12
  }
  for (const invalid of [
    { ...valid, secret: '' },
    { ...valid, callbackUrl: 'http://example.com/api/notify/callback' },
    { ...valid, wechatChannelId: 0, alipayChannelId: 0 },
    { ...valid, wechatChannelId: '11x' }
  ]) assert.throws(() => createFastpayConfigQr(invalid))
})
