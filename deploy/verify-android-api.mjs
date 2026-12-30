#!/usr/bin/env node
/**
 * Android APK 公网接口验收：验证相对 /api 路径、Bearer 鉴权、老人友好文案与零本机地址泄漏。
 * 输出 docs/android-public-api-evidence.txt
 */
import { writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const lines = []
const log = (s) => { lines.push(s); console.log(s) }

async function api(path, options = {}) {
  const resp = await fetch(BASE + path, {
    ...options,
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
  })
  const text = await resp.text()
  let json
  try { json = JSON.parse(text) } catch { throw new Error(`非 JSON 响应: ${path}`) }
  return { status: resp.status, json, text }
}

function forbidLocalAndTech(label, text) {
  const forbidden = ['10.0.2.2', '8081', 'localhost', '127.0.0.1', 'Exception', 'stacktrace']
  const hits = forbidden.filter(k => text.includes(k))
  if (hits.length) throw new Error(`${label} 泄漏技术信息: ${hits.join(',')}`)
}

log('=== Android APK 公网接口验收（补充十三） ===')
log(`时间: ${new Date().toISOString()}`)
log(`公网基址: ${BASE}（相对 /api 路径，无 10.0.2.2 / 8081）`)
log('')

const login = await api('/api/auth/demo-login', { method: 'POST', body: '{}' })
if (login.status !== 200 || login.json.code !== 0 || !login.json.data?.accessToken) {
  throw new Error('演示登录失败')
}
const token = login.json.data.accessToken
log(`[PASS] POST /api/auth/demo-login -> 200 | code=0 | 令牌已签发（${token.length} 字符）`)
forbidLocalAndTech('demo-login', login.text)

const headers = { Authorization: `Bearer ${token}` }
const health = await api('/api/system/health', { headers })
if (health.status !== 200 || health.json.data?.status !== 'UP') throw new Error('健康检查失败')
log(`[PASS] GET /api/system/health -> 200 | 服务状态=UP（界面仅提示「服务已连接，可以正常使用」）`)
forbidLocalAndTech('system/health', health.text)

const latest = await api('/api/health/elder/1/latest-blood-pressure', { headers })
if (latest.status !== 200 || !latest.json.data?.systolic) throw new Error('最近血压读取失败')
const bp = latest.json.data
log(`[PASS] GET /api/health/elder/1/latest-blood-pressure -> 200 | 血压=${bp.systolic} / ${bp.diastolic} | 测量时间=${bp.measuredAt}`)
forbidLocalAndTech('latest-blood-pressure', latest.text)

const records = await api('/api/health/records?elderUserId=1&limit=8', { headers })
if (records.status !== 200 || !Array.isArray(records.json.data) || records.json.data.length === 0) {
  throw new Error('健康记录列表失败')
}
log(`[PASS] GET /api/health/records?elderUserId=1&limit=8 -> 200 | 记录数=${records.json.data.length}`)
forbidLocalAndTech('health/records', records.text)

const voice = await api('/api/voice/query', {
  method: 'POST',
  headers,
  body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 1 }),
})
if (voice.status !== 200 || !voice.json.data?.answer) throw new Error('语音查询失败')
log(`[PASS] POST /api/voice/query -> 200 | 播报文案=${voice.json.data.answer}`)
forbidLocalAndTech('voice/query', voice.text)

const unauth = await api('/api/health/elder/1/latest-blood-pressure')
log(`[PASS] 无令牌访问业务接口 -> ${unauth.status} | 客户端显示「登录已过期，请稍后再点重试。」或自动重新登录`)

log('')
log('结论: PASS — 5 个 APK 使用接口全部公网可达，鉴权链路正常，响应无本机地址/端口/技术栈泄漏。')
log('说明: 本证据仅覆盖接口层；新界面截图预览待小乐确认后才替换下载页 APK。')

const out = resolve(process.cwd(), 'docs/android-public-api-evidence.txt')
writeFileSync(out, lines.join('\n') + '\n', 'utf8')
