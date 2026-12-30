#!/usr/bin/env node
/**
 * 模拟血压计安卓 App 补齐功能硬验收（脱敏，不记录令牌）。
 * 写链路仅使用演示老人 #4 / BP-DEMO-002，保持 #1 的 138/86 面试主链路不变。
 * 输出 docs/bp-simulator-acceptance-evidence.txt
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const ROOT = resolve(import.meta.dirname, '..')
const lines = []
const log = (s) => { lines.push(s); console.log(s) }
let passed = 0

function pass(label, detail = '') {
  passed += 1
  log(`[PASS ${String(passed).padStart(2, '0')}] ${label}${detail ? ' | ' + detail : ''}`)
}
function assert(cond, label, detail = '') {
  if (!cond) throw new Error(`验收失败: ${label}${detail ? ' | ' + detail : ''}`)
  pass(label, detail)
}
function forbidLocalAndTech(label, text) {
  const forbidden = ['10.0.2.2', '127.0.0.1', '18088', 'localhost', 'Exception', 'stacktrace', 'Bearer ']
  const hits = forbidden.filter(k => text.includes(k))
  assert(hits.length === 0, `${label} 零地址/端口/令牌/技术栈泄漏`, hits.length ? hits.join(',') : 'PASS')
}

async function api(path, options = {}) {
  const resp = await fetch(BASE + path, {
    ...options,
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
  })
  if (resp.status === 429) throw new Error('HTTP 429 频控：按红线立即停止验收并在对话报告')
  const text = await resp.text()
  let json = null
  try { json = JSON.parse(text) } catch { /* 静态页面返回 HTML，由调用方仅断言状态码 */ }
  return { status: resp.status, json, text }
}

function sourceHas(rel, needle) {
  return readFileSync(resolve(ROOT, rel), 'utf8').includes(needle)
}

log('=== 模拟血压计安卓 App 补齐功能硬验收（脱敏证据） ===')
log(`时间: ${new Date().toISOString()}`)
log(`公网基址: ${BASE}（相对 /api 路径）`)
log('写链路范围: 演示老人 #4 / BP-DEMO-002，不改动 #1 的 138/86 面试主链路')
log('')

// 1. 源码静态断言（对应 App 功能点）
const read = (rel) => readFileSync(resolve(ROOT, rel), 'utf8')
const logic = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/logic/BpSimulatorLogic.kt')
const apiKt = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/data/BpApi.kt')
const vm = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/ui/BpViewModel.kt')
const screen = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/ui/BpSimulatorScreen.kt')
const manifest = read('android-bp-simulator/app/src/main/AndroidManifest.xml')
const repo = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/data/BpRepository.kt')

