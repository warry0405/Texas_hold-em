import { chromium } from 'playwright-core'
import fs from 'node:fs'
import path from 'node:path'

const outDir = path.resolve(process.argv[2] || 'output/verification/2026-11-29-frontend')
fs.mkdirSync(outDir, { recursive: true })
const base = 'http://127.0.0.1:5173'
const stamp = String(Date.now()).slice(-6)

const browser = await chromium.launch({
  executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
})
const context = await browser.newContext({ viewport: { width: 1366, height: 900 } })
const page = await context.newPage()
const errors = []
page.on('pageerror', (error) => errors.push('pageerror: ' + error.message))
page.on('console', (message) => {
  if (message.type() === 'error') errors.push('console: ' + message.text())
})

async function shot(name, fullPage = false) {
  await page.screenshot({ path: path.join(outDir, name), fullPage })
  console.log('shot', name)
}

try {
  await page.goto(base + '/login', { waitUntil: 'networkidle' })
  await shot('01-login.png')

  await page.getByRole('link', { name: '注册一个' }).click()
  await page.waitForURL('**/register')
  await page.screenshot({ path: path.join(outDir, '02-register.png') })

  const username = 'ui' + stamp
  await page.locator('input[autocomplete="username"]').fill(username)
  await page.locator('input[maxlength="16"]').fill('前端验收' + stamp.slice(-3))
  const passwords = page.locator('input[type="password"]')
  await passwords.nth(0).fill('DemoPass17')
  await passwords.nth(1).fill('DemoPass17')
  await page.getByRole('button', { name: '注册并登录' }).click()
  await page.waitForURL('**/lobby', { timeout: 15000 })
  await page.waitForSelector('text=公开房间', { timeout: 10000 })
  await shot('03-lobby.png')

  const createPanel = page.locator('.f-panel').last()
  await createPanel.locator('select').nth(0).selectOption('HUMAN_VS_BOT')
  await page.getByRole('button', { name: '创建房间' }).click()
  await page.waitForURL('**/rooms/**', { timeout: 15000 })
  await page.waitForSelector('text=我准备好了', { timeout: 15000 })
  await shot('04-table-waiting.png')

  await page.getByRole('button', { name: '我准备好了' }).click()
  await page.getByRole('button', { name: '开始牌局' }).click({ timeout: 15000 })
  await page.waitForSelector('text=牌局进行中', { timeout: 15000 })

  const deadline = Date.now() + 25000
  while (Date.now() < deadline) {
    const check = page.getByRole('button', { name: '过牌' })
    if (await check.isVisible().catch(() => false)) {
      await check.click().catch(() => {})
      await page.waitForTimeout(400)
      continue
    }
    const call = page.getByRole('button', { name: /跟注/ })
    if (await call.isVisible().catch(() => false)) {
      await call.click().catch(() => {})
      await page.waitForTimeout(400)
      continue
    }
    if (await page.locator('text=本手结算').isVisible().catch(() => false)) break
    await page.waitForTimeout(400)
  }
  await shot('05-table-playing.png')
  await page.waitForTimeout(800)

  await page.goto(base + '/history', { waitUntil: 'networkidle' })
  await page.waitForTimeout(600)
  await shot('06-history.png', true)
  const viewButton = page.getByRole('button', { name: '查看' }).first()
  if (await viewButton.isVisible().catch(() => false)) {
    await viewButton.click()
    await page.waitForTimeout(600)
    await shot('07-history-detail.png', true)
    const handButton = page.locator('.f-hand-list button').first()
    if (await handButton.isVisible().catch(() => false)) {
      await handButton.click()
      await page.waitForTimeout(600)
      await shot('08-history-hand.png', true)
    }
  }

  await page.goto(base + '/decks', { waitUntil: 'networkidle' })
  await page.waitForTimeout(600)
  await shot('09-decks.png', true)

  await page.goto(base + '/me', { waitUntil: 'networkidle' })
  await page.waitForTimeout(600)
  await shot('10-profile.png', true)

  await page.goto(base + '/rules', { waitUntil: 'networkidle' })
  await page.waitForTimeout(600)
  await shot('11-rules.png', true)

  fs.writeFileSync(path.join(outDir, 'console-errors.txt'), errors.join('\n') || 'none')
  console.log('errors:', errors.length)
} catch (error) {
  fs.writeFileSync(path.join(outDir, 'console-errors.txt'), errors.join('\n') + '\nFAILED: ' + error.message)
  await page.screenshot({ path: path.join(outDir, 'failure.png'), fullPage: true })
  console.error('FAILED', error)
  process.exitCode = 1
} finally {
  await browser.close()
}
