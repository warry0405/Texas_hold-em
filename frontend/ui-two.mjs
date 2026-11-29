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
const errors = []

async function register(context, username, nickname) {
  const page = await context.newPage()
  await page.goto(base + '/register', { waitUntil: 'networkidle' })
  await page.locator('input[autocomplete="username"]').fill(username)
  await page.locator('input[maxlength="16"]').fill(nickname)
  const passwords = page.locator('input[type="password"]')
  await passwords.nth(0).fill('DemoPass17')
  await passwords.nth(1).fill('DemoPass17')
  await page.getByRole('button', { name: '注册并登录' }).click()
  await page.waitForURL('**/lobby', { timeout: 15000 })
  return page
}

try {
  const contextA = await browser.newContext({ viewport: { width: 1366, height: 900 } })
  const contextB = await browser.newContext({ viewport: { width: 1366, height: 900 } })
  for (const context of [contextA, contextB]) {
    context.on('page', (page) => {
      page.on('pageerror', (error) => errors.push('pageerror: ' + error.message))
      page.on('console', (message) => {
        if (message.type() === 'error' && !message.text().includes('401')) errors.push('console: ' + message.text())
      })
    })
  }

  const alice = await register(contextA, 'twoA' + stamp, '联机甲')
  await alice.locator('.f-panel').last().locator('select').nth(1).selectOption('PRIVATE')
  await alice.getByRole('button', { name: '创建房间' }).click()
  await alice.waitForURL('**/rooms/**', { timeout: 15000 })
  await alice.waitForSelector('text=我准备好了', { timeout: 15000 })
  const header = await alice.locator('h2').first().innerText()
  const code = (header.match(/\d{6}/) || [])[0]
  if (!code) throw new Error('room code missing: ' + header)
  console.log('room code', code)

  const bob = await register(contextB, 'twoB' + stamp, '联机乙')
  await bob.locator('input[maxlength="6"]').fill(code)
  await bob.getByRole('button', { name: '加入房间' }).click()
  await bob.waitForURL('**/rooms/**', { timeout: 15000 })
  await bob.waitForSelector('text=我准备好了', { timeout: 15000 })

  await alice.getByRole('button', { name: '我准备好了' }).click()
  await bob.getByRole('button', { name: '我准备好了' }).click()
  await alice.waitForTimeout(600)
  await alice.getByRole('button', { name: '开始牌局' }).click({ timeout: 15000 })
  await alice.waitForSelector('text=牌局进行中', { timeout: 15000 })
  await bob.waitForSelector('text=牌局进行中', { timeout: 15000 })

  const deadline = Date.now() + 30000
  while (Date.now() < deadline) {
    for (const page of [alice, bob]) {
      const check = page.getByRole('button', { name: '过牌' })
      if (await check.isVisible().catch(() => false)) {
        await check.click().catch(() => {})
        await page.waitForTimeout(250)
      }
      const call = page.getByRole('button', { name: /跟注/ })
      if (await call.isVisible().catch(() => false)) {
        await call.click().catch(() => {})
        await page.waitForTimeout(250)
      }
    }
    if (
      (await alice.locator('text=本手结算').isVisible().catch(() => false)) ||
      (await bob.locator('text=本手结算').isVisible().catch(() => false))
    ) {
      break
    }
    await alice.waitForTimeout(300)
  }

  await alice.screenshot({ path: path.join(outDir, '12-two-player-a.png'), fullPage: true })
  await bob.screenshot({ path: path.join(outDir, '13-two-player-b.png'), fullPage: true })
  fs.writeFileSync(path.join(outDir, 'two-player-errors.txt'), errors.join('\n') || 'none')
  console.log('two-player ok, errors:', errors.length)
} catch (error) {
  fs.writeFileSync(path.join(outDir, 'two-player-errors.txt'), errors.join('\n') + '\nFAILED: ' + error.message)
  console.error('FAILED', error)
  process.exitCode = 1
} finally {
  await browser.close()
}
