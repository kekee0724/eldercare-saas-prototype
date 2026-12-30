#!/usr/bin/env node
/**
 * 统一登录顺序「先手机号验证码验证 → 再选机构」公网真接口专项证据。
 * 用法：node deploy/verify-login-order.mjs
 * 输出：docs/login-order-evidence-20261231.txt（脱敏，不打印验证码、令牌、Cookie 或手机号）
 */
import { writeFileSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { BASE, REPO, get, postJson } from '../scripts/node/lib/check-core.mjs'

const OUT = resolve(REPO, 'docs/login-order-evidence-20261231.txt')
const PHONE = '13800000001'
const lines = []
let pass = 0, fail = 0
const ok = (cond, label, detail = '') => {
  if (cond) { pass++; lines.push(`[PASS ${pass}] ${label}${detail ? ' | ' + detail : ''}`) }
  else { fail++; lines.push(`[FAIL ${fail}] ${label}${detail ? ' | ' + detail : ''}`) }
}
const json = async r => ({ status: r.status, body: await r.json() })
const bindingWith = (token, query = `?phone=${PHONE}`) =>
  fetch(BASE + '/api/public/phone-binding' + query, {
    headers: token ? { 'X-Phone-Verify-Token': token } : {},
    signal: AbortSignal.timeout(30000),
  }).then(json)

lines.push('统一登录顺序：先手机号验证码验证 → 再选机构 · 公网真接口脱敏证据（2026-12-31）')
lines.push(`Base: ${BASE}`)
lines.push('安全：仅记录状态码、机构、距离与接口字段，不含令牌、验证码、手机号明文或 Cookie。')
lines.push('')

lines.push('--- 1. 未验手机号调机构接口应拒绝，旧顺序不可绕过 ---')
const unverified = await bindingWith(null)
ok(unverified.status === 401, '未验手机号 GET /api/public/phone-binding → 401', `HTTP ${unverified.status}`)
ok(!JSON.stringify(unverified.body).includes('榕安邻里照护站') && !JSON.stringify(unverified.body).includes('梁秀兰'),
  '未验响应不泄露绑定机构或长辈档案')
const forged = await bindingWith('forged-phone-verify-token')
ok(forged.status === 401, '伪造验证凭证调机构接口 → 401', `HTTP ${forged.status}`)
const oldPhoneLogin = await postJson('/api/auth/phone-login', { tenantId: 'T-DEMO-001', phone: PHONE, code: '246810' })
const oldPhoneJ = await oldPhoneLogin.json()
ok(oldPhoneLogin.status === 400 || oldPhoneLogin.status === 401,
  '旧顺序（先选机构再输手机号且未先做手机号验证）phone-login → 拒绝', `HTTP ${oldPhoneLogin.status}`)
const oldElderLogin = await postJson('/api/auth/elder-login', { tenantId: 'T-DEMO-001', phone: PHONE })
ok(oldElderLogin.status === 400, '旧顺序 elder-login 无验证凭证 → 400', `HTTP ${oldElderLogin.status}`)

lines.push('')
lines.push('--- 2. 第 1 步：仅手机号发码 + 验证码身份验证 ---')
const smsRes = await postJson('/api/auth/sms-code', { phone: PHONE })
const smsJ = await smsRes.json()
ok(smsRes.status === 200 && smsJ?.data?.phoneVerifiedStep === 'PHONE_CODE_FIRST'
  && !smsJ?.data?.tenantId && !smsJ?.data?.displayName,
  '发码仅凭手机号，不要求也不暴露机构', `scope=${smsJ?.data?.scope}`)
const code = smsJ?.data?.demoCode
ok(typeof code === 'string' && code.length === 6, '真实发码接口返回 6 位演示验证码（不打印）')
const wrongRes = await postJson('/api/auth/phone-verify', { phone: PHONE, code: '000000' })
ok(wrongRes.status === 400, '错误验证码 → 400 拒绝', `HTTP ${wrongRes.status}`)
const verifyRes = await postJson('/api/auth/phone-verify', { phone: PHONE, code })
const verifyJ = await verifyRes.json()
const verifyToken = verifyJ?.data?.phoneVerifyToken
ok(verifyRes.status === 200 && verifyJ?.data?.verified === true
  && verifyJ?.data?.loginOrder === 'PHONE_CODE_THEN_ORGANISATION' && !!verifyToken,
  '手机号 + 验证码身份验证通过，签发机构选择凭证')
ok(verifyJ?.data?.defaultTenantId === 'T-DEMO-001' && verifyJ?.data?.tenants?.length === 2,
  '验证后立即得到默认最近机构与 2 家已绑定机构',
  `default=${verifyJ?.data?.defaultTenantId}, tenants=${verifyJ?.data?.tenants?.length}`)
const replayRes = await postJson('/api/auth/phone-verify', { phone: PHONE, code })
ok(replayRes.status === 400, '同一验证码重复使用 → 400 拒绝', `HTTP ${replayRes.status}`)

lines.push('')
lines.push('--- 3. 第 2 步：凭凭证选机构，默认最近机构、距离与切换隔离 ---')
const b1 = await bindingWith(verifyToken)
const d1 = b1.body?.data
ok(b1.status === 200 && d1?.verifiedPhone === true && d1?.bound === true,
  '带 X-Phone-Verify-Token 调机构接口 → 200 且标记已验证')
ok(d1?.defaultTenantId === 'T-DEMO-001' && d1?.tenants?.[0]?.tenantId === 'T-DEMO-001'
  && d1?.tenants?.[0]?.lastUsed === true && d1?.tenants?.[0]?.defaultTenant === true,
  '默认机构为最近使用机构 T-DEMO-001 并排在列表首位')
ok(d1?.tenants?.every(t => typeof t.distanceKm === 'number' && (t.selectionHint || '').includes('km')),
  '机构列表逐项显示距离与选择提示', `distances=${d1?.tenants?.map(t => t.distanceKm).join(' / ')} km`)
const crossPhone = await bindingWith(verifyToken, '?phone=13900000000')
ok(crossPhone.status === 403, '已验证手机号与查询手机号不一致 → 403', `HTTP ${crossPhone.status}`)

const login1 = await postJson('/api/auth/elder-login', { phoneVerifyToken: verifyToken })
const e1 = await login1.json()
const t1 = e1?.data?.accessToken
ok(login1.status === 200 && e1?.data?.identity === 'ELDER_SELF' && e1?.data?.elderName === '梁秀兰'
  && e1?.data?.tenantId === 'T-DEMO-001' && e1?.data?.loginOrder === 'PHONE_CODE_THEN_ORGANISATION',
  '老人本人手机号验证后自动绑定默认机构与梁秀兰档案')
const bp1 = await json(await fetch(BASE + '/api/health/elder/999/latest-blood-pressure',
  { headers: { Authorization: 'Bearer ' + t1 } }))
ok(bp1.status === 200 && bp1.body?.data?.systolic === 138 && bp1.body?.data?.diastolic === 86,
  '机构 1 血压基线 138/86 真实可读', `${bp1.body?.data?.systolic}/${bp1.body?.data?.diastolic}`)

const unboundTenant = await postJson('/api/auth/elder-login',
  { phoneVerifyToken: verifyToken, tenantId: 'T-DEMO-003' })
ok(unboundTenant.status === 403, '选未绑定机构 → 403 拒绝', `HTTP ${unboundTenant.status}`)

const sw = await postJson('/api/auth/elder-switch-tenant',
  { tenantId: 'T-DEMO-002', refreshToken: e1?.data?.refreshToken }, t1)
const swJ = await sw.json()
const t2 = swJ?.data?.accessToken
ok(sw.status === 200 && swJ?.data?.tenantId === 'T-DEMO-002' && swJ?.data?.elderUserId === 106,
  '切换到第二家绑定机构 → 身份随机构隔离', `elderUserId=${swJ?.data?.elderUserId}`)
const bp2 = await json(await fetch(BASE + '/api/health/elder/1/latest-blood-pressure',
  { headers: { Authorization: 'Bearer ' + t2 } }))
ok(bp2.status === 200 && bp2.body?.data?.systolic !== 138,
  '切换后健康数据读取第二机构档案，不再返回 138/86', `${bp2.body?.data?.systolic}/${bp2.body?.data?.diastolic}`)
const backLogin = await postJson('/api/auth/elder-login', { phoneVerifyToken: verifyToken, tenantId: 'T-DEMO-001' })
const backJ = await backLogin.json()
const bp3 = await json(await fetch(BASE + '/api/health/elder/999/latest-blood-pressure',
  { headers: { Authorization: 'Bearer ' + backJ?.data?.accessToken } }))
ok(bp3.status === 200 && bp3.body?.data?.systolic === 138 && bp3.body?.data?.diastolic === 86,
  '切回默认机构后主链路血压 138/86 恢复，未污染', `${bp3.body?.data?.systolic}/${bp3.body?.data?.diastolic}`)

lines.push('')
lines.push('--- 4. 全站文案与入口同步新顺序 ---')
const site = (await get('/')).buf.toString('utf8')
const dl = (await get('/download/')).buf.toString('utf8')
const h5Js = readFileSync(resolve(REPO, 'frontend-uniapp/src/pages/tenant/phone.vue'), 'utf8')
ok(site.includes('/app/#/pages/tenant/phone') && site.includes('手机号验证码登录'),
  '官网登录入口指向 /pages/tenant/phone 并标注手机号验证码登录')
ok(!site.includes('选择机构登录') && !site.includes('选机构类型 → 选机构 → 手机号验证码登录')
  && !site.includes('Choose Type → Choose Organisation → Phone Code Sign-in'),
  '官网旧顺序入口与文案清零')
ok(dl.includes('先输入手机号与验证码完成身份验证，再选择机构')
  && dl.includes('All four apps and the web app verify phone number and code first'),
  '下载页中英说明同步先手机号验证再选机构')
ok(h5Js.includes('第 1 步 / 共 2 步：手机号身份验证') && h5Js.includes('第 2 步 / 共 2 步：选择机构')
  && !h5Js.includes('publicPhoneBinding'),
  'H5 登录页实现两步顺序且未调用未验手机号机构查询接口')

lines.push('')
lines.push(`结论：${fail === 0 ? 'PASS' : 'FAIL'} | PASS=${pass} FAIL=${fail}`)
writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
console.log(lines.join('\n'))
if (fail > 0) process.exitCode = 1