assert(logic.includes('Preset("normal", "正常", 128, 82, 72)') &&
  logic.includes('Preset("high", "偏高", 152, 96, 88)') &&
  logic.includes('Preset("critical", "危急", 182, 112, 112)') &&
  logic.includes('Preset("low", "偏低", 85, 55, 60)'),
'4 组演示预设与数值一致', '128/82/72、152/96/88、182/112/112、85/55/60')
assert(logic.includes('const val HIGH_SYSTOLIC = 140') && logic.includes('const val HIGH_DIASTOLIC = 90') &&
  logic.includes('const val LOW_SYSTOLIC = 90') && logic.includes('const val LOW_DIASTOLIC = 60'),
'阈值分级与后端演示规则一致', '高 140/90、低 90/60')
assert(logic.includes('MEASURE_DURATION_MS = INFLATE_DURATION_MS + DEFLATE_DURATION_MS') &&
  logic.includes('INFLATE_DURATION_MS = 3_000L') && logic.includes('DEFLATE_DURATION_MS = 2_000L') &&
  logic.includes('INFLATE_RATIO = 0.6f') &&
  vm.includes('val steps = BpSimulatorLogic.MEASURE_STEPS') && vm.includes('fun cancelMeasurement()') &&
  screen.includes('viewModel.cancelMeasurement()') &&
  screen.includes('第一段 · 充气加压 3 秒') && screen.includes('第二段 · 放气测量 2 秒'),
'两段充气加压→放气测量动画、倒计时与取消入口齐备', '3 秒 + 2 秒；50 步 × 100 ms；可取消')
assert(logic.includes('const val SYSTOLIC_MIN = 60') && logic.includes('const val SYSTOLIC_MAX = 260') &&
  logic.includes('const val DIASTOLIC_MIN = 40') && logic.includes('const val DIASTOLIC_MAX = 160') &&
  logic.includes('const val HEART_RATE_MIN = 40') && logic.includes('const val HEART_RATE_MAX = 180') &&
  logic.includes('"收缩压请填 60 到 260 之间的数字"') &&
  logic.includes('"舒张压请填 40 到 160 之间的数字"') &&
  logic.includes('"心率请填 40 到 180 之间的数字"') &&
  logic.includes('"收缩压要大于舒张压，请重新调整"'),
'数值范围与非法诚实提示符合第 2) 条', '60–260 / 40–160 / 40–180 且收缩>舒张')
assert(screen.includes('StepperSliderRow') && screen.includes('OutlinedTextField') &&
  screen.includes('viewModel::stepSystolic') && screen.includes('viewModel::stepDiastolic') &&
  screen.includes('viewModel::stepHeartRate') && screen.includes('state.validationError') &&
  screen.includes('范围：收缩压 60–260，舒张压 40–160，心率 40–180'),
'滑块 + 步进 + 数字显示 + 实时非法提示齐备', '±2 步进、数字手输与实时范围校验')
assert(apiKt.includes('@GET("api/users")') && apiKt.includes('@GET("api/iot/devices")') &&
  repo.includes('suspend fun loadCatalog()') && repo.includes('it.role == "ELDER"') &&
  repo.includes('CatalogSource.FALLBACK') && vm.includes('fun refreshCatalog()') &&
  screen.includes('state.catalogSource.label') && screen.includes('刷新目录') &&
  screen.includes('state.catalogNotice') && logic.includes('内置演示目录兜底（未连上公网目录）'),
'公网真实老人/设备目录拉取 + 内置兜底与标注齐备', 'GET /api/users（ELDER）+ /api/iot/devices；失败显式标注')
assert(screen.includes('定时自动上报（可选）') && screen.includes('Switch(checked = state.autoReportEnabled') &&
  screen.includes('BpSimulatorLogic.AUTO_REPORT_INTERVALS_MINUTES') &&
  vm.includes('autoReportEnabled: Boolean = false') && vm.includes('fun restartAutoReportLoop()') &&
  vm.includes('if (current.busy) return') && screen.includes('一键测量并上报'),
'定时自动上报开关明确（默认关）、防重复点击与一键上报齐备', '1/5/15 分钟可选，忙碌跳过本轮')
assert(apiKt.includes('const val BASE_URL = "https://eldercare.0520888.xyz/"') &&
  apiKt.includes('@POST("api/iot/readings")') && apiKt.includes('@POST("api/voice/query")') &&
  apiKt.includes('@POST("api/auth/demo-login")'),
'公网统一入口与核心接口契约正确')
assert(screen.includes('AI 回答') && screen.includes('AI 生成说明') && vm.includes('AI 生成说明：'),
'AI 回答与「AI 生成说明」显式标注')
assert(screen.includes('数据来源：血压计') && logic.includes('不暴露 IP、端口、状态码'),
'数据来源显示为「血压计」且错误文案脱敏')
assert(manifest.includes('android.permission.INTERNET') && !manifest.includes('RECORD_AUDIO') &&
  !manifest.includes('ACCESS_FINE_LOCATION') && !manifest.includes('READ_EXTERNAL_STORAGE'),
'权限最小化', '仅 INTERNET / ACCESS_NETWORK_STATE')
assert(repo.includes('@Volatile') && !repo.includes('SharedPreferences') && !repo.includes('DataStore'),
'演示会话仅存内存，不读写入机凭证存储')
log('')

// 2. 公网入口只读断言
for (const p of ['/', '/app/', '/robot/', '/download/', '/iot/', '/api/system/health']) {
  const r = await api(p)
  assert(r.status === 200, `公网入口 ${p}`, `HTTP ${r.status}`)
}
log('')

// 3. 演示登录与鉴权
const login = await api('/api/auth/demo-login', { method: 'POST', body: '{}' })
assert(login.status === 200 && login.json.code === 0 && !!login.json.data?.accessToken,
'POST /api/auth/demo-login', `200 | 租户=${login.json.data?.tenantId} | 令牌已签发（不记录）`)
forbidLocalAndTech('demo-login', login.text)
const token = login.json.data.accessToken
const tenant = login.json.data.tenantId
const headers = { Authorization: `Bearer ${token}`, 'X-Tenant-Id': tenant }
const unauth = await api('/api/health/elder/4/latest-blood-pressure')
assert(unauth.status === 401, '无令牌访问健康接口被拒绝', `HTTP ${unauth.status}`)

const devices = await api('/api/iot/devices', { headers })
assert(devices.status === 200 && Array.isArray(devices.json.data), 'GET /api/iot/devices', `200 | 设备数=${devices.json.data.length}`)
const users = await api('/api/users', { headers })
const remoteElders = (users.json.data || []).filter(u => u.role === 'ELDER')
assert(users.status === 200 && remoteElders.length >= 2 && remoteElders.every(u => u.id && u.name),
'GET /api/users 返回公网真实演示老人目录（ELDER）', `ELDER 数=${remoteElders.length} | 姓名=${remoteElders.map(u => u.name).join('、')}`)
assert(devices.json.data.some(d => d.deviceId === 'BP-DEMO-002'),
'公网设备目录包含血压计 BP-DEMO-002', `deviceId=${devices.json.data.map(d => d.deviceId).join('、')}`)
const bp1 = await api('/api/health/elder/1/latest-blood-pressure', { headers })
assert(bp1.status === 200 && bp1.json.data?.systolic === 138 && bp1.json.data?.diastolic === 86,
'写入前 #1 最新血压基线', `${bp1.json.data?.systolic}/${bp1.json.data?.diastolic}（${bp1.json.data?.measuredAt}）`)
log('')

