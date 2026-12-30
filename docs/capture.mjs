// 真实无头浏览器截图脚本：后端 + MySQL + Redis 真跑后执行
// 用法：node docs/capture.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9223
const OUT = path.resolve('docs/screenshots')
fs.mkdirSync(OUT, { recursive: true })

const sleep = (ms) => new Promise(r => setTimeout(r, ms))
const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-capture-${Date.now()}`,
  '--window-size=560,1000', 'about:blank'
], { stdio: 'ignore' })

async function waitEndpoint() {
  for (let i = 0; i < 40; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${PORT}/json/list`)
      const list = await r.json()
      const page = list.find(t => t.type === 'page')
      if (page?.webSocketDebuggerUrl) return page.webSocketDebuggerUrl
    } catch {}
    await sleep(250)
  }
  throw new Error('Chrome DevTools endpoint not ready')
}

class Cdp {
  constructor(ws) {
    this.ws = ws
    this.seq = 0
    this.pending = new Map()
    ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data)
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id)
        this.pending.delete(msg.id)
        msg.error ? reject(new Error(msg.error.message)) : resolve(msg.result)
      }
    })
  }
  send(method, params = {}) {
    const id = ++this.seq
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject })
      this.ws.send(JSON.stringify({ id, method, params }))
    })
  }
  async evalJs(expression) {
    const r = await this.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  async waitFor(expression, label, timeout = 15000) {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      if (await this.evalJs(expression)) return
      await sleep(250)
    }
    throw new Error(`Timeout waiting for: ${label}`)
  }
  async goto(url) {
    await this.send('Page.navigate', { url })
    await sleep(600)
  }
  async screenshot(file) {
    const r = await this.send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(path.join(OUT, file), Buffer.from(r.data, 'base64'))
    console.log('saved', file)
  }
}

try {
  const wsUrl = await waitEndpoint()
  const ws = new WebSocket(wsUrl)
  await new Promise((resolve, reject) => { ws.onopen = resolve; ws.onerror = reject })
  const cdp = new Cdp(ws)

  await cdp.send('Page.enable')
  await cdp.send('Runtime.enable')
  await cdp.send('Emulation.setDeviceMetricsOverride', {
    width: 520, height: 980, deviceScaleFactor: 2, mobile: true
  })

  // 1. 家属端 H5（大字适老模式，真实后端数据）
  await cdp.goto('http://127.0.0.1:5174/#/')
  await cdp.waitFor(`document.body.innerText.includes('后端运行状态') && document.body.innerText.includes('138 / 86')`, 'family H5 data')
  await cdp.waitFor(`!!document.querySelector('.toggle-row')`, 'elder toggle')
  await cdp.evalJs(`document.querySelector('.toggle-row').click(); true`)
  await cdp.waitFor(`document.documentElement.classList.contains('elder-mode') && document.body.innerText.includes('后端运行状态')`, 'elder mode')
  await sleep(2600) // 等待适老模式 toast 消失
  await cdp.screenshot('01-family-h5.png')

  // 2. 护理员端 H5（任务列表）
  await cdp.goto('http://127.0.0.1:5174/#/pages/caregiver/tasks')
  await cdp.waitFor(`document.body.innerText.includes('护理员工作台') && document.body.innerText.includes('确认接单')`, 'caregiver tasks')
  await cdp.screenshot('02-caregiver-h5.png')

  // 3. 机器人 Web 模拟器首页
  await cdp.send('Emulation.setDeviceMetricsOverride', {
    width: 580, height: 980, deviceScaleFactor: 2, mobile: false
  })
  await cdp.goto('http://127.0.0.1:8082/')
  await cdp.waitFor(`document.getElementById('statusLine').textContent.includes('后端已连接')`, 'simulator backend')
  await cdp.screenshot('03-robot-simulator.png')

  // 4. 语音查血压结果（文本兜底触发真实 /api/voice/query + TTS 播报文本）
  await cdp.evalJs(`document.getElementById('btn-voice').click(); true`)
  await cdp.waitFor(`document.getElementById('panel-voice').classList.contains('active')`, 'voice panel')
  await cdp.evalJs(`document.getElementById('btn-ask').click(); true`)
  await cdp.waitFor(`document.getElementById('voiceResult').textContent.includes('138 比 86')`, 'voice result')
  await cdp.screenshot('04-voice-bp-result.png')

  ws.close()
  process.exitCode = 0
} catch (e) {
  console.error('CAPTURE_FAILED:', e.message)
  process.exitCode = 1
} finally {
  chrome.kill()
}
