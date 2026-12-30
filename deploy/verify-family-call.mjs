#!/usr/bin/env node
/**
 * 安伴亲情通话「多位家属列表 + 防误触确认 + 通话记录落库」公网真接口脱敏验证。
 * 用法：node deploy/verify-family-call.mjs
 * 输出：docs/family-call-evidence-20261231.txt（不打印令牌、验证码与联系方式）
 */
import { existsSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/family-call-evidence-20261231.txt')
const PHONE = '13800000001'
const TENANT = 'T-DEMO-001'
const lines = []
let passed = 0
let failed = 0

const sleep = ms => new Promise(r => setTimeout(r, ms))
function ok(condition, label, detail = '') {
  if (condition) passed++; else failed++
  lines.push(`[${condition ? 'PASS' : 'FAIL'}] ${label}${detail ? ' | ' + detail : ''}`)
}

async function call(path, body, token, extraHeaders = {}) {
  for (let i = 0; i < 5; i++) {
    const r = await fetch(BASE + path, {
      method: body ? 'POST' : 'GET',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        ...(token ? { Authorization: 'Bearer ' + token } : {}),
        ...extraHeaders,
      },
      body: body ? JSON.stringify(body) : undefined,
    })
    const text = await r.text()
    let json = null
    try { json = JSON.parse(text) } catch {}
    if (r.status === 429) { await sleep(2500); continue }
    return { status: r.status, json, text }
  }
  throw new Error('公网限流未恢复: ' + path)
}

lines.push('# 安伴亲情通话多位家属 · 公网真接口脱敏证据')
lines.push(`Base: ${BASE}`)
lines.push(`时间: ${new Date().toISOString()}`)
lines.push('安全：仅记录姓名、关系、演示胶囊与记录状态，不含令牌、验证码、手机号或 Cookie。')
lines.push('')

const codeRes = await call('/api/auth/sms-code', { tenantId: TENANT, phone: PHONE })
ok(codeRes.status === 200 && codeRes.json?.code === 0 && !!codeRes.json?.data?.demoCode,
  'POST /api/auth/sms-code → 200（演示验证码不打印）')
const loginRes = await call('/api/auth/elder-login', {
  tenantId: TENANT, phone: PHONE, code: codeRes.json.data.demoCode,
})
ok(loginRes.status === 200 && loginRes.json?.data?.identity === 'ELDER_SELF'
  && loginRes.json?.data?.elderUserId === 1 && loginRes.json?.data?.elderName === '梁秀兰',
  'POST /api/auth/elder-login → 老人本人身份绑定梁秀兰',
  `role=${loginRes.json?.data?.role} elderName=${loginRes.json?.data?.elderName}`)
const token = loginRes.json.data.accessToken
lines.push('')

const contactsRes = await call('/api/family/contacts?elderUserId=999', null, token)
const contacts = contactsRes.json?.data
ok(contactsRes.status === 200 && contacts?.elderUserId === 1 && contacts?.elderName === '梁秀兰',
  'GET /api/family/contacts 强制绑定梁秀兰（忽略客户端 elderUserId=999）',
  `elderUserId=${contacts?.elderUserId}`)
ok(Array.isArray(contacts?.items) && contacts.items.length >= 3,
  '家属联系人不少于 3 位', `count=${contacts?.items?.length}`)
const expected = [
  ['梁志远', '儿子'], ['梁秀英', '女儿'], ['梁晓梅', '孙女'],
]
for (const [name, relation] of expected) {
  const item = contacts?.items?.find(x => x.name === name)
  ok(!!item && item.relation === relation && item.demoTag === '演示',
    `联系人 ${name} · 姓名+关系+演示胶囊`,
    item ? `relation=${item.relation} demoTag=${item.demoTag}` : 'missing')
}
ok(!/1[3-9]\d{9}/.test(contactsRes.text), '联系人接口不含真实手机号与 11 位号码')
ok(contacts?.rtcConnected === false && contacts?.publicFieldsOnly === true
  && String(contacts?.notice || '').includes('RTC 未接通'),
  '诚实标注演示入口占位、RTC 未接通、仅公开字段')
lines.push('')

const first = contacts.items[0]
const placeRes = await call('/api/family/calls', { elderUserId: 1, contactId: first.id }, token)
const placed = placeRes.json?.data
ok(placeRes.status === 200 && placed?.connected === false && placed?.rtcConnected === false,
  'POST /api/family/calls 防误触确认后不拨通真实电话',
  `connected=${placed?.connected} rtcConnected=${placed?.rtcConnected}`)
ok(placed?.record?.familyName === '梁志远' && placed?.record?.relation === '儿子'
  && placed?.record?.status === 'DEMO_PLACEHOLDER' && placed?.record?.id > 0,
  '演示通话记录落库（DEMO_PLACEHOLDER）', `recordId=${placed?.record?.id}`)
const callsRes = await call('/api/family/calls?elderUserId=999&limit=10', null, token)
const calls = callsRes.json?.data
ok(callsRes.status === 200 && calls?.items?.some(r => r.id === placed?.record?.id),
  'GET /api/family/calls 可查询已落库通话记录',
  `total=${calls?.total} latestId=${calls?.items?.[0]?.id}`)
lines.push('')

// 异常分支：跨老人联系人 404、跨租户 403、未认证 401、非法参数 400
const staffRes = await call('/api/auth/demo-login', {})
const staffToken = staffRes.json?.data?.accessToken
ok(staffRes.status === 200 && !!staffToken, 'POST /api/auth/demo-login → 200（用于跨老人归属校验）')
const crossElder = await call('/api/family/calls', { elderUserId: 4, contactId: first.id }, staffToken)
ok(crossElder.status === 404, '跨老人联系人拒绝 404（elderUserId=4 使用梁秀兰联系人）', `status=${crossElder.status}`)
const crossTenant = await call('/api/family/contacts?elderUserId=1', null, token, { 'X-Tenant-Id': 'T-DEMO-002' })
ok(crossTenant.status === 403, '跨租户越权拒绝 403', `status=${crossTenant.status}`)
const anonymous = await call('/api/family/calls', { elderUserId: 1, contactId: first.id })
ok(anonymous.status === 401, '未认证拒绝 401', `status=${anonymous.status}`)
const badBody = await call('/api/family/calls', { elderUserId: 1, contactId: -1 }, token)
ok(badBody.status === 400, '非法联系人编号拒绝 400', `status=${badBody.status}`)
lines.push('')

for (const name of [
  'family-call-list-zh.png', 'family-call-list-en.png',
  'family-call-confirm-zh.png', 'family-call-confirm-en.png',
]) {
  ok(existsSync(resolve('docs/screenshots/i18n', name)), `截图存在 ${name}`)
}
lines.push('')
lines.push(`总计：${passed} PASS / ${failed} FAIL`)
lines.push('诚实边界：亲情通话为演示入口占位，RTC 未接通；通话记录仅用于演示落库与查询，不是真实通话详单。')
writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
console.log(lines.join('\n'))
if (failed > 0) process.exit(1)
