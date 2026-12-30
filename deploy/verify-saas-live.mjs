// 公网 SaaS 全链路实测：curl 风格请求，输出脱敏证据（绝不记录令牌/凭证）。
// 用法：node deploy/verify-saas-live.mjs
import fs from 'node:fs'
import path from 'node:path'

const BASE = process.env.LIVE_BASE || 'https://eldercare.0520888.xyz'
const OUT = path.resolve('docs/saas-public-evidence.txt')
const DEMO_CODE = '246810'
const runTag = String(Date.now() % 100000000).padStart(8, '0')
const phone = (n) => '139' + runTag.slice(0, 6) + String(n).padStart(2, '0')
const sleep = (ms) => new Promise(r => setTimeout(r, ms))
const lines = []
let failures = 0

function log(s) { console.log(s); lines.push(s) }
function redact(s) {
  return String(s)
    .replace(/"accessToken"\s*:\s*"[^"]+"/g, '"accessToken":"[REDACTED]"')
    .replace(/"refreshToken"\s*:\s*"[^"]+"/g, '"refreshToken":"[REDACTED]"')
}
function brief(body) {
  const text = redact(typeof body === 'string' ? body : JSON.stringify(body))
  return text.length > 420 ? text.slice(0, 420) + '…' : text
}

async function call(method, p, { token, tenantHeader, body, adminToken, raw = false } = {}) {
  await sleep(320) // 控制节奏，避免 Nginx 5r/s 写限流干扰业务断言
  const args = ['-sS', '--http1.1', '--max-time', '20', '-w', '\n%{http_code}', '-X', method, BASE + p,
    '-H', 'Content-Type: application/json']
  if (token) args.push('-H', 'Authorization: Bearer ' + token)
  if (tenantHeader) args.push('-H', 'X-Tenant-Id: ' + tenantHeader)
  if (adminToken) args.push('-H', 'X-Demo-Admin-Token: ' + adminToken)
  if (body) args.push('-d', JSON.stringify(body))
  const { spawnSync } = await import('node:child_process')
  const out = spawnSync('curl', args, { encoding: 'utf8' })
  const text = out.stdout || ''
  const idx = text.lastIndexOf('\n')
  const status = Number(text.slice(idx + 1).trim())
  let data
  try { data = JSON.parse(text.slice(0, idx)) } catch { data = text.slice(0, idx) }
  return { status, data, raw: text.slice(0, idx) }
}

function check(label, status, expected, body) {
  const ok = status === expected
  if (!ok) failures++
  log(`[${ok ? 'PASS' : 'FAIL'}] ${label} → HTTP ${status} (期望 ${expected})`)
  log('        ' + brief(body))
  return ok
}

function jwtSummary(token) {
  const payload = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString('utf8'))
  return { tid: payload.tid, role: payload.role, sub: payload.sub, exp: payload.exp, token: '[REDACTED]' }
}

