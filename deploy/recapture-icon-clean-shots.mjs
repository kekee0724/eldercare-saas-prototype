#!/usr/bin/env node
/**
 * 旧图标清零重截：把 README / 全仓展示中含旧图标的公网页面截图按当前定版
 * Gemini 横排屋檐安伴图标重新实拍（数据来自公网真实页面与接口）。
 * 用法：node deploy/recapture-icon-clean-shots.mjs
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const BASE = process.env.CAPTURE_BASE || 'https://eldercare.0520888.xyz'
const PORT = 9257
const sleep = ms => new Promise(r => setTimeout(r, ms))

const shots = [
  { name: 'docs/screenshots/09-deploy-download.png', url: BASE + '/download/', width: 390, height: 1692, mobile: true, waitText: '安伴健康' },
  { name: 'docs/screenshots/p0-20261230/01-site-hero.png', url: BASE + '/', width: 1440, height: 900, mobile: false, waitText: '让科技守护每一位长辈的日常照护' },
  { name: 'docs/screenshots/p0-20261230/08-download-apk.png', url: BASE + '/download/', width: 390, height: 844, mobile: true, waitText: '安伴健康' },
]

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-icon-clean-${Date.now()}`,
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
  for (const s of shots) {
    await send('Emulation.setDeviceMetricsOverride', {
      width: s.width, height: s.height, deviceScaleFactor: 1, mobile: s.mobile
    })
    await send('Page.navigate', { url: BASE + '/' })
    await sleep(400)
    await evalJs(`localStorage.setItem('eldercare_locale','zh')`)
    await send('Page.navigate', { url: s.url })
    let ready = false
    for (let i = 0; i < 50; i++) {
      await sleep(300)
      const ok = await evalJs(`(() => {
        const imgs = [...document.querySelectorAll('img')].filter(i => i.getAttribute('src') && i.getBoundingClientRect().top < window.innerHeight);
        return document.readyState === 'complete'
          && document.documentElement.lang === 'zh-CN'
          && document.body.innerText.includes(${JSON.stringify(s.waitText)})
          && imgs.every(i => i.complete && i.naturalWidth > 0);
      })()`)
      if (ok) { ready = true; break }
    }
    if (!ready) {
      const state = await evalJs(`(() => ({
        lang: document.documentElement.lang,
        locale: localStorage.getItem('eldercare_locale'),
        readyState: document.readyState,
        hasMarker: document.body ? document.body.innerText.includes(${JSON.stringify(s.waitText)}) : false,
        badImgs: [...document.querySelectorAll('img')].filter(i => i.getBoundingClientRect().top < window.innerHeight && !(i.complete && i.naturalWidth > 0)).map(i => i.getAttribute('src'))
      }))()`)
      throw new Error('页面未就绪: ' + s.name + ' ' + JSON.stringify(state))
    }
    await sleep(300)
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    const out = path.resolve(s.name)
    fs.mkdirSync(path.dirname(out), { recursive: true })
    fs.writeFileSync(out, Buffer.from(data, 'base64'))
    console.log('captured', s.name, s.url, 'ready=' + ready)
  }
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
