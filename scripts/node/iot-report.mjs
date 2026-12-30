#!/usr/bin/env node
/**
 * Node 辅助工具：IoT 模拟上报与读回核验（默认上报血氧，不覆盖血压基线 138/86）。
 * 用法：
 *   node scripts/node/iot-report.mjs
 *   node scripts/node/iot-report.mjs --gateway http://127.0.0.1:18090   # 走 IoT 网关 MQTT 桥接（本机）
 * 复用 scripts/node/lib/check-core.mjs；脱敏，不打印令牌/验证码/Cookie。
 */
import { writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { BASE, postJson, fetchJson, demoLogin, createChecker } from './lib/check-core.mjs'

const USE_GATEWAY = process.argv.includes('--gateway')
const GW = USE_GATEWAY ? (process.argv[process.argv.indexOf('--gateway') + 1] || 'http://127.0.0.1:18090') : null
const OUTPUT = USE_GATEWAY
  ? 'docs/evidence/scripts-tooling-20261231/node-iot-report-gateway.txt'
  : 'docs/evidence/scripts-tooling-20261231/node-iot-report.txt'
const checker = createChecker()
const { ok, lines } = checker
const { staffToken, token } = await demoLogin()

lines.push('Node 辅助 IoT 模拟上报运行证据（脱敏，2026-12-31）')
lines.push(`Base: ${BASE}${GW ? ' | Gateway: ' + GW : ''}`)
lines.push('定位: 辅助联调工具，模拟演示设备向真实后端上报；模拟测量·演示数据·非医疗诊断。')
lines.push('')

const reading = {
  deviceId: 'DEMO-MULTI-001', elderUserId: 1,
  recordType: 'BLOOD_OXYGEN', spo2: 97, protocol: USE_GATEWAY ? 'MQTT' : 'HTTP',
}
let reportStatus, reportBody
if (GW) {
  const r = await postJson('/api/device/report', reading, null, GW)
  reportStatus = r.status
  reportBody = await r.json()
  ok(reportStatus === 200 && reportBody?.protocol === 'MQTT' && typeof reportBody?.mqttTopic === 'string',
    'POST 网关 /api/device/report → MQTT 桥接成功', `topic=${reportBody?.mqttTopic}`)
} else {
  const r = await postJson('/api/iot/readings', reading, staffToken)
  reportStatus = r.status
  reportBody = await r.json()
  ok(reportStatus === 200 && reportBody?.code === 0, 'POST /api/iot/readings 上报血氧 97% → 200')
}

const latest = await fetchJson('/api/health/elder/1/latest?recordType=BLOOD_OXYGEN', token)
const latestJ = await latest.json()
ok(latest.status === 200 && String(latestJ?.data?.spo2) === '97', '最新缓存读到血氧 97%')
const hist = await fetchJson('/api/health/records?elderUserId=1&recordType=BLOOD_OXYGEN', token)
const histJ = await hist.json()
ok(hist.status === 200 && Array.isArray(histJ?.data) && histJ.data.length >= 1,
  '历史记录可读到血氧入库数据', `${histJ.data?.length} 条`)
const bp = await fetchJson('/api/health/elder/1/latest?recordType=BLOOD_PRESSURE', token)
const bpJ = await bp.json()
ok(bp.status === 200 && bpJ?.data?.systolic === 138 && bpJ?.data?.diastolic === 86,
  '血压基线 138/86 未被覆盖')

lines.push('')
lines.push(`结论: PASS — ${checker.passed} 项 IoT 上报与读回核验通过（不含令牌/验证码/Cookie）。`)
const text = lines.join('\n') + '\n'
writeFileSync(resolve(OUTPUT), text, 'utf8')
console.log(`证据已写入: ${OUTPUT}`)
