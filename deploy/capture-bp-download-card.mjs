// 第 4) 条公网实拍：下载页新增模拟血压计独立卡 + 官网演示入口新链接
// 用法：node deploy/capture-bp-download-card.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9251
const OUT = path.resolve('docs/screenshots/bp-simulator')
const BASE = process.env.CAPTURE_BASE || 'https://eldercare.0520888.xyz'
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-bp-download-capture-${Date.now()}`,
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

  const shots = [
    { name: '04-download-bp-card.png', url: BASE + '/download/#bp-simulator', width: 430, height: 1200, mobile: true, selector: '#bp-simulator', waitText: '下载模拟血压计安装包' },
    { name: '05-site-demo-entry.png', url: BASE + '/#demo', width: 1440, height: 900, mobile: false, selector: '.bp-demo-entry', waitText: '下载模拟血压计 APK' },
  ]

  for (const s of shots) {
    await send('Emulation.setDeviceMetricsOverride', {
      width: s.width, height: s.height, deviceScaleFactor: 1, mobile: s.mobile
    })
    await send('Page.navigate', { url: s.url })
    let ready = false
    for (let i = 0; i < 40; i++) {
      await sleep(400)
      const state = await evalJs(`(() => { const el = document.querySelector('${s.selector}'); return {text: el ? el.innerText : '', hasSel: !!el, ready: document.readyState} })()`)
      if (state?.ready === 'complete' && state.hasSel && state.text.includes(s.waitText)) {
        ready = true
        break
      }
    }
    if (!ready) throw new Error('页面未就绪: ' + s.name)
    await evalJs(`(() => { const el = document.querySelector('${s.selector}'); if (el) el.scrollIntoView({block:'start', behavior:'instant'}); return true })()`)
    await sleep(600)
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, s.name), Buffer.from(data, 'base64'))
    console.log('captured', s.name, s.url, 'ready=' + ready)
  }
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
