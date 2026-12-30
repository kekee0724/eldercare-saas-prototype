// Erupt 2.5.0 管理后台真实截图脚本（后端 + MySQL + Redis + erupt 8083 真跑后执行）
// 用法：node docs/capture-erupt.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9232
const OUT = path.resolve('docs/screenshots')
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-erupt-capture-${Date.now()}`,
  '--window-size=1680,900', 'about:blank'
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
      await sleep(250)
    }
    throw new Error(`Timeout waiting for: ${label}`)
  }

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: 'http://127.0.0.1:8083/' })
  await waitFor(`document.body.innerText.includes('账户密码登录')`, 'erupt login page')

  // 使用 erupt 官方默认演示账号登录（仅本地演示，非真实凭证）
  await evalJs(`(()=>{
    const set=(el,v)=>{const s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;s.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}))};
    set(document.querySelector('input[placeholder="用户名"]'),'erupt');
    set(document.querySelector('input[placeholder="密码"]'),'erupt');
    const b=Array.from(document.querySelectorAll('button')).find(x=>x.innerText.includes('登'));
    b&&b.click(); return true
  })()`)
  await waitFor(`document.body.innerText.includes('系统管理')`, 'erupt home menu')

  // 展开「系统管理」→ 点击「演示档案（老人/家属/护理员）」
  await sleep(1500)
  await evalJs(`(()=>{const els=Array.from(document.querySelectorAll('li,a,span,div')).filter(x=>x.textContent.trim()==='系统管理');els[0]&&els[0].click();return true})()`)
  await waitFor(`document.body.innerText.includes('演示档案')`, 'erupt profile menu')
  await evalJs(`(()=>{Array.from(document.querySelectorAll('li,a,span,div')).filter(x=>x.textContent.includes('演示档案')).forEach(e=>e.click());return true})()`)
  await waitFor(`document.body.innerText.includes('演示老人甲') && document.body.innerText.includes('DEMO-E-001')`, 'erupt profile table')

  await sleep(1200)
  const shot = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
  fs.writeFileSync(path.join(OUT, '05-erupt-admin.png'), Buffer.from(shot.data, 'base64'))
  console.log('saved 05-erupt-admin.png')
  ws.close()
} catch (e) {
  console.error('ERUPT_CAPTURE_FAILED:', e.message)
  process.exitCode = 1
} finally {
  chrome.kill()
}