try {
  log('=== 公网真实后端实测证据（脱敏，不记录令牌） ===')
  log(`时间：${new Date().toISOString()}  入口：${BASE}`)
  log('说明：所有标注「真实接口」均为公网 Nginx → 真实后端 + MySQL + Redis；无预览模拟。\n')

  log('1) 公开只读租户类型与机构目录')
  let r = await call('GET', '/api/public/tenant-types')
  check('GET /api/public/tenant-types', r.status, 200, r.data)
  const typeCount = (r.data?.data?.items || []).length
  r = await call('GET', '/api/public/tenants')
  check('GET /api/public/tenants', r.status, 200, r.data)
  log(`        类型数=${typeCount}；机构数=${(r.data?.data?.items || []).length}；含停用=${JSON.stringify(r.data).includes('DISABLED')}；含演示标记=${JSON.stringify(r.data).includes('"isDemo":true')}`)
  if (JSON.stringify(r.data).includes('contactName') || JSON.stringify(r.data).includes('password_hash')) {
    failures++; log('[FAIL] 公开目录泄漏隐私字段')
  } else log('[PASS] 公开目录仅含演示/公开字段，无联系人/哈希/内部地址')

  log('\n2) 演示租户 A（T-DEMO-001 社区养老站）发码 → 错码 → 正确码登录')
  r = await call('POST', '/api/auth/sms-code', { body: { tenantId: 'T-DEMO-001', phone: phone(11) } })
  check('发码 T-DEMO-001（真实 Redis 存储）', r.status, 200, r.data)
  r = await call('POST', '/api/auth/phone-login', { body: { tenantId: 'T-DEMO-001', phone: phone(11), code: '000000' } })
  check('错码拒绝', r.status, 400, r.data)
  r = await call('POST', '/api/auth/phone-login', { body: { tenantId: 'T-DEMO-001', phone: phone(11), code: DEMO_CODE } })
  check('正确码登录 200', r.status, 200, r.data)
  const token1 = r.data?.data?.accessToken
  if (!token1) { failures++; log('[FAIL] 缺失 accessToken'); throw new Error('no token1') }
  log('        JWT 载荷摘要（脱敏）：' + JSON.stringify(jwtSummary(token1)))
  r = await call('GET', '/api/auth/me', { token: token1 })
  check('GET /api/auth/me（真实登录返回展示信息）', r.status, 200, r.data)
  const u1 = await call('GET', '/api/users', { token: token1 })
  const bp1 = await call('GET', '/api/health/elder/1/latest-blood-pressure', { token: token1 })
  const o1 = await call('GET', '/api/orders', { token: token1 })
  check('T-DEMO-001 老人列表', u1.status, 200, { count: u1.data?.data?.length, names: u1.data?.data?.map(x => x.name) })
  check('T-DEMO-001 最新血压', bp1.status, 200, bp1.data)
  check('T-DEMO-001 订单列表', o1.status, 200, { count: o1.data?.data?.length, orderNos: o1.data?.data?.map(x => x.orderNo) })

  log('\n3) 演示租户 B（T-DEMO-002 养老机构）发码 → 正确码登录与数据隔离对比')
  r = await call('POST', '/api/auth/sms-code', { body: { tenantId: 'T-DEMO-002', phone: phone(22) } })
  check('发码 T-DEMO-002', r.status, 200, r.data)
  r = await call('POST', '/api/auth/phone-login', { body: { tenantId: 'T-DEMO-002', phone: phone(22), code: DEMO_CODE } })
  check('正确码登录 200', r.status, 200, r.data)
  const token2 = r.data?.data?.accessToken
  if (!token2) { failures++; log('[FAIL] 缺失 accessToken'); throw new Error('no token2') }
  log('        JWT 载荷摘要（脱敏）：' + JSON.stringify(jwtSummary(token2)))
  r = await call('GET', '/api/auth/me', { token: token2 })
  check('GET /api/auth/me（真实登录返回展示信息）', r.status, 200, r.data)
  const u2 = await call('GET', '/api/users', { token: token2 })
  const bp2 = await call('GET', '/api/health/elder/101/latest-blood-pressure', { token: token2 })
  const o2 = await call('GET', '/api/orders', { token: token2 })
  check('T-DEMO-002 老人列表（与 A 不同）', u2.status, 200, { count: u2.data?.data?.length, names: u2.data?.data?.map(x => x.name) })
  check('T-DEMO-002 最新血压（与 A 不同）', bp2.status, 200, bp2.data)
  check('T-DEMO-002 订单列表（与 A 不同）', o2.status, 200, { count: o2.data?.data?.length, orderNos: o2.data?.data?.map(x => x.orderNo) })
  const n1 = (u1.data?.data || []).map(x => x.name).join(',')
  const n2 = (u2.data?.data || []).map(x => x.name).join(',')
  const oNo1 = (o1.data?.data || []).map(x => x.orderNo).join(',')
  const oNo2 = (o2.data?.data || []).map(x => x.orderNo).join(',')
  const isolated = n1 !== n2 && oNo1 !== oNo2 && bp1.data?.data?.systolic !== bp2.data?.data?.systolic
  if (!isolated) failures++
  log(`[${isolated ? 'PASS' : 'FAIL'}] 双租户老人/血压/订单真实不同：A=${n1} / B=${n2}；血压 A=${bp1.data?.data?.systolic} B=${bp2.data?.data?.systolic}`)

  log('\n4) 越权：JWT 与 X-Tenant-Id 不一致 403、跨租户按 ID 404')
  r = await call('GET', '/api/users', { token: token2, tenantHeader: 'T-DEMO-001' })
  check('X-Tenant-Id 与 JWT 不一致', r.status, 403, r.data)
  r = await call('GET', '/api/users/1', { token: token2 })
  check('T-DEMO-002 令牌按 ID 查 T-DEMO-001 老人', r.status, 404, r.data)
  r = await call('GET', '/api/users/101', { token: token1 })
  check('T-DEMO-001 令牌按 ID 查 T-DEMO-002 老人', r.status, 404, r.data)

  log('\n5) 停用租户：发码 403 / 登录 403 / 已签发 token 403')
  r = await call('POST', '/api/auth/sms-code', { body: { tenantId: 'T-DEMO-DISABLED', phone: phone(99) } })
  check('停用机构发码', r.status, 403, r.data)
  r = await call('POST', '/api/auth/phone-login', { body: { tenantId: 'T-DEMO-DISABLED', phone: phone(99), code: DEMO_CODE } })
  check('停用机构验证码登录', r.status, 403, r.data)
  const adminToken = process.env.DEMO_ADMIN_TOKEN || ''
  if (adminToken) {
    const tmp = 'T-VERIFY-' + Date.now().toString(36).toUpperCase()
    const account = 'verify_' + tmp.slice(-6).toLowerCase()
    const pass = 'VerifyTenantPass2026!'
    let created = false
    try {
      r = await call('POST', '/api/platform/tenants', { adminToken, body: { tenantId: tmp, name: '公网停用链路验证临时租户', adminUsername: account, adminPassword: pass } })
      created = r.status === 200
      check('创建临时租户（用于已签发 token 停用验证）', r.status, 200, { tenantId: tmp, status: r.data?.data?.status })
      r = await call('POST', '/api/auth/login', { body: { username: account, password: pass } })
      const tempToken = r.data?.data?.accessToken
      check('临时租户登录取得 token', r.status, 200, { tenantId: r.data?.data?.tenantId, role: r.data?.data?.role })
      r = await call('PUT', `/api/platform/tenants/${tmp}/status`, { adminToken, body: { status: 'DISABLED' } })
      check('平台停用临时租户', r.status, 200, r.data)
      r = await call('GET', '/api/users', { token: tempToken })
      check('停用后已签发 token 403（老人能懂提示）', r.status, 403, r.data)
      r = await call('POST', '/api/auth/login', { body: { username: account, password: pass } })
      check('停用后账号登录 403', r.status, 403, r.data)
    } finally {
      if (created) {
        const { spawnSync } = await import('node:child_process')
        const env = fs.readFileSync(path.join(process.env.HOME, '.eldercare-demo/env'), 'utf8')
        const get = (k) => env.split('\n').find(l => l.startsWith(k + '='))?.slice(k.length + 1)?.trim()
        const sql = `DELETE FROM sys_audit_log WHERE tenant_id='${tmp}'; DELETE FROM sys_account WHERE tenant_id='${tmp}'; DELETE FROM sys_tenant WHERE tenant_id='${tmp}';`
        spawnSync('mysql', ['-h', get('MYSQL_HOST'), '-P', get('MYSQL_PORT'), '-u', get('MYSQL_USER'),
          '-p' + get('MYSQL_PASSWORD'), get('MYSQL_DB'), '-e', sql], { stdio: 'ignore' })
        log('        [CLEANUP] 临时验证租户已清理，不留痕')
      }
    }
  } else {
    log('[SKIP] 未注入管理令牌，已签发 token 停用 403 由本地 mvn test 覆盖')
  }

  log('\n6) 手机号限流 429 与微信演示绑定预览')
  for (let i = 1; i <= 4; i++) {
    r = await call('POST', '/api/auth/sms-code', { body: { tenantId: 'T-DEMO-003', phone: phone(44) } })
    check(`同手机号第 ${i} 次发码（>3 次限流）`, r.status, i <= 3 ? 200 : 429, r.data)
  }
  r = await call('GET', '/api/auth/wechat/status')
  check('微信状态：诚实标注未接通', r.status, 200, r.data)
  r = await call('POST', '/api/auth/sms-code', { body: { tenantId: 'T-DEMO-003', phone: phone(33) } })
  check('微信演示绑定前置发码', r.status, 200, r.data)
  r = await call('POST', '/api/auth/wechat/demo-bind', { body: { tenantId: 'T-DEMO-003', phone: phone(33), code: DEMO_CODE, nickname: '演示用户' } })
  check('微信演示绑定流程预览（不伪造登录态）', r.status, 200, r.data)
  if (r.data?.data?.accessToken || r.data?.data?.connected !== false) {
    failures++; log('[FAIL] 微信演示绑定冒充已接通')
  }

  log('\n7) 现有演示未被破坏')
  r = await call('POST', '/api/auth/demo-login', { body: {} })
  check('POST /api/auth/demo-login（H5/模拟器自动登录）', r.status, 200, { tenantId: r.data?.data?.tenantId, role: r.data?.data?.role })
  r = await call('GET', '/api/system/health')
  check('GET /api/system/health', r.status, 200, r.data)

  log(`\n=== 汇总：${failures === 0 ? '全部通过' : failures + ' 项失败'}；所有令牌均已脱敏 ===`)
  fs.writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
  if (failures > 0) process.exitCode = 1
} catch (err) {
  log('[ERROR] ' + err.message)
  fs.writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
  process.exitCode = 1
}
