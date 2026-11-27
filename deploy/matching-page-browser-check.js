async (page) => {
  await page.goto('http://127.0.0.1:58007/fastpay-merchant/pay/POLL')
  await page.locator('.result-title').filter({ hasText: '支付成功' }).waitFor({ timeout: 12000 })
  await page.screenshot({ path: 'output/playwright/payment-polling-success.png', fullPage: true })
  console.log('PASS: WebSocket unavailable, polling displays confirmed success')
  await page.goto('http://127.0.0.1:58007/fastpay-merchant/pay/RETURN')
  await page.waitForURL('**/done?**', { timeout: 12000 })
  console.log('PASS: confirmed payment returns to configured merchant URL')
  await page.goto('http://127.0.0.1:58007/fastpay-merchant/pay/CLOSED')
  await page.getByText('订单已关闭', { exact: true }).waitFor({ timeout: 12000 })
  console.log('PASS: server-closed order stops showing payment QR')
}
