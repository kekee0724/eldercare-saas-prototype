#!/usr/bin/env node
/**
 * 「安伴」换名与图标预览验收截图：
 * - 09-anban-android-home.png  渲染图（按 Compose/Material3 视觉令牌渲染，源自真实接口数据）
 * - 10-anban-h5-brand.png      公网实拍（H5 品牌区）
 * - 11-anban-site-brand.png    公网实拍（官网品牌区与首屏）
 * - 16-anban-download-page.png 公网实拍（下载页：安伴原生版 2.0.2 + 安伴家属 · uni-app跨端版 / Anban Family 1.0.0）
 * - 17-anban-android-icon.png  渲染图（Android 桌面图标与首页品牌区对照）
 * - 18-anban-dual-edition-download.png 公网实拍（英文态双版本下载页）
 * - 20-anban-family-download-card.png 公网实拍（安伴家属卡片局部：安家图标、名称、版本、大小、SHA256、构建方式）
 * 19-anban-family-icon.png 由 deploy/render-anban-family-icon.mjs 渲染生成（安伴家属「安家」图标预览）。
 * 08-anban-icon-preview.png / 15-anban-selected-icon.png 由 deploy/render-anban-icon.mjs 渲染生成。
 */
import { spawn, execFileSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9253
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const OUT = path.join(REPO, 'docs/screenshots/ai-label-20261230')
const BASE = 'https://eldercare.0520888.xyz'
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

// Android 安伴首页：先按定版横排屋檐字形图标重绘品牌角标，再复用渲染稿（视觉令牌渲染，非模拟器实拍）
const HOME_SHOT = path.join(REPO, 'docs/screenshots/android-saas-preview/06-home-tenant.png')
const py = `
from PIL import Image, ImageDraw
icon = Image.open(${JSON.stringify(path.join(REPO, 'docs/design/anban-icon-512.png'))}).convert('RGB')
home = Image.open(${JSON.stringify(HOME_SHOT)}).convert('RGB')
# 首页品牌行左上角 32×32 品牌角标替换为定版图标（圆角遮罩，幂等）
badge = Image.open(${JSON.stringify(path.join(REPO, 'docs/design/anban-icon-192.png'))}).convert('RGB').resize((32, 32), Image.LANCZOS)
mask = Image.new('L', (32, 32), 0)
ImageDraw.Draw(mask).rounded_rectangle((0, 0, 31, 31), radius=7, fill=255)
home.paste(badge, (29, 62), mask)
home.save(${JSON.stringify(HOME_SHOT)})
canvas = Image.new('RGB', (860, 460), '#f4f7f6')
d = ImageDraw.Draw(canvas)
d.text((40, 24), 'Android icon & home branding (rendered)', fill='#0f172a')
ic = icon.resize((220, 220), Image.LANCZOS)
canvas.paste(ic, (60, 90))
d.text((60, 330), 'mipmap / adaptive icon', fill='#64748b')
hero = home.crop((0, 0, 390, 170)).resize((440, 192), Image.LANCZOS)
canvas.paste(hero, (360, 110))
d.text((360, 330), 'HomeScreen brand row', fill='#64748b')
d.text((40, 410), 'Rendered from selected Gemini horizontal-eave icon & Compose visual tokens, not a device capture.', fill='#64748b')
canvas.save(${JSON.stringify(path.join(OUT, '17-anban-android-icon.png'))})
`
fs.writeFileSync('/tmp/anban-android-icon-compare.py', py)
execFileSync('python3', ['/tmp/anban-android-icon-compare.py'], { stdio: 'inherit' })
fs.copyFileSync(HOME_SHOT, path.join(OUT, '09-anban-android-home.png'))
console.log('captured(render) 09-anban-android-home.png')
console.log('captured(render) 17-anban-android-icon.png')

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-anban-${Date.now()}`,
  '--window-size=1440,900', 'about:blank'
], { stdio: 'ignore' })

async function waitEndpoint() {
  for (let i = 0; i < 60; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json()
      const page = list.find(t => t.type === 'page')
      if (page?.webSocketDebuggerUrl) return page.webSocketDebuggerUrl
    } catch {}
    await sleep(250)
  }
  throw new Error('Chrome DevTools endpoint not ready')
}

try {
  const ws = new WebSocket(await waitEndpoint())
  await new Promise((resolve, reject) => { ws.onopen = resolve; ws.onerror = reject })
  let seq = 0
  const pending = new Map()
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const { resolve, reject } = pending.get(m.id)
      pending.delete(m.id)
      m.error ? reject(new Error(m.error.message)) : resolve(m.result)
    }
  })
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++seq
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expression => {
    const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  const bodyText = () => evalJs('document.body ? document.body.innerText.slice(0,8000) : ""')
  const navigate = async (url) => {
    await send('Page.navigate', { url: 'about:blank' })
    await sleep(150)
    await send('Page.navigate', { url })
  }
  const waitFor = async (needle, tries = 40) => {
    for (let i = 0; i < tries; i++) {
      await sleep(300)
      const t = await bodyText()
      if (!needle || (t || '').includes(needle)) return true
    }
    return false
  }
  const waitImages = async (tries = 40) => {
    for (let i = 0; i < tries; i++) {
      const ok = await evalJs('document.images.length > 0 && Array.from(document.images).every(i => i.complete && i.naturalWidth > 0)')
      if (ok) return true
      await sleep(250)
    }
    return false
  }
  const shot = async (name) => {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    console.log('captured(live)', name)
  }
  const clickText = async (text) => evalJs(`(() => {
    const pick = (list) => list.find(e => (e.textContent || '').trim() === ${JSON.stringify(text)})
      || list.find(e => (e.textContent || '').includes(${JSON.stringify(text)}) && e.children.length === 0);
    const el = pick(Array.from(document.querySelectorAll('button,.btn,.card,.type-card,.org-card,[role=button]')))
      || pick(Array.from(document.querySelectorAll('*')));
    if (!el) return 'NOT_FOUND';
    (el.closest('button,.btn,.card,.type-card,.org-card') || el).click();
    return 'CLICKED';
  })()`)

  await send('Page.enable')
  await send('Runtime.enable')

  // ===== 官网安伴品牌（公网实拍，1440×820 含顶部 brand 与 hero）=====
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 560, deviceScaleFactor: 1, mobile: false })
  await navigate(BASE + '/')
  console.log('  site brand ready=' + await waitFor('安伴 · 智慧养老服务'), 'images=' + await waitImages())
  await sleep(700)
  await shot('11-anban-site-brand.png')

  // ===== H5 安伴品牌（公网实拍，390×844 含图标 + 安伴 + 智慧养老服务）=====
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await navigate(BASE + '/')
  await waitFor('安伴', 30)
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  await sleep(200)
  const quick = '演示快捷登录（进入榕安邻里照护站）'
  await navigate(BASE + '/app/#/pages/tenant/type')
  console.log('  H5 quick login ready=' + await waitFor(quick, 30))
  console.log('  H5 quick login click=' + await clickText(quick))
  console.log('  H5 home ready=' + await waitFor('安伴', 30))
  console.log('  H5 elder ready=' + await waitFor('梁秀兰', 30), 'images=' + await waitImages())
  await sleep(700)
  await shot('10-anban-h5-brand.png')

  // ===== 下载页（公网实拍，390×1500 含安伴原生版 2.0.2 与安伴家属 · uni-app跨端版 1.0.0）=====
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 1500, deviceScaleFactor: 1, mobile: true })
  await navigate(BASE + '/download/')
  console.log('  download ready=' + await waitFor('安伴家属 · uni-app跨端版', 30), 'images=' + await waitImages())
  await sleep(700)
  await shot('16-anban-download-page.png')
  // 同步官网画廊下载页双语截图
  fs.writeFileSync(path.join(REPO, 'docs/screenshots/i18n/12-download-zh.png'),
    Buffer.from((await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })).data, 'base64'))
  // 安伴家属卡片局部（公网实拍，390×900 滚动至家属版区块）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 900, deviceScaleFactor: 1, mobile: true })
  await evalJs(`(() => { const el = document.getElementById('anban-uniapp'); if (el) el.scrollIntoView({block:'start'}); })()`)
  await sleep(500)
  await shot('20-anban-family-download-card.png')
  // 英文态（双版本标注，390×1500）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 1500, deviceScaleFactor: 1, mobile: true })
  await evalJs(`window.scrollTo(0,0); window.ElderI18n && window.ElderI18n.setLocale && window.ElderI18n.setLocale('en')`)
  await sleep(500)
  fs.writeFileSync(path.join(REPO, 'docs/screenshots/i18n/12-download-en.png'),
    Buffer.from((await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })).data, 'base64'))
  await shot('18-anban-dual-edition-download.png')
  console.log('captured(live) 12-download-zh/en.png, 16/18/20-anban-*')

  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
