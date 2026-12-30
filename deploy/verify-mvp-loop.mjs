// 真实 MVP 闭环公网验收（补充十 / ChatGPT 双审）：
// 登录权限 → 预约 Redis 防重 409 → 订单接单写库 → 护理任务接单+服务记录写库 →
// 语音查同一数据源 → IoT 上报后跨端状态变化 → 401/403/409 异常证据
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-mvp-loop.mjs
import { spawn, spawnSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const BASE = process.env.SITE_BASE || 'https://eldercare.0520888.xyz'
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9253
const OUT = path.resolve('docs/screenshots/mvp')
const REPORT = path.resolve('docs/mvp-loop-evidence.txt')
fs.mkdirSync(OUT, { recursive: true })
const sleep = ms => new Promise(r => setTimeout(r, ms))
const batch = 'BATCH-' + new Date().toISOString().replace(/[-:T]/g, '').slice(0, 12)
const lines = ['# 真实 MVP 闭环公网验收证据（补充十 / ChatGPT 双审）', '', `批次: ${batch}`]
lines.push(`时间: ${new Date().toISOString()}`, `Base: ${BASE}`)
lines.push('Git HEAD: ' + spawnSync('git', ['rev-parse', 'HEAD'], { encoding: 'utf8' }).stdout.trim())
lines.push('说明: 全部经 Cloudflare Tunnel 公网入口执行；演示数据均虚构，状态与凭据不写入证据。', '')
let failures = 0

function req(method, pathname, body = null, token = null, extraHeaders = {}) {
  const args = ['-sS', '--http1.1', '--max-time', '25', '-w', '\n%{http_code}',
    '-X', method, BASE + pathname, '-H', 'Origin: ' + BASE, '-H', 'Content-Type: application/json']
  if (token) args.push('-H', 'Authorization: Bearer ' + token)
  for (const [k, v] of Object.entries(extraHeaders)) args.push('-H', k + ': ' + v)
  if (body !== null) args.push('-d', JSON.stringify(body))
  const out = spawnSync('curl', args, { encoding: 'utf8', maxBuffer: 8 * 1024 * 1024 }).stdout || ''
  const i = out.lastIndexOf('\n')
  const raw = out.slice(0, i), status = Number(out.slice(i + 1).trim())
  let data
  try { data = JSON.parse(raw) } catch { data = raw.slice(0, 400) }
  return { status, data }
}

function step(title, method, pathname, body, token, extraHeaders, expectStatus, check) {
  const r = req(method, pathname, body, token, extraHeaders)
  const ok = r.status === expectStatus && (!check || check(r.data))
  if (!ok) failures++
  lines.push(`- ${title}: ${method} ${pathname} → HTTP ${r.status} · ${ok ? 'PASS' : 'FAIL'}`)
  if (typeof r.data === 'object' && r.data?.message) lines.push(`  回执: ${String(r.data.message).slice(0, 180)}`)
  if (!ok) lines.push(`  实际响应: ${JSON.stringify(r.data).slice(0, 400)}`)
  return r
}

// 0. 口径一致与健康检查不粘连
lines.push('## 1. 健康检查结构与官网口径（Gemini P0）', '')
const health = step('普通态健康检查（无技术字段）', 'GET', '/api/system/health', null, null, {}, 200,
  d => d.data?.status === 'UP' && d.data?.mysql === 'UP' && d.data?.redis === 'UP'
    && d.data?.mysqlVersion && d.data?.redisPong
    && !JSON.stringify(d).includes('tenantInterceptor'))
lines.push(`  分离字段: mysql=${health.data?.data?.mysql} / mysqlVersion=${health.data?.data?.mysqlVersion} · redis=${health.data?.data?.redis} / redisPong=${health.data?.data?.redisPong}`)
step('debug 态健康检查（技术字段门控）', 'GET', '/api/system/health?debug=1', null, null, {}, 200,
  d => JSON.stringify(d).includes('tenantInterceptor'))
step('ping 结构分离', 'GET', '/api/system/ping', null, null, {}, 200,
  d => d.data?.mysql === 'UP' && d.data?.redis === 'UP' && d.data?.components?.database?.status === 'UP')

// 1. 登录权限（JWT + Refresh + RBAC）
lines.push('', '## 2. 登录权限与越权拦截（401 / 403）', '')
step('未登录写订单拦截', 'POST', '/api/orders', { familyUserId: 2, elderUserId: 1, serviceType: 'x', timeSlot: 'x', address: 'x' }, null, {}, 401)
const demo = step('业务账号登录（STAFF）', 'POST', '/api/auth/login', { username: 'demo', password: 'ElderDemo@2026' }, null, {}, 200,
  d => d.data?.role === 'STAFF' && d.data?.accessToken && d.data?.refreshToken)
const token = demo.data?.data?.accessToken
const refreshToken = demo.data?.data?.refreshToken
lines.push(`  身份: tenantId=${demo.data?.data?.tenantId} · role=${demo.data?.data?.role}`)
step('JWT 身份回读', 'GET', '/api/auth/me', null, token, {}, 200, d => d.data?.username === 'demo')
const rotated = step('Refresh 令牌轮换', 'POST', '/api/auth/refresh', { refreshToken }, null, {}, 200, d => !!d.data?.accessToken)
const token2 = rotated.data?.data?.accessToken || token
const viewer = step('只读账号登录（VIEWER）', 'POST', '/api/auth/login', { username: 'viewer', password: 'ElderView@2026' }, null, {}, 200,
  d => d.data?.role === 'VIEWER')
step('VIEWER 写订单越权拒绝', 'POST', '/api/orders',
  { familyUserId: 2, elderUserId: 1, serviceType: '上门测血压', timeSlot: '10:00-11:00', address: '演示小区 1 号楼 101' },
  viewer.data?.data?.accessToken, {}, 403)
step('伪造 X-Tenant-Id 拒绝', 'GET', '/api/orders', null, token2, { 'X-Tenant-Id': 'T-OTHER' }, 403)

// 2. 预约写库 + Redis 防重 409
lines.push('', '## 3. 预约写库与 Redis SETNX 防重（409）', '')
await sleep(750)
const requestKey = 'MVP-' + Date.now()
const apptBody = {
  requestKey, elderUserId: 1, familyUserId: 2, serviceType: '上门测血压',
  serviceDate: '2026-12-31', timeSlot: '10:00-11:00',
  address: '演示小区 1 号楼 101', remark: '闭环验收'
}
const appt = step('首次预约写库', 'POST', '/api/appointments', apptBody, token2, {}, 200, d => !!d.data?.id)
await sleep(750)
step('同 requestKey 重复预约拦截', 'POST', '/api/appointments', apptBody, token2, {}, 409)
step('预约列表回读新增记录', 'GET', '/api/appointments?elderUserId=1', null, token2, {}, 200,
  d => (d.data || []).some(x => x.id === appt.data?.data?.id))
const lockCheck = spawnSync('redis-cli', ['-p', '6380', 'EXISTS', 'eldercare:appointment:lock:' + requestKey], { encoding: 'utf8' }).stdout.trim()
lines.push(`  Redis 锁键 eldercare:appointment:lock:${requestKey} EXISTS=${lockCheck}（1=防重锁生效）`)

// 3. 订单接单写库
lines.push('', '## 4. 订单创建与接单状态流转（写库回读）', '')
await sleep(750)
const order = step('创建服务订单', 'POST', '/api/orders',
  { familyUserId: 2, elderUserId: 1, serviceType: '上门测血压', timeSlot: '10:00-11:00', address: '演示小区 1 号楼 101', remark: '闭环验收' },
  token2, {}, 200, d => !!d.data?.id)
const orderId = order.data?.data?.id
await sleep(750)
step('订单接单流转 ACCEPTED', 'POST', `/api/orders/${orderId}/status`,
  { status: 'ACCEPTED', caregiverUserId: 3 }, token2, {}, 200, d => d.data?.status === 'ACCEPTED')
step('订单详情回读', 'GET', `/api/orders/${orderId}`, null, token2, {}, 200, d => d.data?.status === 'ACCEPTED')

// 4. 护理任务接单 + 服务记录写库（同时写 health_record，供语音查同一数据）
lines.push('', '## 5. 护理任务接单、服务记录写库与语音同源校验', '')
const assigned = step('查询待接单护理任务', 'GET', '/api/care-tasks?status=ASSIGNED', null, token2, {}, 200,
  d => Array.isArray(d.data))
let taskId = assigned.data?.data?.[0]?.id
let needAccept = !!taskId
if (!taskId) {
  const accepted = step('复用已接单护理任务（可重复验收）', 'GET', '/api/care-tasks?status=ACCEPTED', null, token2, {}, 200,
    d => Array.isArray(d.data) && d.data.length > 0)
  taskId = accepted.data?.data?.[0]?.id
}
await sleep(750)
if (needAccept) {
  step('护理员接单', 'POST', `/api/care-tasks/${taskId}/accept?caregiverUserId=3`, null, token2, {}, 200,
    d => d.data?.status === 'ACCEPTED')
}
const taskDetail = step('读取任务归属老人', 'GET', `/api/care-tasks/${taskId}`, null, token2, {}, 200, d => !!d.data?.elderUserId)
const elderId = taskDetail.data?.data?.elderUserId || 1
await sleep(750)
step('提交服务记录（血压 158/98 写 care_task + health_record）', 'POST', `/api/care-tasks/${taskId}/record?caregiverUserId=3`,
  { serviceNote: '闭环验收：上门测血压并叮嘱按时用药', systolic: 158, diastolic: 98, heartRate: 86 },
  token2, {}, 200, d => d.data?.status === 'COMPLETED')
step('任务详情回读服务记录', 'GET', `/api/care-tasks/${taskId}`, null, token2, {}, 200,
  d => d.data?.status === 'COMPLETED' && d.data?.systolic === 158 && d.data?.diastolic === 98)
step(`最新血压回读 158/98（老人 ${elderId}）`, 'GET', `/api/health/elder/${elderId}/latest-blood-pressure`, null, token2, {}, 200,
  d => d.data?.systolic === 158 && d.data?.diastolic === 98)
await sleep(750)
step(`语音查询同一数据源 158 比 98（老人 ${elderId}）`, 'POST', '/api/voice/query',
  { text: '帮我查一下上次量的血压', elderUserId: elderId, mode: 'rule' }, token2, {}, 200,
  d => (d.data?.answer || '').includes('158 比 98'))

// 5. IoT 上报触发跨端状态变化
lines.push('', '## 6. IoT 上报与跨端状态变化（163/101）', '')
await sleep(750)
step('IoT 设备心跳', 'POST', '/iot-api/device/heartbeat',
  { deviceId: 'BP-DEMO-001', elderUserId: 1, model: 'DEMO-BP-100' }, null, {}, 200)
await sleep(750)
step('IoT 血压上报 163/101（MQTT）', 'POST', '/iot-api/device/report',
  { deviceId: 'BP-DEMO-001', elderUserId: 1, systolic: 163, diastolic: 101, heartRate: 92, protocol: 'MQTT', model: 'DEMO-BP-100' },
  null, {}, 200)
step('最新血压已变为 163/101', 'GET', '/api/health/elder/1/latest-blood-pressure', null, token2, {}, 200,
  d => d.data?.systolic === 163 && d.data?.diastolic === 101)
await sleep(750)
step('语音查询同步变为 163 比 101', 'POST', '/api/voice/query',
  { text: '帮我查一下上次量的血压', elderUserId: 1, mode: 'rule' }, token2, {}, 200,
  d => (d.data?.answer || '').includes('163 比 101'))
step('家属告警通知含 163/101', 'GET', '/api/notifications?familyUserId=2', null, token2, {}, 200,
  d => (d.data || []).some(n => (n.content || '').includes('163/101')))
step('设备在线状态', 'GET', '/api/iot/devices', null, token2, {}, 200,
  d => (d.data || []).some(x => x.online))

// 6. 浏览器跨端页面一致性（真实 SPA 渲染）
lines.push('', '## 7. 浏览器跨端页面一致性（同批无头 Chrome）', '')
const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-mvp-capture-${Date.now()}`,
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
    const id = ++seq; pending.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expr => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  const waitFor = async (expr, ms = 20000) => {
    for (let i = 0; i < ms / 400; i++) {
      try { const v = await evalJs(expr); if (v) return v } catch {}
      await sleep(400)
    }
    return null
  }
  await send('Page.enable')
  await send('Runtime.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: BASE + '/' })
  await waitFor(`document.body && document.body.innerText.includes('让科技守护每一位长辈的日常照护')`, 20000)
  await evalJs(`localStorage.setItem('eldercare_locale','zh')`)

  const views = [
    ['H5 健康档案 163/101', '/app/#/pages/family/health', '163 / 101', '01-mvp-h5-health.png', false],
    ['H5 订单状态中文', '/app/#/pages/family/orders', '已完成', '02-mvp-h5-orders.png', false],
    ['机器人语音查同一数据', '/robot/', '亲情通话', '03-mvp-robot.png', false],
    ['IoT 操作台最新上报', '/iot/', '163', '04-mvp-iot.png', false]
  ]
  for (const [name, url, marker, shotName] of views) {
    await send('Page.navigate', { url: BASE + url })
    const ok = await waitFor(`document.body && document.body.innerText.includes(${JSON.stringify(marker)})`, 25000)
    if (name === '机器人语音查同一数据') {
      // 必须等待 app.js 完成加载（showPanel 已定义），否则静态 HTML 的 value 会让等待过早返回
      const initOk = await waitFor(`typeof showPanel === 'function' && document.getElementById('voiceText')?.value.trim().length > 0`, 15000)
      await evalJs(`document.getElementById('btn-voice')?.click()`)
      await sleep(450)
      await evalJs(`document.getElementById('btn-ask')?.click()`)
      const voiceOk = initOk && await waitFor(`document.body.innerText.includes('163 比 101')`, 20000)
      lines.push(`- H5/机器人语音播报 163 比 101: ${voiceOk ? 'PASS' : 'FAIL'}`)
      if (!voiceOk) failures++
    }
    lines.push(`- ${name}: ${ok ? 'PASS' : 'FAIL'} · 截图 docs/screenshots/mvp/${shotName}`)
    if (!ok) failures++
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, shotName), Buffer.from(data, 'base64'))
  }
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}

// 7. 清理验收预约（释放 Redis 锁）
const del = step('清理验收预约并释放防重锁', 'DELETE', `/api/appointments/${appt.data?.data?.id}`, null, token2, {}, 200)
lines.push('', '## 8. 异常与越权证据汇总', '')
lines.push('- 401 未登录写接口拒绝 · 403 VIEWER 写越权拒绝 · 403 伪造租户拒绝 · 409 Redis 防重拒绝 · 429 连续写限流见 docs/deploy-curl-evidence.txt')
lines.push('', `结论: ${failures === 0 ? 'PASS（登录权限、预约接单记录写库、Redis 防重、语音同源与跨端状态变化闭环全部通过）' : 'FAIL（' + failures + ' 项未通过）'}`)
fs.writeFileSync(REPORT, lines.join('\n') + '\n', 'utf8')
console.log(lines.join('\n'))
process.exit(failures === 0 ? 0 : 1)
