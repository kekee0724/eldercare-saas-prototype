#!/usr/bin/env node
/**
 * 老人多机构绑定/切换 + 家属多机构下单与机构隔离 · 公网真接口脱敏验证。
 * 用法：node deploy/verify-multi-tenant-binding.mjs
 * 输出：docs/multi-tenant-binding-evidence-20261231.txt（不打印令牌、验证码、手机号或 Cookie）
 */
import { writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { verifiedPhoneBinding } from '../scripts/node/lib/check-core.mjs'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/multi-tenant-binding-evidence-20261231.txt')
const PHONE = '13800000001'
const TENANT_ONE = 'T-DEMO-001'
const TENANT_TWO = 'T-DEMO-002'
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

async function elderLogin(tenantId) {
  const code = await call('/api/auth/sms-code', { tenantId, phone: PHONE })
  ok(code.status === 200 && code.json?.code === 0 && !!code.json?.data?.demoCode,
    `POST /api/auth/sms-code → 200（${tenantId}，验证码不打印）`)
  const login = await call('/api/auth/elder-login', {
    tenantId, phone: PHONE, code: code.json.data.demoCode,
  })
  return login
}

lines.push('# 老人多机构绑定切换 + 家属多机构下单 · 公网真接口脱敏证据')
lines.push(`Base: ${BASE}`)
lines.push(`时间: ${new Date().toISOString()}`)
lines.push('安全：仅记录机构、姓名、关系、数值与状态码，不含令牌、验证码、手机号或 Cookie。')
lines.push('')

// 1. 先手机号验证码验证，再查询绑定机构（未验手机号调用机构接口应拒绝）
const denied = await call('/api/public/phone-binding?phone=' + PHONE)
ok(denied.status === 401, '未验手机号调机构接口 → 401 拒绝', `HTTP ${denied.status}`)
const verified = await verifiedPhoneBinding(PHONE)
const verifyHeaders = { 'X-Phone-Verify-Token': verified.verifyToken }
const binding0 = await call('/api/public/phone-binding?phone=' + PHONE, null, null, verifyHeaders)
const b0 = binding0.json?.data
ok(binding0.status === 200 && b0?.bound === true && b0?.tenants?.length === 2 && b0?.verifiedPhone === true,
  '手机号验证后查机构 → 两家已绑定机构', `tenants=${b0?.tenants?.length}`)
ok(b0?.tenantId === TENANT_ONE && b0?.tenants?.[0]?.lastUsed === true,
  '默认上次机构为 T-DEMO-001', `default=${b0?.tenantId}`)
ok(b0?.tenants?.[1]?.tenantId === TENANT_TWO && b0?.tenants?.[1]?.elderUserId === 106
  && b0?.tenants?.[1]?.elderName === '梁秀兰',
  '第二家机构为梁秀兰独立档案', `tenant=${b0?.tenants?.[1]?.tenantId}, elderUserId=${b0?.tenants?.[1]?.elderUserId}`)

// 2. 默认机构登录与基线数据
const login1 = await elderLogin(TENANT_ONE)
const d1 = login1.json?.data
const t1 = d1?.accessToken
ok(login1.status === 200 && d1?.role === 'ELDER' && d1?.identity === 'ELDER_SELF'
  && d1?.tenantId === TENANT_ONE && d1?.elderUserId === 1 && d1?.boundTenants?.length === 2,
  'POST /api/auth/elder-login → 默认机构 ELDER_SELF + 机构列表')

const bp1 = await call('/api/health/elder/1/latest-blood-pressure', null, t1)
ok(bp1.status === 200 && bp1.json?.data?.systolic === 138 && bp1.json?.data?.diastolic === 86,
  'T-DEMO-001 梁秀兰最新血压', `${bp1.json?.data?.systolic}/${bp1.json?.data?.diastolic}`)
const contacts1 = await call('/api/family/contacts?elderUserId=999', null, t1)
ok(contacts1.status === 200 && contacts1.json?.data?.elderUserId === 1
  && contacts1.json?.data?.items?.length === 3,
  'T-DEMO-001 亲情通话联系人 3 位（忽略伪造 elderUserId）')
const calls1 = await call('/api/family/calls?elderUserId=999', null, t1)
ok(calls1.status === 200 && calls1.json?.data?.elderUserId === 1
  && calls1.json?.data?.items?.every(x => x.elderUserId === 1),
  'T-DEMO-001 通话记录按机构隔离')

// 3. 切换机构与隔离验证
const sw2 = await call('/api/auth/elder-switch-tenant',
  { tenantId: TENANT_TWO, refreshToken: d1?.refreshToken }, t1)
const d2 = sw2.json?.data
const t2 = d2?.accessToken
ok(sw2.status === 200 && d2?.tenantId === TENANT_TWO && d2?.switchedFrom === TENANT_ONE
  && d2?.elderUserId === 106 && d2?.elderName === '梁秀兰' && d2?.familyName === '梁志远',
  'POST /api/auth/elder-switch-tenant → T-DEMO-002 梁秀兰（106）')

const me2 = await call('/api/auth/me', null, t2)
ok(me2.status === 200 && me2.json?.data?.elderUserId === 106
  && me2.json?.data?.familyName === '梁志远' && me2.json?.data?.boundTenants?.length === 2,
  '切换后 /api/auth/me 身份归属随机构变更')
const bp2 = await call('/api/health/elder/999/latest-blood-pressure', null, t2)
ok(bp2.status === 200 && bp2.json?.data?.elderUserId === 106
  && bp2.json?.data?.systolic === 122 && bp2.json?.data?.diastolic === 76,
  '切换后健康最新血压随机构隔离', `${bp2.json?.data?.systolic}/${bp2.json?.data?.diastolic}`)
const voice2 = await call('/api/voice/query', { text: '帮我查一下上次量的血压', elderUserId: 999 }, t2)
ok(voice2.status === 200 && voice2.json?.data?.answer?.includes('122 比 76'),
  '切换后 AI 语音查绑定长辈血压一致')
const contacts2 = await call('/api/family/contacts?elderUserId=999', null, t2)
ok(contacts2.status === 200 && contacts2.json?.data?.elderUserId === 106
  && contacts2.json?.data?.items?.length === 2,
  '切换后亲情通话联系人 2 位')
const calls2 = await call('/api/family/calls?elderUserId=999', null, t2)
ok(calls2.status === 200 && calls2.json?.data?.elderUserId === 106
  && calls2.json?.data?.total === 1 && calls2.json?.data?.items?.[0]?.familyName === '梁志远',
  '切换后通话记录随机构隔离')
const badHeader = await call('/api/health/records?elderUserId=999', null, t2,
  { 'X-Tenant-Id': TENANT_ONE })
ok(badHeader.status === 403, 'X-Tenant-Id 与 JWT 不一致 → 403')

// 4. 越权切换与切回默认机构
const swUnbound = await call('/api/auth/elder-switch-tenant', { tenantId: 'T-DEMO-003' }, t2)
ok(swUnbound.status === 403, '切换到未绑定机构 → 403')
const swDisabled = await call('/api/auth/elder-switch-tenant', { tenantId: 'T-DEMO-DISABLED' }, t2)
ok(swDisabled.status === 403, '切换到停用机构 → 403')
const swNoAuth = await call('/api/auth/elder-switch-tenant', { tenantId: TENANT_TWO })
ok(swNoAuth.status === 401, '未认证切换机构 → 401')
const swBack = await call('/api/auth/elder-switch-tenant',
  { tenantId: TENANT_ONE, refreshToken: d2?.refreshToken }, t2)
const t3 = swBack.json?.data?.accessToken
ok(swBack.status === 200 && swBack.json?.data?.elderUserId === 1, '切回 T-DEMO-001 → 梁秀兰（1）')
const bp3 = await call('/api/health/elder/999/latest-blood-pressure', null, t3)
ok(bp3.status === 200 && bp3.json?.data?.systolic === 138 && bp3.json?.data?.diastolic === 86,
  '切回后血压基线恢复 138/86')
const binding1 = await call('/api/public/phone-binding?phone=' + PHONE, null, null, verifyHeaders)
ok(binding1.json?.data?.tenantId === TENANT_ONE, '默认上次机构随切换记住 T-DEMO-001')

// 5. 家属多机构下单与订单/任务隔离
const demo = await call('/api/auth/demo-login', {})
const staff1 = demo.json?.data?.accessToken
const code2 = await call('/api/auth/sms-code', { tenantId: TENANT_TWO, phone: '13800000002' })
const login2 = await call('/api/auth/phone-login', {
  tenantId: TENANT_TWO, phone: '13800000002', code: code2.json?.data?.demoCode,
})
const staff2 = login2.json?.data?.accessToken
ok(!!staff1 && !!staff2, '两家机构 STAFF 登录成功（验证码不打印）',
  `demo=${demo.status}/${demo.json?.code}/${demo.json?.message}, sms2=${code2.status}/${code2.json?.code}/${code2.json?.message}, login2=${login2.status}/${login2.json?.code}/${login2.json?.message}`)

const order = await call('/api/orders', {
  familyUserId: 107, elderUserId: 106, tenantId: TENANT_TWO,
  serviceType: '康复按摩', timeSlot: '2026-12-31 16:00-17:00',
  address: '松和院区 1 号楼 101', remark: '多机构下单验收',
}, staff1)
const orderId = order.json?.data?.id
ok(order.status === 200 && order.json?.data?.tenantId === TENANT_TWO
  && order.json?.data?.status === 'PENDING',
  '经 T-DEMO-001 会话为梁秀兰向 T-DEMO-002 下单成功',
  `orderId=${orderId}, tenantId=${order.json?.data?.tenantId}`)

const list2 = await call('/api/orders', null, staff2)
const list1 = await call('/api/orders', null, staff1)
ok(list2.status === 200 && list2.json?.data?.some(x => x.id === orderId),
  '目标机构订单列表可见新订单')
ok(list1.status === 200 && !list1.json?.data?.some(x => x.id === orderId),
  '原机构订单列表不可见跨机构订单')
const crossGet = await call('/api/orders/' + orderId, null, staff1)
ok(crossGet.status === 404, '跨机构按订单编号查询 → 404')
const orderUnbound = await call('/api/orders', {
  familyUserId: 102, elderUserId: 101, tenantId: 'T-DEMO-003',
  serviceType: '康复按摩', timeSlot: '2026-12-31 16:00-17:00', address: '邻悦片区',
}, staff1)
ok(orderUnbound.status === 403, '向未绑定机构下单 → 403')
const orderMismatch = await call('/api/orders', {
  familyUserId: 2, elderUserId: 106, tenantId: TENANT_TWO,
  serviceType: '康复按摩', timeSlot: '2026-12-31 16:00-17:00', address: '松和院区 1 号楼 101',
}, staff1)
ok(orderMismatch.status === 403, '跨机构错配家属编号下单 → 403')
const orderNoAuth = await call('/api/orders', {
  familyUserId: 107, elderUserId: 106, tenantId: TENANT_TWO,
  serviceType: '康复按摩', timeSlot: '2026-12-31 16:00-17:00', address: '松和院区 1 号楼 101',
})
ok(orderNoAuth.status === 401, '未认证下单 → 401')

const tasks2 = await call('/api/care-tasks?caregiverUserId=109', null, staff2)
const tasks1 = await call('/api/care-tasks?caregiverUserId=3', null, staff1)
ok(tasks2.status === 200 && tasks2.json?.data?.some(x => x.id === 201)
  && !tasks2.json?.data?.some(x => x.id === 1 || x.id === 2),
  'T-DEMO-002 护工只见本机构任务')
ok(tasks1.status === 200 && tasks1.json?.data?.some(x => x.id === 1 || x.id === 2)
  && !tasks1.json?.data?.some(x => x.id === 201),
  'T-DEMO-001 护工不见另一机构任务')
const crossAccept = await call('/api/care-tasks/201/accept?caregiverUserId=3', {}, staff1)
ok(crossAccept.status === 404, '跨机构接单 → 404')

lines.push('')
lines.push(`结果: ${passed} PASS / ${failed} FAIL`)
lines.push('注：验收订单保留在 T-DEMO-002 供真接口回查；主链路 T-DEMO-001 梁秀兰血压基线仍为 138/86。')
writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
console.log(lines.join('\n'))
if (failed > 0) process.exit(1)
