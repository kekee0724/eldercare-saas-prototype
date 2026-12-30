// 补充 13 IoT 血压计控制面板真实截图脚本（后端 + MySQL + Redis + IoT 模拟器真跑后执行）
// 用法：node docs/capture-iot-panel.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9235
const OUT = path.resolve('docs/screenshots')
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-iot-panel-capture-${Date.now()}`,
  '--window-size=1440,1060', 'about:blank'
], { stdio: 'ignore' })

async function waitEndpoint() {
  for (let i = 0; i < 40; i++) {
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
  const waitFor = async (expression, label, timeout = 20000) => {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      if (await evalJs(expression)) return
      await sleep(200)
    }
    throw new Error(`Timeout waiting for: ${label}`)
  }

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1060, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: 'http://127.0.0.1:8090/' })
  await waitFor(`document.getElementById('elderSelect').options.length>=2 && document.getElementById('deviceSelect').options.length>=2`, 'panel config')
  await waitFor(`document.getElementById('deviceStatus').innerText.includes('BP-DEMO-001') || document.getElementById('deviceStatus').innerText.includes('尚无设备心跳记录')`, 'device status')

  // 1) 异常值预设「偏高」一键填
  await evalJs(`Array.from(document.querySelectorAll('.preset')).find(b=>b.textContent.includes('偏高')).click(); true`)
  await waitFor(`document.getElementById('lcdSys').textContent==='152' && document.getElementById('lcdDia').textContent==='96'`, 'preset high sys/dia')
  await waitFor(`document.getElementById('lcdPulse').textContent==='88'`, 'preset high pulse')

  // 2) 测量过程充气倒计时动画（真跑 5 秒）
  await evalJs(`document.getElementById('btnMeasure').click(); true`)
  await waitFor(`document.getElementById('lcdState').textContent.includes('充气中')`, 'inflation animation')
  console.log('ANIMATION_PHASE_1:', await evalJs(`document.getElementById('phaseTitle').textContent`))
  await waitFor(`document.getElementById('lcdState').textContent.includes('放气测量中')`, 'deflation animation')
  console.log('ANIMATION_PHASE_2:', await evalJs(`document.getElementById('phaseTitle').textContent`))
  await waitFor(`document.getElementById('resStatus').textContent.includes('上报成功') && document.getElementById('resVoice').textContent.includes('152 比 96')`, 'report + voice result', 20000)

  // 3) 验证定时自动上报开关（开启显示倒计时，截图前关闭）
  await evalJs(`document.getElementById('autoToggle').click(); true`)
  await waitFor(`document.getElementById('autoCount').textContent.includes('下次自动上报')`, 'auto toggle on')
  console.log('AUTO_ON:', await evalJs(`document.getElementById('autoCount').textContent`))
  await evalJs(`document.getElementById('autoToggle').click(); true`)
  await waitFor(`document.getElementById('autoCount').textContent==='未开启'`, 'auto toggle off')

  await sleep(600)
  const shot = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
  fs.writeFileSync(path.join(OUT, '05-iot-panel.png'), Buffer.from(shot.data, 'base64'))
  console.log('saved 05-iot-panel.png')
  ws.close()
} catch (e) {
  console.error('IOT_PANEL_CAPTURE_FAILED:', e.message)
  process.exitCode = 1
} finally {
  chrome.kill()
}
