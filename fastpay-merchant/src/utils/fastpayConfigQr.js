const QR_TTL_MS = 120_000

export function createFastpayConfigQr(config, now = Date.now()) {
  const callback = new URL(config.callbackUrl)
  if (callback.protocol !== 'https:' || callback.search || callback.hash || callback.username || callback.password
    || !callback.pathname.endsWith('/api/notify/callback')) {
    throw new Error('回调地址必须为 HTTPS 且以 /api/notify/callback 结尾')
  }
  const secret = String(config.secret || '').trim()
  const wechatChannelId = Number(config.wechatChannelId)
  const alipayChannelId = Number(config.alipayChannelId)
  if (secret.length < 16 || secret.length > 256 || /[\u0000-\u001f\u007f]/.test(secret)) {
    throw new Error('API Secret 无效，请先检查商户密钥')
  }
  if (!Number.isSafeInteger(wechatChannelId) || !Number.isSafeInteger(alipayChannelId)
    || wechatChannelId < 0 || alipayChannelId < 0
    || (wechatChannelId === 0 && alipayChannelId === 0)
    || (wechatChannelId > 0 && wechatChannelId === alipayChannelId)) {
    throw new Error('至少启用一个平台通道，且通道 ID 必须有效')
  }
  return {
    type: 'fastpay-config',
    version: 1,
    expiresAt: now + QR_TTL_MS,
    callbackUrl: callback.href.replace(/\/$/, ''),
    secret,
    wechatChannelId,
    alipayChannelId
  }
}
