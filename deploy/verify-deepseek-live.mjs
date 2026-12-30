#!/usr/bin/env node
/**
 * 公网 DeepSeek 真调脱敏验证（不记录密钥、令牌、验证码或 Cookie）。
 * 用法：node deploy/verify-deepseek-live.mjs
 * 输出：docs/deepseek-live-evidence-20261231.txt
 * 证据字段仅限：模型名、耗时、HTTP 状态、引擎、意图、数值一致性、脱敏检查布尔值。
 */
import { readFileSync, statSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { homedir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const REPO = resolve(homedir(), 'eldercare-saas-prototype')
const ENV_FILE = resolve(homedir(), '.eldercare-demo/env')
const OUT = resolve(REPO, 'docs/deepseek-live-evidence-20261231.txt')

const lines = []
let passed = 0
let failed = 0
function ok(cond, label, detail = '') {
  if (cond) passed++
  else failed++
  lines.push(`${cond ? '[PASS]' : '[FAIL]'} ${label}${detail ? ' | ' + detail : ''}`)
}

const envStat = statSync(ENV_FILE)
const envText = readFileSync(ENV_FILE, 'utf8')
const keyLine = envText.split('\n').find(l => l.startsWith('DEEPSEEK_API_KEY=')) || ''
const secretValue = keyLine.slice('DEEPSEEK_API_KEY='.length).trim()
ok(keyLine.length > 'DEEPSEEK_API_KEY='.length && (envStat.mode & 0o777) === 0o600,
  '公网运行 env 含 DEEPSEEK_API_KEY 且权限 0600', `mode=${(envStat.mode & 0o777).toString(8)} keyPresent=${secretValue.length > 0}`)

async function call(path, body, token) {
  const t0 = Date.now()
  const r = await fetch(BASE + path, {
    method: body ? 'POST' : 'GET',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  })
  const text = await r.text()
  return { status: r.status, text, ms: Date.now() - t0 }
}

function noSecret(text) {
  return !secretValue || !text.includes(secretValue)
}

function hasNumbers(text, values) {
  const nums = new Set((text.match(/\d+(?:\.\d+)?/g) || [])
    .map(s => s.replace(/^0+(?=\d)/, '')))
  return values.every(v => nums.has(String(v)))
}

lines.push('公网 DeepSeek 真调脱敏证据（2026-12-31，仅记录模型名/耗时/状态，不记录密钥与令牌）')
lines.push(`Base: ${BASE}`)
lines.push('')

const health = await call('/api/system/health')
const healthJ = JSON.parse(health.text)
ok(health.status === 200 && healthJ?.data?.mysql === 'UP' && healthJ?.data?.redis === 'UP',
  '公网健康检查 200 且 MySQL/Redis UP', `http=${health.status} elapsedMs=${health.ms}`)

const login = await call('/api/auth/demo-login', {})
const loginJ = JSON.parse(login.text)
const token = loginJ?.data?.accessToken
ok(login.status === 200 && typeof token === 'string' && token.length > 0 && noSecret(login.text),
  '演示身份获取成功且响应无密钥泄露', `http=${login.status} elapsedMs=${login.ms}`)
if (!token) {
  writeFileSync(OUT, lines.join('\n') + '\n')
  process.exit(1)
}

const bp = await call('/api/health/elder/1/latest-blood-pressure', null, token)
const bpJ = JSON.parse(bp.text)
const bpData = bpJ?.data
ok(bp.status === 200 && Number.isInteger(bpData?.systolic) && Number.isInteger(bpData?.diastolic),
  '数据库最新血压读取成功', `systolic=${bpData?.systolic} diastolic=${bpData?.diastolic}`)
const bpPair = `${bpData.systolic} 比 ${bpData.diastolic}`
const latestByType = {}
for (const type of ['HEART_RATE', 'BLOOD_GLUCOSE', 'BLOOD_OXYGEN', 'BODY_TEMPERATURE']) {
  const r = await call(`/api/health/elder/1/latest?recordType=${type}`, null, token)
  latestByType[type] = JSON.parse(r.text)?.data || null
}

async function verifyVoice(label, text, mode, expectEngine, expectedNumber) {
  const r = await call('/api/voice/query', { text, elderUserId: 1, mode }, token)
  const d = JSON.parse(r.text)?.data || {}
  const meta = d.aiMeta || {}
  const intentMeta = meta.intent || {}
  const answerMeta = meta.answer || {}
  ok(r.status === 200 && d.intent === 'LATEST_BLOOD_PRESSURE',
    `${label} · 意图识别成功`, `http=${r.status} intent=${d.intent} engine=${d.engine} elapsedMs=${r.ms}`)
  ok(d.engine === expectEngine, `${label} · 引擎符合预期`, `engine=${d.engine}`)
  ok(typeof d.answer === 'string' && hasNumbers(d.answer, [bpData.systolic, bpData.diastolic]),
    `${label} · 血压数值与数据库一致`, `expected=${expectedNumber} leakChecked=${noSecret(r.text)}`)
  ok(typeof d.disclaimer === 'string' && d.disclaimer.includes('AI 生成说明')
    && d.disclaimer.includes('数值来自数据库真实演示记录'),
    `${label} · 回答带 AI 生成说明`, `disclaimer=${d.disclaimer}`)
  ok(noSecret(r.text), `${label} · 响应无密钥泄露`)
  if (expectEngine === 'deepseek-intent-and-answer') {
    ok(meta.provider === 'DeepSeek' && meta.status === 'ok' && meta.fallback === false,
      `${label} · DeepSeek 真调链路完成`, `provider=${meta.provider} status=${meta.status} fallback=${meta.fallback}`)
    ok(typeof intentMeta.model === 'string' && intentMeta.model.length > 0
      && intentMeta.status === 'ok' && Number.isInteger(intentMeta.elapsedMs),
      `${label} · 意图理解模型与耗时`, `model=${intentMeta.model} status=${intentMeta.status} elapsedMs=${intentMeta.elapsedMs}`)
    ok(typeof answerMeta.model === 'string' && answerMeta.model.length > 0
      && answerMeta.status === 'ok' && Number.isInteger(answerMeta.elapsedMs),
      `${label} · 回答组织模型与耗时`, `model=${answerMeta.model} status=${answerMeta.status} elapsedMs=${answerMeta.elapsedMs}`)
  } else {
    ok(meta.provider === 'rule' && meta.status === 'rule_only',
      `${label} · 规则兜底路径可用`, `provider=${meta.provider} status=${meta.status}`)
  }
  return d
}

lines.push('--- 1. 标准问法、语义口语与显式模式 ---')
await verifyVoice('auto 标准问法', '帮我查一下上次量的血压', 'auto', 'deepseek-intent-and-answer', bpPair)
await verifyVoice('auto 语义口语（不含规则关键词）', '帮我看看最近一次量压的结果', 'auto', 'deepseek-intent-and-answer', bpPair)
await verifyVoice('deepseek 显式模式', '帮我查一下上次量的血压', 'deepseek', 'deepseek-intent-and-answer', bpPair)
lines.push('')
lines.push('--- 2. 规则兜底（mode=rule） ---')
await verifyVoice('rule 强制规则', '帮我查一下上次量的血压', 'rule', 'rule-keywords-prototype', bpPair)
lines.push('')
lines.push('--- 3. 多指标数值均来自数据库事实 ---')
for (const [label, text, type, expect] of [
  ['心率', '最近一次心率是多少', 'HEART_RATE', v => `${v.heartRate}`],
  ['血糖', '最近一次血糖是多少', 'BLOOD_GLUCOSE', v => `${v.glucoseValue}`],
  ['血氧', '最近一次血氧是多少', 'BLOOD_OXYGEN', v => `${v.spo2}`],
  ['体温', '最近一次体温是多少', 'BODY_TEMPERATURE', v => `${v.temperature}`],
]) {
  const db = latestByType[type]
  const r = await call('/api/voice/query', { text, elderUserId: 1, mode: 'auto' }, token)
  const d = JSON.parse(r.text)?.data || {}
  ok(db != null && d.engine === 'deepseek-intent-and-answer' && typeof d.answer === 'string'
    && d.answer.includes(expect(db)),
  `${label} · DeepSeek 回答与数据库同值`, `engine=${d.engine} elapsedMs=${r.ms} leakChecked=${noSecret(r.text)}`)
}
const summary = await call('/api/voice/query',
  { text: '帮我生成健康摘要', elderUserId: 1, mode: 'auto' }, token)
const summaryD = JSON.parse(summary.text)?.data || {}
ok(summaryD.engine === 'deepseek-intent-and-answer'
  && hasNumbers(summaryD.answer || '', [bpData.systolic, bpData.diastolic])
  && summaryD.disclaimer?.includes('AI 生成说明'),
'健康摘要 · DeepSeek 组织且数值与数据库一致', `engine=${summaryD.engine} elapsedMs=${summary.ms}`)
lines.push('')
lines.push(`总计：${passed} PASS / ${failed} FAIL`)
lines.push('脱敏说明：密钥仅从 ~/.eldercare-demo/env (0600) 注入进程环境变量；本证据不包含密钥、令牌、验证码或 Cookie。')
const evidence = lines.join('\n') + '\n'
ok(!/sk-[A-Za-z0-9]{16,}/.test(evidence) && noSecret(evidence), '最终证据文件无密钥形态字符串')
writeFileSync(OUT, evidence)
console.log(evidence)
if (failed > 0) process.exit(1)
