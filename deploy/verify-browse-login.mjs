#!/usr/bin/env node
/**
 * 「先浏览后登录」公网真接口验收（只读检查 + 演示手机号登录回读，不打印令牌/验证码/手机号）。
 * 用法：node deploy/verify-browse-login.mjs
 * 输出：docs/browse-login-evidence-20261231.txt
 */
import { writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { CURRENT_APPS } from '../scripts/node/lib/check-core.mjs'

const BASE = 'https://eldercare.0520888.xyz'
const PHONE = '13800000001'
const LINES = ['# 先浏览后登录公网真接口验收', '']
let PASS = 0
let FAIL = 0

function check(ok, name, detail = '') {
  if (ok) { PASS += 1; LINES.push(`[PASS] ${name}` + (detail ? ` | ${detail}` : '')) }
  else { FAIL += 1; LINES.push(`[FAIL] ${name}` + (detail ? ` | ${detail}` : '')) }
}

const sleep = ms => new Promise(r => setTimeout(r, ms))
async function req(path, { method = 'GET', body, token, tenant } = {}) {
  for (let i = 0; i < 5; i++) {
    const r = await fetch(BASE + path, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: 'Bearer ' + token } : {}),
        ...(tenant ? { 'X-Tenant-Id': tenant } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    })
    if (r.status === 429) { await sleep(2500); continue }
    const text = await r.text()
    let json = null
    try { json = JSON.parse(text) } catch { /* html */ }
    return { status: r.status, json, text }
  }
  throw new Error('公网限流未恢复: ' + path)
}

LINES.push('--- 1. 未登录公开浏览接口可用 ---', '')
for (const p of [
  '/api/public/tenant-types',
  '/api/public/tenants',
  '/api/app-versions/anban/latest',
  '/api/app-versions/health/latest',
  '/api/app-versions/service/latest',
  '/api/app-versions/admin/latest',
  '/api/system/ping',
]) {
  const r = await req(p)
  check(r.status === 200 && r.json?.code === 0, `公开接口 ${p}`, `HTTP ${r.status}`)
}
for (const p of ['/app/', '/download/', '/']) {
  const r = await req(p)
  check(r.status === 200 && r.text.length > 500, `公开页面 ${p}`, `HTTP ${r.status}`)
}

LINES.push('', '--- 2. 未登录关键功能接口拒绝（不露个人数据） ---', '')
const PROTECTED = [
  ['/api/health/elder/1/latest-blood-pressure', 'GET'],
  ['/api/orders', 'GET'],
  ['/api/family/contacts?elderUserId=1', 'GET'],
  ['/api/voice/query', 'POST'],
  ['/api/iot/readings', 'POST'],
  ['/api/appointments', 'GET'],
]
for (const [p, method] of PROTECTED) {
  const r = await req(p, { method, body: method === 'POST' ? {} : undefined })
  check(r.status === 401, `未登录拒绝 ${method} ${p}`, `HTTP ${r.status}`)
}

LINES.push('', '--- 3. 登录后直达原功能与数据归属 ---', '')
const bind = await req('/api/public/phone-binding?phone=' + PHONE)
check(bind.status === 200 && bind.json?.code === 0 && bind.json.data?.bound === true,
  '公开绑定查询返回已绑定机构', `机构数=${bind.json?.data?.tenants?.length ?? 0}`)
const tenantId = bind.json?.data?.tenants?.[0]?.tenantId || 'T-DEMO-001'
const code = await req('/api/auth/sms-code', { method: 'POST', body: { tenantId, phone: PHONE } })
check(code.status === 200 && code.json?.code === 0 && !!code.json?.data?.demoCode, '真实发码接口返回演示验证码')
const login = await req('/api/auth/elder-login', {
  method: 'POST',
  body: { tenantId, phone: PHONE, code: code.json?.data?.demoCode },
})
const token = login.json?.data?.accessToken
check(login.status === 200 && !!token, '手机号登录成功并签发租户令牌')
if (token) {
  const bp = await req('/api/health/elder/1/latest-blood-pressure', { token, tenant: tenantId })
  check(bp.status === 200 && bp.json?.code === 0 && bp.json.data?.systolic === 138 && bp.json.data?.diastolic === 86,
    '登录后直达健康记录（主链路 138/86 未污染）', `${bp.json?.data?.systolic}/${bp.json?.data?.diastolic}`)
  const contacts = await req('/api/family/contacts?elderUserId=1', { token, tenant: tenantId })
  check(contacts.status === 200 && (contacts.json?.data?.items?.length ?? 0) >= 3,
    '登录后直达亲情通话家属列表', `${contacts.json?.data?.items?.length ?? 0} 位`)
  const voice = await req('/api/voice/query', {
    method: 'POST', token, tenant: tenantId,
    body: { text: '帮我查一下上次量的血压', elderUserId: 1 },
  })
  check(voice.status === 200 && voice.json?.code === 0 && !!voice.json?.data?.answer,
    '登录后直达语音查数据')
}

LINES.push('', '--- 4. 四 App 版本清单与下载页同步 ---', '')
const CURRENT = CURRENT_APPS
const dl = await req('/download/')
for (const [appKey, version] of Object.entries(CURRENT)) {
  const r = await req(`/api/app-versions/${appKey}/latest`)
  const data = r.json?.data
  check(data?.latestVersion === version && !!data?.sha256 && !!data?.downloadUrl,
    `${appKey} 最新版本接口`, `${data?.versionName ?? '-'}`)
  check(dl.text.includes(data?.downloadUrl) && dl.text.includes(data?.sha256),
    `${appKey} 下载页版本与 SHA 一致`)
  const apk = await fetch(BASE + data.downloadUrl, { method: 'HEAD' })
  check(apk.status === 200 && Number(apk.headers.get('content-length') || 0) > 100000,
    `${appKey} 安装包可下载`, `HTTP ${apk.status}`)
}

LINES.push('', '--- 5. H5 公开浏览产物核查 ---', '')
const h5 = await req('/app/')
const assets = [...h5.text.matchAll(/src="([^"]+\.js)"/g)].map(m => m[1])
let browsed = false
for (const asset of assets.slice(0, 8)) {
  const p = asset.startsWith('http') ? asset.replace(BASE, '')
    : asset.startsWith('/app/') ? asset
      : '/app/' + asset.replace(/^\.?\//, '')
  const js = await req(p)
  if (js.text.includes('先浏览') && js.text.includes('登录后继续使用')) browsed = true
}
check(browsed, 'H5 构建产物包含先浏览与登录提示文案')
check(!h5.text.includes('138') && !h5.text.includes('梁秀兰'), 'H5 未登录入口 HTML 不露个人数据')

LINES.push('', `汇总: ${FAIL === 0 ? 'PASS' : 'FAIL'}（${PASS} PASS / ${FAIL} FAIL）`, '')
const out = resolve('docs/browse-login-evidence-20261231.txt')
writeFileSync(out, LINES.join('\n'), 'utf8')
console.log(LINES.join('\n'))
process.exit(FAIL ? 1 : 0)
