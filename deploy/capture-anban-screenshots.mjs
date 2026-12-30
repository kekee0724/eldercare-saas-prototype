#!/usr/bin/env node
/**
 * 「安伴」换名与图标预览验收截图：
 * - 09-anban-android-home.png  渲染图（按 Compose/Material3 视觉令牌渲染，源自真实接口数据）
 * - 10-anban-h5-brand.png      公网实拍（H5 品牌区）
 * - 11-anban-site-brand.png    公网实拍（官网品牌区与首屏）
 * 08-anban-icon-preview.png 由 deploy/render-anban-icon.mjs 渲染生成。
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9253
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const OUT = path.join(REPO, 'docs/screenshots/ai-label-20261230')
const BASE = 'https://eldercare.0520888.xyz'
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

// Android 安伴首页：沿用 Android 预览稿渲染图（视觉令牌渲染，非模拟器实拍）
fs.copyFileSync(
  path.join(REPO, 'docs/screenshots/android-saas-preview/06-home-tenant.png'),
  path.join(OUT, '09-anban-android-home.png')
)
console.log('captured(render) 09-anban-android-home.png')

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
  console.log('  site brand ready=' + await waitFor('安伴 · 智慧养老服务'))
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
  console.log('  H5 elder ready=' + await waitFor('梁秀兰', 30))
  await sleep(700)
  await shot('10-anban-h5-brand.png')

  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
