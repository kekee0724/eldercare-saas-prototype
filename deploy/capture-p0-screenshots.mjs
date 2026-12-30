// P0 验收截图：无头 Chrome 真实公网页面实拍 + Android 预览稿渲染截图
// 用法：node deploy/capture-p0-screenshots.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9249
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const OUT = path.join(REPO, 'docs/screenshots/p0-20261230')
const BASE = 'https://eldercare.0520888.xyz'
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-p0-capture-${Date.now()}`,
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
  await send('Page.enable')
  await send('Runtime.enable')

  const shot = async (name, url, width, height, mobile, waitText) => {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile })
    await send('Page.navigate', { url: 'about:blank' })
    await sleep(200)
    await send('Page.navigate', { url })
    let ready = false
    for (let i = 0; i < 40; i++) {
      await sleep(350)
      const state = await evalJs(`(() => ({text: document.body ? document.body.innerText.slice(0,4000) : ''}))()`)
      if (!waitText || (state?.text || '').includes(waitText)) { ready = true; break }
    }
    await sleep(900)
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    console.log('captured', name, 'ready=' + ready, waitText || '')
  }
  const clickText = async (text) => {
    return evalJs(`(() => {
      const els = Array.from(document.querySelectorAll('*'));
      const el = els.find(e => (e.textContent || '').trim() === ${JSON.stringify(text)})
        || els.find(e => (e.textContent || '').includes(${JSON.stringify(text)}) && e.children.length === 0);
      if (!el) return 'NOT_FOUND';
      (el.closest('.btn,.card,.type-card,.org-card,.mode-chip') || el).click();
      return 'CLICKED';
    })()`)
  }

  // 1. 官网首屏（实拍）
  await shot('01-site-hero.png', BASE + '/', 1440, 900, false, '一键进入真实演示')

  // 2. H5 选机构类型（实拍）
  await shot('02-h5-tenant-type.png', BASE + '/app/#/pages/tenant/type', 390, 844, true, '点击查看该类型下的演示机构')

  // 3. H5 选具体机构（实拍）
  await shot('03-h5-tenant-org.png', BASE + '/app/#/pages/tenant/org?type=COMMUNITY_STATION', 390, 844, true, '榕安邻里照护站')

  // 4. H5 身份栏（实拍：走真实演示快捷登录入口）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await send('Page.navigate', { url: 'about:blank' })
  await sleep(200)
  await send('Page.navigate', { url: BASE + '/app/#/pages/tenant/type' })
  for (let i = 0; i < 30; i++) {
    await sleep(300)
    const t = await evalJs('document.body ? document.body.innerText : ""')
    if ((t || '').includes('演示快捷登录（进入榕安邻里照护站）')) break
  }
  console.log('click quick login:', await clickText('演示快捷登录（进入榕安邻里照护站）'))
  for (let i = 0; i < 30; i++) {
    await sleep(300)
    const t = await evalJs('document.body ? document.body.innerText : ""')
    if ((t || '').includes('梁秀兰')) break
  }
  await sleep(800)
  const { data: homeData } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
  fs.writeFileSync(path.join(OUT, '04-h5-identity-bar.png'), Buffer.from(homeData, 'base64'))
  console.log('captured 04-h5-identity-bar.png')

  // 5. H5 健康医疗标注（实拍）
  await shot('05-h5-health-medical.png', BASE + '/app/#/pages/family/health', 390, 844, true, '测量时间：2026-12-30 08:30:00')

  // 6. H5 预约/下单表单（实拍）
  await shot('06-h5-booking-form.png', BASE + '/app/#/pages/family/appointment', 390, 844, true, '上门预约')

  // 7. IoT 医疗标注与健康状态依据（实拍）
  await shot('07-iot-medical.png', BASE + '/iot/', 1440, 900, false, '模拟测量·演示数据·非医疗诊断')

  // 8. 下载页（实拍）
  await shot('08-download-apk.png', BASE + '/download/', 390, 844, true, '2.0.0')

  // 9. 微信绑定预览页（渲染：按 Android Compose 视觉令牌 1:1 渲染，非模拟器实拍）
  await shot('09-wechat-preview.png', 'file://' + path.join(REPO, 'docs/android-preview/saas-preview.html') + '?screen=wechat', 412, 915, false, '演示绑定流程')

  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
