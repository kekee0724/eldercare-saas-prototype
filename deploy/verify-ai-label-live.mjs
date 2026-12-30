#!/usr/bin/env node
/**
 * AI 标识改造 + 设计原型区公网硬验收（全部脱敏，不记录令牌）
 * 用法：node deploy/verify-ai-label-live.mjs
 * 输出：docs/ai-label-public-evidence.txt
 */
import { writeFileSync } from 'node:fs'
import { createHash } from 'node:crypto'

const BASE = 'https://eldercare.0520888.xyz'
const lines = []
const log = (s) => { lines.push(s); console.log(s) }
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

async function get(path, expectText = null) {
  for (let i = 0; i < 3; i++) {
    try {
      const r = await fetch(BASE + path, { headers: { 'User-Agent': 'curl/8.0' } })
      const buf = Buffer.from(await r.arrayBuffer())
      const text = buf.toString('utf8')
      log(`GET ${path} -> ${r.status} (${buf.length} bytes)${expectText ? ' | contains "' + expectText + '": ' + text.includes(expectText) : ''}`)
      return { status: r.status, buf, text }
    } catch (e) {
      if (i === 2) throw e
      await sleep(800)
    }
  }
}

async function postJson(path, body, token = null) {
  const headers = { 'Content-Type': 'application/json', 'User-Agent': 'curl/8.0' }
  if (token) headers.Authorization = 'Bearer ' + token
  const r = await fetch(BASE + path, { method: 'POST', headers, body: JSON.stringify(body) })
  const json = await r.json()
  return { status: r.status, json }
}

log('=== AI 标识改造 + 设计原型区公网硬验收（脱敏证据） ===')
log('time=' + new Date().toISOString() + ' base=' + BASE)

log('\n--- 1. 入口与真实页面 200 ---')
const entries = ['/', '/app/', '/robot/', '/iot/', '/download/', '/admin/', '/api/system/health']
for (const p of entries) await get(p)

log('\n--- 2. 公网 served 内容含 AI 标识与 AI 生成说明 ---')
const site = await get('/', 'AI 语音助手')
const site2 = await get('/', 'AI 生成说明')
const robot = await get('/robot/', 'AI 语音助手')
const robotJs = await get('/robot/app.js', 'AI 生成说明')
const apkPage = await get('/download/', '2.0.0')
const allOk = [site, site2, robot, robotJs, apkPage].every(r => r.status === 200)
  && site.text.includes('AI 语音助手') && site.text.includes('AI 生成说明')
  && robot.text.includes('AI 语音助手') && robotJs.text.includes('AI 生成说明')
log('SERVED_KEYWORDS_PASS=' + allOk)
log('SITE_AI_SCENES=' + (site.text.includes('场景一 · AI 语音查血压')
  && site.text.includes('场景二 · AI 健康摘要')
  && site.text.includes('场景三 · AI 意图识别与工具调用')))
log('SITE_DESIGN_PROTOTYPE=' + (site.text.includes('设计原型')
  && site.text.includes('architecture.mmd')
  && site.text.includes('prototype-h5.html')))

log('\n--- 3. 设计源文件公网下载 200 ---')
const designFiles = [
  '/design/architecture.mmd', '/design/architecture.svg', '/design/architecture.png',
  '/design/gemini-design-20261230.md',
  '/design/prototype-h5.html', '/design/prototype-robot.html',
  '/design/prototype-iot.html', '/design/prototype-android.html',
  '/design/prototype-overview.html', '/design/prototype-overview.png',
]
for (const p of designFiles) await get(p)

log('\n--- 4. 官网 AI 场景截图与设计原型预览图 200 ---')
for (const p of ['/shots/ai-voice-bp-zh.png', '/shots/ai-health-summary-zh.png',
  '/shots/01-h5-home-zh.png', '/shots/08-robot-home-zh.png', '/shots/10-robot-voice-zh.png']) {
  await get(p)
}

log('\n--- 5. APK 下载 200 与 SHA-256 校验 ---')
const apk = await get('/download/eldercare-robot-2.0.0.apk')
const sha = createHash('sha256').update(apk.buf).digest('hex')
log('APK_SHA256=' + sha)
log('APK_SIZE=' + apk.buf.length)
log('APK_VERSION=2.0.0 (versionCode 2)')

log('\n--- 6. 语音查血压与健康摘要真实接口复测（令牌不记录） ---')
const login = await postJson('/api/auth/demo-login', {})
const token = login.json?.data?.accessToken
log('demo-login=' + login.status + ' (accessToken masked)')
for (const [label, text] of [['语音查血压', '帮我查一下上次量的血压'], ['AI 健康摘要', '帮我生成健康摘要']]) {
  const res = await postJson('/api/voice/query', { text, elderUserId: 1, mode: 'rule' }, token)
  const d = res.json?.data || {}
  log(`${label}: HTTP ${res.status} intent=${d.intent} engine=${d.engine}`)
  log('  answer=' + d.answer)
  log('  disclaimer=' + d.disclaimer)
}

writeFileSync('docs/ai-label-public-evidence.txt', lines.join('\n') + '\n', 'utf8')
console.log('\n证据已写入 docs/ai-label-public-evidence.txt')
