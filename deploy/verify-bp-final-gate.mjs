#!/usr/bin/env node
/**
 * 第 5) 条最终门禁：公网复测 + 真实上报一笔演示数据 + 语音/最新血压回读 + 恢复演示基线
 * 令牌仅存内存，证据文件全脱敏（不记录令牌、地址、端口或个人信息）
 * 用法：node deploy/verify-bp-final-gate.mjs
 * 输出：docs/bp-final-gate-evidence.txt
 */
import { writeFileSync } from 'node:fs'

const BASE = 'https://eldercare.0520888.xyz'
const lines = []
const log = (s) => { lines.push(s); console.log(s) }
let passed = 0
const assert = (cond, name, detail = '') => {
  if (!cond) throw new Error('FAIL: ' + name + (detail ? ' | ' + detail : ''))
  passed++
  log(`[PASS ${String(passed).padStart(2, '0')}] ${name}${detail ? ' | ' + detail : ''}`)
}
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

async function api(path, { method = 'GET', headers = {}, body } = {}) {
  const r = await fetch(BASE + path, { method, headers, body })
  const text = await r.text()
  let json = null
  try { json = JSON.parse(text) } catch {}
  return { status: r.status, json, text }
}
// 脱敏检查：证据文本不允许出现任何本地地址、端口、令牌片段
const forbidLeak = (label, token, text) => {
  const bad = ['127.0.0.1', '18088', '18090', '18081', 'localhost', 'Bearer ']
    .concat(token ? [token.slice(0, 16)] : [])
    .filter(k => text.includes(k))
  assert(bad.length === 0, `${label} 响应脱敏（无地址/端口/令牌）`, bad.length ? '命中敏感片段' : 'clean')
}

log('=== 第 5) 条最终门禁：公网复测 + 真实上报回读 + 恢复基线（脱敏证据） ===')
log('time=' + new Date().toISOString() + ' base=' + BASE)

log('\n--- 1. 部署后公网入口复测 ---')
for (const p of ['/', '/download/', '/iot/', '/api/system/health', '/app/', '/robot/', '/admin/']) {
  const r = await api(p)
  assert(r.status === 200, `GET ${p} -> 200`, `${r.text.length} chars`)
}
const dl = await api('/download/')
assert(dl.status === 200 && dl.text.includes('id="bp-simulator"') && dl.text.includes('/download/anban-bp-simulator-1.0.0.apk'), '下载页新增独立卡在线')
const site = await api('/')
assert(site.status === 200 && site.text.includes('https://eldercare.0520888.xyz/download/#bp-simulator'), '官网演示入口新链接在线')

log('\n--- 2. 演示登录（令牌仅存内存）与基线只读查询 ---')
const login = await api('/api/auth/demo-login', { method: 'POST', body: '{}' })
assert(login.status === 200 && login.json?.data?.accessToken, 'POST /api/auth/demo-login 200 | 令牌已签发（不记录）')
const token = login.json.data.accessToken
forbidLeak('demo-login', null, login.text)
const headers = { Authorization: 'Bearer ' + token, 'X-Tenant-Id': String(login.json.data.tenantId), 'Content-Type': 'application/json' }

const bp1Before = await api('/api/health/elder/1/latest-blood-pressure', { headers })
assert(bp1Before.status === 200 && bp1Before.json?.data?.systolic === 138 && bp1Before.json?.data?.diastolic === 86,
  '面试主链路 #1 基线', `${bp1Before.json?.data?.systolic}/${bp1Before.json?.data?.diastolic}`)
const bp4Before = await api('/api/health/elder/4/latest-blood-pressure', { headers })
const baseline4 = bp4Before.json?.data
assert(bp4Before.status === 200 && baseline4?.systolic > 0 && baseline4?.diastolic > 0,
  '演示老人 #4 基线', `${baseline4?.systolic}/${baseline4?.diastolic}/${baseline4?.heartRate} (${baseline4?.source})`)
forbidLeak('latest-blood-pressure', token, bp4Before.text)

const voiceBefore = await api('/api/voice/query', { method: 'POST', headers, body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 4, mode: 'rule' }) })
assert(voiceBefore.status === 200 && voiceBefore.json?.data?.answer?.includes(`${baseline4.systolic} 比 ${baseline4.diastolic}`),
  '语音查询基线一致', voiceBefore.json?.data?.answer)

log('\n--- 3. 真实上报一笔演示数据（血压计 App 同款网关链路，先心跳再上报） ---')
// 取与 #1(138/86) 和 #4 基线都不同的正常值，确保回读一定是新值
const testReading = { systolic: 136, diastolic: 84, heartRate: 76 }
if (testReading.systolic === baseline4.systolic && testReading.diastolic === baseline4.diastolic) {
  testReading.systolic = 126
  testReading.diastolic = 80
  testReading.heartRate = 74
}
const heartbeat = await api('/iot-api/device/heartbeat', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ deviceId: 'BP-DEMO-002', elderUserId: 4, model: 'DEMO-BP-200' }),
})
assert(heartbeat.status === 200 && heartbeat.json?.data?.online === true, 'POST /iot-api/device/heartbeat 200 | online=true')
const report = await api('/iot-api/device/report', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ ...testReading, deviceId: 'BP-DEMO-002', elderUserId: 4, protocol: 'MQTT', model: 'DEMO-BP-200' }),
})
assert(report.status === 200 && report.json?.protocol === 'MQTT' &&
  report.json?.mqttTopic === 'eldercare/device/BP-DEMO-002/blood-pressure',
  'POST /iot-api/device/report 200 | 服务端发布回环 MQTT 主题', report.json?.mqttTopic)
