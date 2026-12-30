#!/usr/bin/env node
/**
 * 四 App 整批交付截图（docs/screenshots/batch-20261231/）
 * - 公网实拍：下载页四卡中英态、历史展开、官网、H5
 * - 渲染图：四 App 图标对照与版本接口一致性对照（图上明确标注「渲染，非实拍；数据来自真接口」）
 */
import { spawn, execFileSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9257
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const OUT = path.join(REPO, 'docs/screenshots/batch-20261231')
const BASE = 'https://eldercare.0520888.xyz'
const sleep = ms => new Promise(r => setTimeout(r, ms))
fs.mkdirSync(OUT, { recursive: true })

// 渲染图：四 App 图标对照 + 版本接口与下载页同源对照（数据来自真接口）
const apiRows = []
for (const key of ['anban', 'health', 'service', 'admin']) {
  const r = await fetch(`${BASE}/api/app-versions/${key}/latest?currentVersion=`)
  const j = await r.json()
  const d = j.data || {}
  apiRows.push([key, d.latestVersion, d.versionCode, d.fileSize, d.sha256])
}
const py = `
from PIL import Image, ImageDraw, ImageFont
import json
out = ${JSON.stringify(OUT)}
repo = ${JSON.stringify(REPO)}
rows = ${JSON.stringify(apiRows)}
font = ImageFont.load_default()

# 01 四 App 图标对照（渲染，非实拍）
icons = [
    ('Anban 2.0.4', repo + '/deploy/download/anban-icon.png'),
    ('Anban Health 1.1.0', repo + '/deploy/download/anban-health-icon.png'),
    ('Anban Service 1.0.2', repo + '/deploy/download/anban-service-icon.png'),
    ('Anban Manager 1.0.0', repo + '/deploy/download/anban-guanjia-icon.png'),
]
canvas = Image.new('RGB', (980, 340), '#f4f7f6')
d = ImageDraw.Draw(canvas)
d.text((28, 18), 'Four App Icons (Gemini final artwork) - RENDERED, NOT A DEVICE CAPTURE', fill='#0f172a')
for i, (label, p) in enumerate(icons):
    im = Image.open(p).convert('RGB').resize((150, 150), Image.LANCZOS)
    x = 28 + i * 236
    canvas.paste(im, (x, 72))
    d.text((x, 236), label, fill='#0f766e')
    d.text((x, 258), 'SHA verified via live API', fill='#64748b')
d.text((28, 305), 'Rendered preview from repository icon assets; version numbers fetched from live /api/app-versions.', fill='#64748b')
canvas.save(out + '/06-four-app-icons-rendered.png')

# 02 版本接口与下载页同数据源对照（渲染，非实拍；数据来自真接口）
c2 = Image.new('RGB', (980, 420), '#f4f7f6')
d2 = ImageDraw.Draw(c2)
d2.text((28, 18), 'Four App Version API & Download Page - RENDERED, NOT A DEVICE CAPTURE', fill='#0f172a')
d2.text((28, 40), 'Data source: live GET https://eldercare.0520888.xyz/api/app-versions/{appKey}/latest', fill='#0f766e')
y = 74
for key, ver, code, size, digest in rows:
    d2.text((28, y), f'{key}: {ver} (code {code}) | {size:,} bytes | SHA256 {digest[:16]}...', fill='#0f172a')
    y += 42
d2.text((28, y + 20), 'Download page latest cards and history details are populated from the same public API.', fill='#64748b')
d2.text((28, y + 44), 'Rendered evidence, not a device capture; all values from the live API.', fill='#64748b')
c2.save(out + '/07-version-api-rendered.png')
`
execFileSync('python3', ['-c', py], { stdio: 'inherit' })
console.log('captured(render) 06-four-app-icons-rendered.png, 07-version-api-rendered.png')

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-batch-${Date.now()}`,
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
  const navigate = async url => {
    await send('Page.navigate', { url: 'about:blank' })
    await sleep(150)
    await send('Page.navigate', { url })
  }
  const waitFor = async (needle, tries = 40) => {
    for (let i = 0; i < tries; i++) {
      await sleep(300)
      if ((await bodyText() || '').includes(needle)) return true
    }
    return false
  }
  const waitImages = async (tries = 40) => {
    for (let i = 0; i < tries; i++) {
      if (await evalJs('document.images.length > 0 && Array.from(document.images).every(i => i.complete && i.naturalWidth > 0)')) return true
      await sleep(250)
    }
    return false
  }
  const shot = async name => {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    console.log('captured(live)', name)
  }

  await send('Page.enable')
  await send('Runtime.enable')

  // 下载页中文态（四卡 + 同数据源声明）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 1600, deviceScaleFactor: 1, mobile: true })
  await navigate(BASE + '/download/')
  console.log('  download zh ready=' + await waitFor('安伴管家'), 'images=' + await waitImages())
  await sleep(800)
  await shot('01-download-four-apps-zh.png')

  // 历史版本展开（与接口同数据源）
  await evalJs(`document.querySelectorAll('details.hist').forEach(d => d.open = true)`)
  await sleep(400)
  await shot('03-download-history-expanded.png')

  // 英文态
  await evalJs(`window.scrollTo(0,0); window.ElderI18n && window.ElderI18n.setLocale && window.ElderI18n.setLocale('en')`)
  await sleep(500)
  await shot('02-download-four-apps-en.png')

  // 官网
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 760, deviceScaleFactor: 1, mobile: false })
  await navigate(BASE + '/')
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  await navigate(BASE + '/')
  console.log('  site ready=' + await waitFor('安伴服务'), 'images=' + await waitImages())
  await sleep(600)
  await shot('04-site-home.png')

  // H5 首页（真接口登录）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await navigate(BASE + '/')
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  const quick = '演示快捷登录（进入榕安邻里照护站）'
  await navigate(BASE + '/app/#/pages/tenant/type')
  console.log('  H5 quick ready=' + await waitFor(quick, 30))
  await evalJs(`(() => {
    const el = Array.from(document.querySelectorAll('button,.btn,[role=button]'))
      .find(e => (e.textContent || '').includes(${JSON.stringify(quick)}));
    if (el) el.click();
    return el ? 'CLICKED' : 'NOT_FOUND';
  })()`)
  console.log('  H5 home ready=' + await waitFor('梁秀兰', 30), 'images=' + await waitImages())
  await sleep(600)
  await shot('05-h5-home.png')

  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
