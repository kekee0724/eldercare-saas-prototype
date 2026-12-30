// 部署版截图：无头 Chrome 通过单入口截取 H5 / 后台登录 / IoT 面板 / APK 下载页
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/capture-deploy.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9246
const OUT = path.resolve('docs/screenshots')
const BASE = process.env.CAPTURE_BASE || 'https://eldercare.0520888.xyz'
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-deploy-capture-${Date.now()}`,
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
    { name: '06-deploy-h5.png', url: BASE + '/app/#/pages/tenant/type', width: 390, height: 844, mobile: true, waitText: '选择机构类型' },
    { name: '07-deploy-admin-login.png', url: BASE + '/admin/', width: 1440, height: 900, mobile: false, waitText: '账户密码登录' },
    { name: '08-deploy-iot-panel.png', url: BASE + '/iot/', width: 1440, height: 900, mobile: false, waitText: '血压计操作台' },
    { name: '09-deploy-download.png', url: BASE + '/download/', width: 390, height: 844, mobile: true, waitText: '立即下载安装包' },
    { name: '10-deploy-robot.png', url: BASE + '/robot/', width: 1440, height: 900, mobile: false, waitText: '演示服务正常' },
  ]

  const selected = process.env.CAPTURE_ONLY ? shots.filter(s => s.name === process.env.CAPTURE_ONLY) : shots
  for (const s of selected) {
    await send('Emulation.setDeviceMetricsOverride', {
      width: s.width, height: s.height, deviceScaleFactor: 1, mobile: s.mobile
    })
    await send('Page.navigate', { url: s.url })
    let ready = false
    for (let i = 0; i < 40; i++) {
      await sleep(500)
      const state = await evalJs(`(() => ({path: location.pathname, text: document.body ? document.body.innerText.slice(0,3000) : '', ready: document.readyState}))()`)
      if (state?.path === new URL(s.url).pathname && (!s.waitText || state.text.includes(s.waitText))) {
        ready = true
        break
      }
    }
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(path.join(OUT, s.name), Buffer.from(data, 'base64'))
    console.log('captured', s.name, s.url, 'ready=' + ready)
  }
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