assert(report.json?.latestBloodPressure?.systolic === testReading.systolic &&
  report.json?.latestBloodPressure?.diastolic === testReading.diastolic &&
  report.json?.latestBloodPressure?.source === 'IOT:MQTT:BP-DEMO-002',
  '服务端订阅入库并刷新最新值缓存', `source=${report.json?.latestBloodPressure?.source}`)
forbidLeak('iot-api/device/report', token, report.text)

log('\n--- 4. 回读验证：最新血压与语音查询读到刚上报值 ---')
let latest4 = null
for (let i = 0; i < 10; i++) {
  latest4 = await api('/api/health/elder/4/latest-blood-pressure', { headers })
  if (latest4.json?.data?.systolic === testReading.systolic && latest4.json?.data?.diastolic === testReading.diastolic) break
  await sleep(400)
}
assert(latest4.status === 200 && latest4.json?.data?.systolic === testReading.systolic && latest4.json?.data?.diastolic === testReading.diastolic,
  'GET /api/health/elder/4/latest-blood-pressure 读到刚上报值', `${latest4.json?.data?.systolic}/${latest4.json?.data?.diastolic}`)
let voiceTest = null
for (let i = 0; i < 10; i++) {
  voiceTest = await api('/api/voice/query', { method: 'POST', headers, body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 4, mode: 'rule' }) })
  if (voiceTest.json?.data?.answer?.includes(`${testReading.systolic} 比 ${testReading.diastolic}`)) break
  await sleep(400)
}
assert(voiceTest.status === 200 && voiceTest.json?.data?.answer?.includes(`${testReading.systolic} 比 ${testReading.diastolic}`) &&
  voiceTest.json?.data?.disclaimer?.startsWith('AI 生成说明：'),
  'POST /api/voice/query 读到刚上报值并带 AI 生成说明', voiceTest.json?.data?.answer)
forbidLeak('voice/query', token, voiceTest.text)
const bp1During = await api('/api/health/elder/1/latest-blood-pressure', { headers })
assert(bp1During.json?.data?.systolic === 138 && bp1During.json?.data?.diastolic === 86, '验证期间 #1 主链路仍为 138/86')

log('\n--- 5. 恢复演示基线（同链路回写 #4 验证前最新值） ---')
const restoreHb = await api('/iot-api/device/heartbeat', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ deviceId: 'BP-DEMO-002', elderUserId: 4, model: 'DEMO-BP-200' }),
})
assert(restoreHb.status === 200 && restoreHb.json?.data?.online === true, '恢复前心跳 200')
const restore = await api('/iot-api/device/report', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({
    deviceId: 'BP-DEMO-002', elderUserId: 4, protocol: 'MQTT', model: 'DEMO-BP-200',
    systolic: baseline4.systolic, diastolic: baseline4.diastolic, heartRate: baseline4.heartRate,
  }),
})
assert(restore.status === 200 && restore.json?.latestBloodPressure?.systolic === baseline4.systolic &&
  restore.json?.latestBloodPressure?.diastolic === baseline4.diastolic,
  '恢复上报成功', `${baseline4.systolic}/${baseline4.diastolic}/${baseline4.heartRate}`)
let bp4Restored = null
for (let i = 0; i < 10; i++) {
  bp4Restored = await api('/api/health/elder/4/latest-blood-pressure', { headers })
  if (bp4Restored.json?.data?.systolic === baseline4.systolic && bp4Restored.json?.data?.diastolic === baseline4.diastolic) break
  await sleep(400)
}
assert(bp4Restored.json?.data?.systolic === baseline4.systolic && bp4Restored.json?.data?.diastolic === baseline4.diastolic,
  '回读确认 #4 最新血压已恢复到验证前', `${bp4Restored.json?.data?.systolic}/${bp4Restored.json?.data?.diastolic}`)
const voiceRestored = await api('/api/voice/query', { method: 'POST', headers, body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 4, mode: 'rule' }) })
assert(voiceRestored.json?.data?.answer?.includes(`${baseline4.systolic} 比 ${baseline4.diastolic}`),
  '语音查询恢复到验证前读数', voiceRestored.json?.data?.answer)
const bp1After = await api('/api/health/elder/1/latest-blood-pressure', { headers })
assert(bp1After.json?.data?.systolic === 138 && bp1After.json?.data?.diastolic === 86,
  '回读确认 #1 面试主链路始终为 138/86', `${bp1After.json?.data?.systolic}/${bp1After.json?.data?.diastolic}`)

log(`\n结论: PASS — ${passed} 项最终门禁全部通过。`)
log('数据说明: 本轮向演示老人 #4 / BP-DEMO-002 新增 2 条演示健康记录（验证 1 条 + 基线恢复 1 条）；')
log('最新血压与语音查询均已恢复到验证前值，#1 面试主链路 138/86 未变；演示数据每 6 小时自动重置。')
log('证据: 令牌仅存内存，未写入日志；不含地址、端口、账号密码或个人信息。')

writeFileSync('docs/bp-final-gate-evidence.txt', lines.join('\n') + '\n', 'utf8')
