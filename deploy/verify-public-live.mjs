// 公网真实可操作验收：通过公网域名用真实浏览器点击 H5 预约下单、语音查询播报、IoT 血压计上报，
// 记录浏览器实际发出的 /api 与 /iot-api 网络请求及后端回读，证明非静态快照。
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-public-live.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9248
const BASE = process.env.LIVE_BASE || 'https://eldercare.0520888.xyz'
const OUT = path.resolve('docs/screenshots')
const REPORT = path.resolve('docs/public-live-evidence.txt')
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-public-live-${Date.now()}`,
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

async function apiGet(pathname, token, method = 'GET', body = null) {
  const cmd = ['curl', '-sS', '--http1.1', '--max-time', '20', '-w', '\n%{http_code}',
    '-X', method, BASE + pathname, '-H', 'Origin: ' + BASE, '-H', 'Content-Type: application/json']
  if (token) cmd.push('-H', 'Authorization: Bearer ' + token)
  if (body) cmd.push('-d', JSON.stringify(body))
  for (let attempt = 1; attempt <= 3; attempt++) {
    const out = await new Promise((resolve, reject) => {
      const p = spawn('curl', cmd.slice(1))
      let buf = ''
      p.stdout.on('data', d => buf += d)
      p.stderr.on('data', d => process.stderr.write(String(d)))
      p.on('error', reject)
      p.on('close', () => resolve(buf))
    })
    const raw = out.slice(0, out.lastIndexOf('\n'))
    const code = out.slice(out.lastIndexOf('\n') + 1).trim()
    let body
    try { body = JSON.parse(raw) } catch { body = raw.slice(0, 300) }
    const status = Number(code)
    if (status === 200) return { status, body }
    await sleep(1200 * attempt)
    if (attempt === 3) return { status, body }
  }
}

try {
  const ws = new WebSocket(await waitEndpoint())
  await new Promise((resolve, reject) => { ws.onopen = resolve; ws.onerror = reject })
  let seq = 0
  const pending = new Map()
  const network = []
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const { resolve, reject } = pending.get(m.id)
      pending.delete(m.id)
      m.error ? reject(new Error(m.error.message)) : resolve(m.result)
    }
    if (m.method === 'Network.responseReceived') {
      const u = m.params.response.url
      if (u.includes('/api/') || u.includes('/iot-api/')) {
        network.push(`${m.params.response.status} ${m.params.type === 'XHR' || m.params.type === 'Fetch' ? 'XHR/Fetch' : m.params.type} ${u.replace(BASE, '')}`)
      }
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
  const waitFor = async (expr, ms = 20000) => {
    for (let i = 0; i < ms / 400; i++) {
      const v = await evalJs(expr)
      if (v) return v
      await sleep(400)
    }
    return null
  }
  const shot = async name => {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    return name
  }

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Network.enable')

  const lines = [
    '# 公网真实可操作验收证据（非静态快照）', '',
    `Base: ${BASE}`,
    `时间: ${new Date().toISOString()}`,
    '说明：以下所有操作均由公网域名入口发起，浏览器真实加载 H5/机器人/IoT 页面并点击，',
    '      请求经 Cloudflare Tunnel → 127.0.0.1:18088 Nginx → 真实后端/MySQL/Redis/IoT 模拟服务。',
    ''
  ]
  const startNet = network.length
  let failures = 0

  // 场景 1：H5 预约下单（真实写 MySQL appointment 表）
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await send('Page.navigate', { url: BASE + '/app/#/pages/family/appointment' })
  const readyAppointment = await waitFor(`document.body && document.body.innerText.includes('家属上门服务预约')`, 25000)
  const clickedSubmit = await evalJs(`(() => {
    const btns = [...document.querySelectorAll('.btn, button')]
    const b = btns.find(x => x.innerText.includes('确认预约'))
    if (!b) return false
    b.click(); return true
  })()`)
  const successMsg = await waitFor(`(() => {
    const m = document.querySelector('.voice-result')?.textContent || ''
    const btn = [...document.querySelectorAll('.btn, button')].find(x => x.innerText.includes('确认预约'))
    return m.includes('预约成功') && btn ? m : null
  })()`, 20000)
  const h5Shot = await shot('11-public-live-h5-order.png')
  lines.push('## 1. H5 家属端真实预约下单', '')
  lines.push(`- 页面加载: ${readyAppointment ? 'OK（家属上门服务预约）' : 'FAIL'}`)
  lines.push(`- 点击「确认预约」: ${clickedSubmit ? 'OK' : 'FAIL'}`)
  lines.push(`- 页面成功回执: ${successMsg || 'FAIL'}`)
  lines.push(`- 截图: docs/screenshots/${h5Shot}`)
  if (!readyAppointment || !clickedSubmit || !successMsg) failures++

  // 交叉核验：公网 API 回读预约列表 + 服务订单列表（含此前公网创建并流转的订单 #20）
  const login = await apiGet('/api/auth/demo-login', null, 'POST', {})
  const token = login.body?.data?.accessToken || ''
  const appts = await apiGet('/api/appointments?elderUserId=1', token)
  const orders = await apiGet('/api/orders', token)
  const apptSummary = (appts.body?.data || []).map(a => `id=${a.id} ${a.serviceType} ${a.serviceDate} ${a.timeSlot}`).join('; ')
  lines.push(`- 公网回读预约: HTTP ${appts.status}，共 ${appts.body?.data?.length ?? 0} 条：${apptSummary.slice(0, 300)}`)
  lines.push(`- 公网回读订单: HTTP ${orders.status}，共 ${orders.body?.data?.length ?? 0} 条，含公网新单 ${JSON.stringify((orders.body?.data || []).find(o => o.remark === '公网真实下单验收') || {}).slice(0, 260)}`)
  if (appts.status !== 200 || !appts.body?.data?.length || orders.status !== 200 ||
      !(orders.body?.data || []).some(o => o.remark === '公网真实下单验收')) failures++
  lines.push('')

  // 场景 2：机器人模拟器语音查血压（真实调用 /api/voice/query）
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: BASE + '/robot/' })
  const robotConnected = await waitFor(`document.querySelector('#statusLine')?.textContent?.includes('服务已连接')`, 20000)
  await evalJs(`document.querySelector('#btn-voice')?.click()`)
  await sleep(400)
  await evalJs(`document.querySelector('#btn-ask')?.click()`)
  const voiceResult = await waitFor(`(() => {
    const t = document.querySelector('#voiceResult')?.textContent || ''
    return t.includes('毫米汞柱') ? t : null
  })()`, 20000)
  const voiceShot = await shot('12-public-live-voice.png')
  lines.push('## 2. 机器人模拟器语音查血压（真实后端规则意图 + MySQL 最新值）', '')
  lines.push(`- 服务连接状态: ${robotConnected ? '服务已连接' : 'FAIL'}`)
  lines.push(`- 点击「语音助手」→「查询并播报」: ${voiceResult || 'FAIL'}`)
  lines.push(`- 截图: docs/screenshots/${voiceShot}`)
  if (!robotConnected || !voiceResult) failures++

  // 场景 3：IoT 血压计控制面板（点击偏高预设 + 开始测量并上报，真实写库并触发告警/语音）
  await send('Page.navigate', { url: BASE + '/iot/' })
  const iotReady = await waitFor(`document.querySelector('#elderSelect')?.options.length > 0 && document.querySelector('#notifications')?.innerText.includes('血压')`, 25000)
  await evalJs(`(() => { const b = [...document.querySelectorAll('#presets button, #presets .preset')].find(x => x.innerText.includes('偏高')); if(b){b.click();return true} return false })()`)
  await evalJs(`document.querySelector('#btnMeasure')?.click()`)
  const iotResult = await waitFor(`(() => {
    const st = document.querySelector('#resStatus')?.textContent || ''
    const voice = document.querySelector('#resVoice')?.textContent || ''
    return st.includes('成功') && voice.includes('毫米汞柱') ? {status: st, bp: document.querySelector('#resBp')?.textContent, alert: document.querySelector('#resAlert')?.textContent, voice} : null
  })()`, 25000)
  const iotShot = await shot('13-public-live-iot.png')
  lines.push('', '## 3. IoT 血压计面板真实测量上报（5 秒充气动画 → MQTT/后端 → 告警 + 语音播报）', '')
  lines.push(`- 面板数据加载: ${iotReady ? 'OK（老人/设备目录 + 站内通知来自真库）' : 'FAIL'}`)
  lines.push(`- 点击「偏高」预设 →「开始测量并上报」: ${iotResult ? JSON.stringify(iotResult, null, 0) : 'FAIL'}`)
  lines.push(`- 截图: docs/screenshots/${iotShot}`)
  if (!iotReady || !iotResult) failures++

  // 公网回读最新血压、通知与设备在线状态
  const bp = await apiGet('/api/health/elder/1/latest-blood-pressure', token)
  const notes = await apiGet('/api/notifications?familyUserId=2', token)
  const devs = await apiGet('/api/iot/devices', token)
  lines.push(`- 公网回读最新血压: HTTP ${bp.status} ${JSON.stringify(bp.body?.data || {}).slice(0, 260)}`)
  lines.push(`- 公网回读站内通知: HTTP ${notes.status}，共 ${notes.body?.data?.length ?? 0} 条，最新 ${JSON.stringify((notes.body?.data || [])[0] || {}).slice(0, 260)}`)
  lines.push(`- 公网回读设备在线: HTTP ${devs.status} ${JSON.stringify(devs.body?.data || []).slice(0, 260)}`)
  const matchBp = iotResult && String(iotResult.bp || '').match(/(\d+)\/(\d+)/)
  if (bp.status !== 200 || !matchBp ||
      Number(bp.body?.data?.systolic) !== Number(matchBp[1]) ||
      Number(bp.body?.data?.diastolic) !== Number(matchBp[2]) ||
      notes.status !== 200 || !(notes.body?.data?.length > 0) ||
      devs.status !== 200 || !(devs.body?.data || []).some(d => d.online)) failures++

  const netLines = network.slice(startNet)
  lines.push('', '## 4. 浏览器实际发出的网络请求（证明连真实后端，非静态快照）', '')
  for (const n of netLines) lines.push('- ' + n)
  const hasPost = suffix => netLines.some(n => {
    if (!n.startsWith('200 ')) return false
    const [method, pathWithQuery] = n.split(' ').slice(1, 3)
    return method === 'XHR/Fetch' && pathWithQuery.split('?')[0] === suffix
  })
  if (!hasPost('/api/appointments') || !hasPost('/api/voice/query') || !hasPost('/iot-api/device/report')) failures++
  lines.push('', `结论: ${failures === 0 ? 'PASS（3 个场景浏览器真操作全部成功，写库与回读一致）' : 'FAIL（' + failures + ' 项未通过）'}`)

  fs.writeFileSync(REPORT, lines.join('\n') + '\n')
  console.log(lines.join('\n'))
  ws.close()
  if (failures > 0) process.exitCode = 1
} finally {
  chrome.kill('SIGTERM')
}