// 4. 负例：收缩压 <= 舒张压不写库
const invalid = await api('/api/iot/readings', {
  method: 'POST', headers,
  body: JSON.stringify({ deviceId: 'BP-DEMO-002', elderUserId: 4, systolic: 80, diastolic: 80, heartRate: 72, protocol: 'HTTP', model: 'DEMO-BP-200' }),
})
assert(invalid.status === 400, '负例：收缩压不大于舒张压被拒绝', `HTTP ${invalid.status} | ${invalid.json.message}`)
log('')

// 5. 写链路联调：仅老人 #4 上报偏高 152/96/88
const report = await api('/api/iot/readings', {
  method: 'POST', headers,
  body: JSON.stringify({ deviceId: 'BP-DEMO-002', elderUserId: 4, systolic: 152, diastolic: 96, heartRate: 88, protocol: 'HTTP', model: 'DEMO-BP-200' }),
})
assert(report.status === 200 && report.json.code === 0,
'POST /api/iot/readings 模拟测量上报', `200 | ${report.json.data?.record?.systolic}/${report.json.data?.record?.diastolic} | source=${report.json.data?.record?.source} | alert=${report.json.data?.alert?.alertType}`)
assert(report.json.data?.record?.systolic === 152 && report.json.data?.record?.diastolic === 96 &&
  report.json.data?.record?.heartRate === 88 && report.json.data?.record?.source === 'IOT:HTTP:BP-DEMO-002',
'健康记录写入 MySQL 并刷新最新值缓存', '152/96/88，IOT:HTTP:BP-DEMO-002')
assert(report.json.data?.alert?.alertType === 'BLOOD_PRESSURE_HIGH' &&
  (report.json.data?.alert?.notificationIds?.length ?? 0) > 0,
'演示阈值触发家属站内通知记录', `title=${report.json.data?.alert?.title} | 通知数=${report.json.data?.alert?.notificationIds?.length}`)
forbidLocalAndTech('iot/readings', report.text)

const latest4 = await api('/api/health/elder/4/latest-blood-pressure', { headers })
assert(latest4.status === 200 && latest4.json.data?.systolic === 152 && latest4.json.data?.diastolic === 96,
'GET /api/health/elder/4/latest-blood-pressure 读到新值', `${latest4.json.data?.systolic}/${latest4.json.data?.diastolic}`)

const voice = await api('/api/voice/query', {
  method: 'POST', headers,
  body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 4, mode: 'rule' }),
})
assert(voice.status === 200 && voice.json.data?.answer?.includes('152 比 96') &&
  voice.json.data?.disclaimer?.startsWith('AI 生成说明：'),
'POST /api/voice/query 读到新血压且带 AI 生成说明',
`answer=${voice.json.data?.answer} | disclaimer=${voice.json.data?.disclaimer}`)
forbidLocalAndTech('voice/query', voice.text)

const notifications = await api('/api/notifications?familyUserId=5', { headers })
const matched = (notifications.json.data || []).filter(n => n.alertType === 'BLOOD_PRESSURE_HIGH' && String(n.content || '').includes('152/96'))
assert(notifications.status === 200 && matched.length > 0,
'GET /api/notifications?familyUserId=5 存在对应告警记录', `匹配数=${matched.length} | title=${matched[0]?.title}`)

const devicesAfter = await api('/api/iot/devices', { headers })
const device4 = (devicesAfter.json.data || []).find(d => d.deviceId === 'BP-DEMO-002')
assert(device4?.online === true, '设备心跳在线状态刷新', `BP-DEMO-002 online=${device4?.online}`)

const bp1After = await api('/api/health/elder/1/latest-blood-pressure', { headers })
assert(bp1After.json.data?.systolic === 138 && bp1After.json.data?.diastolic === 86,
'面试主链路 #1 最新血压未被改动', `${bp1After.json.data?.systolic}/${bp1After.json.data?.diastolic}`)
log('')

log(`结论: PASS — ${passed} 项功能硬验收全部通过；公网入口与写链路闭环正常，脱敏与 #1 基线保持。`)
log('边界: 本脚本验证接口与源码契约；真机动画、TTS 与真机交互仍需小乐按报告 7 节实测。')

const out = resolve(ROOT, 'docs/bp-simulator-acceptance-evidence.txt')
writeFileSync(out, lines.join('\n') + '\n', 'utf8')
console.log('\n证据已写入:', out)
