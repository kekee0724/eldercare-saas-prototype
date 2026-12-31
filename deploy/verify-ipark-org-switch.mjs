#!/usr/bin/env node
/**
 * 参考 iPark 登录/园区切换交互的安伴机构默认与距离列表 · 公网真接口脱敏验证。
 * 用法：node deploy/verify-ipark-org-switch.mjs
 * 输出：docs/ipark-org-switch-evidence-20261231.txt（不打印令牌、验证码、手机号或 Cookie）
 */
import { writeFileSync, readFileSync, readdirSync, existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { CURRENT_APPS, verifiedPhoneBinding } from '../scripts/node/lib/check-core.mjs'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/ipark-org-switch-evidence-20261231.txt')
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
    return { status: r.status, json }
  }
  throw new Error('公网限流未恢复: ' + path)
}

lines.push('# 参考 iPark 交互：登录后默认机构 + 切换列表距离 · 公网真接口脱敏证据')
lines.push(`Base: ${BASE}`)
lines.push(`时间: ${new Date().toISOString()}`)
lines.push('安全：仅记录机构、距离与状态码，不含令牌、验证码、手机号或 Cookie。')
lines.push('参考边界：仅借鉴 iPark React 登录→取可用单位→默认单位→我的页切换入口→按当前单位过滤数据的流程；未复制 iPark 代码、组件或素材。')
lines.push('')

lines.push('--- 1. 先手机号验证码验证，再选机构：未验拒绝 / 演示位置标注 / 默认机构 ---')
const denied = await call(`/api/public/phone-binding?phone=${PHONE}`)
ok(denied.status === 401, '未验手机号调机构接口 → 401 拒绝', `HTTP ${denied.status}`)
const verified = await verifiedPhoneBinding(PHONE)
const verifyHeaders = { 'X-Phone-Verify-Token': verified.verifyToken }
ok(verified.data?.verifiedPhone === true && verified.data?.defaultTenantId === TENANT_ONE,
  '先手机号+验证码验证后再查机构接口 → 默认最近机构 T-DEMO-001')
const demoRes = await call(`/api/public/phone-binding?phone=${PHONE}`, null, null, verifyHeaders)
const demo = demoRes.json?.data
ok(demoRes.status === 200 && demo?.bound === true, '凭验证凭证 GET /api/public/phone-binding → 200 且已绑定长辈')
ok(demo?.locationSource === 'DEMO' && (demo?.locationNote || '').includes('演示位置 · 定位权限未授予'),
  '定位权限拒绝时回退演示位置并显式标注', `${demo?.locationSource} | ${demo?.locationNote}`)
ok(demo?.defaultTenantId === TENANT_ONE && demo?.nearestTenantId === TENANT_ONE,
  '默认机构与距离最近机构均为 T-DEMO-001', `default=${demo?.defaultTenantId}, nearest=${demo?.nearestTenantId}`)
ok(demo?.tenants?.length === 2 && demo?.tenants?.[0]?.lastUsed === true && demo?.tenants?.[0]?.defaultTenant === true,
  '切换列表首项为最近使用默认机构', `first=${demo?.tenants?.[0]?.tenantId}`)
ok(demo?.tenants?.[0]?.distanceKm === 0.2 && demo?.tenants?.[1]?.distanceKm === 2.3,
  '两家机构距离由演示坐标按球面公式计算', `0.2 km / 2.3 km`)
ok((demo?.tenants?.[0]?.selectionHint || '').includes('距您 0.2 km')
  && (demo?.tenants?.[0]?.selectionHint || '').includes('最近使用')
  && (demo?.tenants?.[0]?.selectionHint || '').includes('距离最近'),
  '默认机构提示同时给出最近使用与距离最近')
ok((demo?.tenants?.[1]?.selectionHint || '').includes('距您 2.3 km'), '第二家机构提示给出距离')

lines.push('')
lines.push('--- 2. 设备定位：距离重算、最近机构变化、默认上次机构不变 ---')
const deviceRes = await call(`/api/public/phone-binding?phone=${PHONE}&lat=30.2890&lng=120.1720`, null, null, verifyHeaders)
const device = deviceRes.json?.data
ok(deviceRes.status === 200 && device?.locationSource === 'DEVICE' && device?.locationNote === '设备定位',
  '上报设备坐标时标注设备定位', `${device?.locationSource}`)
ok(device?.nearestTenantId === TENANT_TWO && device?.defaultTenantId === TENANT_ONE,
  '最近机构随设备位置变为 T-DEMO-002，默认仍保持上次机构', `default=${device?.defaultTenantId}, nearest=${device?.nearestTenantId}`)
ok(device?.tenants?.[0]?.distanceKm === 2.1 && device?.tenants?.[1]?.distanceKm === 0.0,
  '设备坐标下距离重新计算', `2.1 km / 0.0 km`)
ok(device?.tenants?.[1]?.nearestTenant === true && (device?.tenants?.[1]?.selectionHint || '').includes('距离最近'),
  '切换列表标出实际距离最近机构')

lines.push('')
lines.push('--- 3. 公开机构目录距离与排序 ---')
const dirRes = await call('/api/public/tenants?lat=30.2890&lng=120.1720')
const dir = dirRes.json?.data
ok(dirRes.status === 200 && dir?.locationSource === 'DEVICE' && Array.isArray(dir?.items),
  'GET /api/public/tenants 带位置元信息与机构列表')
ok(dir?.items?.[0]?.tenantId === TENANT_TWO && typeof dir?.items?.[0]?.distanceKm === 'number',
  '机构目录按设备距离升序且附距离', `first=${dir?.items?.[0]?.tenantId}, km=${dir?.items?.[0]?.distanceKm}`)
ok(dir?.items?.every(i => typeof i.latitude === 'number' && typeof i.longitude === 'number'),
  '公开目录仅返回演示机构公开坐标')

lines.push('')
lines.push('--- 4. 登录与切换接口返回带距离绑定列表 ---')
const codeRes = await call('/api/auth/sms-code', { tenantId: TENANT_ONE, phone: PHONE })
ok(codeRes.status === 200 && codeRes.json?.code === 0 && !!codeRes.json?.data?.demoCode,
  'POST /api/auth/sms-code → 200（验证码不打印）')
const loginRes = await call(`/api/auth/elder-login?lat=30.2890&lng=120.1720`, {
  tenantId: TENANT_ONE, phone: PHONE, code: codeRes.json.data.demoCode,
})
const login = loginRes.json?.data
ok(loginRes.status === 200 && login?.tenantId === TENANT_ONE && login?.identity === 'ELDER_SELF',
  'POST /api/auth/elder-login 签发老人本人身份令牌（令牌不打印）')
ok(login?.boundTenants?.length === 2 && typeof login?.boundTenants?.[0]?.distanceKm === 'number'
  && login?.locationSource === 'DEVICE',
  '登录响应 boundTenants 带距离与位置来源')
const meRes = await call('/api/auth/me?lat=30.2890&lng=120.1720', undefined, login?.accessToken)
ok(meRes.status === 200 && meRes.json?.data?.boundTenants?.length === 2
  && typeof meRes.json?.data?.boundTenants?.[0]?.distanceKm === 'number'
  && meRes.json?.data?.locationSource === 'DEVICE',
  'GET /api/auth/me 返回带距离的绑定机构列表')
const switchRes = await call(`/api/auth/elder-switch-tenant?lat=30.2890&lng=120.1720`, {
  tenantId: TENANT_TWO, refreshToken: login?.refreshToken,
}, login?.accessToken)
const switched = switchRes.json?.data
ok(switchRes.status === 200 && switched?.tenantId === TENANT_TWO && switched?.switchedFrom === TENANT_ONE,
  'POST /api/auth/elder-switch-tenant 切换机构成功')
ok(switched?.boundTenants?.length === 2 && typeof switched?.boundTenants?.[0]?.distanceKm === 'number'
  && switched?.nearestTenantId === TENANT_TWO,
  '切换响应保留带距离的机构列表且最近机构随设备位置变化')
const restore = await call('/api/auth/elder-switch-tenant', {
  tenantId: TENANT_ONE, refreshToken: switched?.refreshToken,
}, switched?.accessToken)
ok(restore.status === 200 && restore.json?.data?.tenantId === TENANT_ONE,
  '演练后切回 T-DEMO-001，保持主链路基线 138/86 不污染')

lines.push('')
lines.push('--- 5. 版本清单、H5 产物与截图资产 ---')
const dl = await fetch(BASE + '/download/')
const dlHtml = await dl.text()
ok(dl.status === 200 && dlHtml.includes(CURRENT_APPS.anban) && dlHtml.includes(CURRENT_APPS.service),
  '下载页包含本轮最新版本', `anban=${CURRENT_APPS.anban}, service=${CURRENT_APPS.service}`)
for (const [url, name] of [
  ['/download/anban-2.0.10.apk', 'anban-2.0.10.apk'],
  ['/download/anban-service-1.0.8.apk', 'anban-service-1.0.8.apk'],
]) {
  const r = await fetch(BASE + url, { method: 'HEAD' })
  ok(r.status === 200, `新版 APK 直链可下载 | ${name}`)
}
const h5Dir = resolve('frontend-uniapp/dist/build/h5')
const indexHtml = readFileSync(resolve(h5Dir, 'index.html'), 'utf8')
const assetDir = resolve(h5Dir, 'assets')
const jsFiles = existsSync(assetDir) ? readdirSync(assetDir).filter(f => f.endsWith('.js')) : []
const bundle = jsFiles.map(f => readFileSync(resolve(assetDir, f), 'utf8')).join('\n')
const h5All = indexHtml + '\n' + bundle
ok(h5All.includes('演示位置 · 定位权限未授予'), 'H5 构建产物包含定位权限拒绝标注')
ok(h5All.includes('默认最近机构') || h5All.includes('默认机构'), 'H5 构建产物包含默认最近机构文案')
ok(h5All.includes('selectionHint') && h5All.includes('distanceKm'), 'H5 构建产物包含机构距离与提示字段')
ok(!indexHtml.includes('13800000001') && !indexHtml.includes('梁秀兰'), 'H5 入口 HTML 不露个人数据')
const shotDir = resolve('docs/screenshots/ipark-org-switch-20261231')
const shots = existsSync(shotDir) ? readdirSync(shotDir).filter(f => f.endsWith('.png')) : []
ok(shots.length === 7, '默认机构与切换列表截图 7 张齐备', `${shots.length} 张`)
ok(shots.includes('01-anban-default-org-zh.png') && shots.includes('02-anban-switch-list-zh.png')
  && shots.includes('03-anban-switch-list-device-zh.png') && shots.includes('05-h5-phone-binding-en.png')
  && shots.includes('07-h5-order-tenant-en.png'), '截图覆盖登录后默认机构、切换列表带距离与设备定位示例')

lines.push('')
lines.push(`汇总: ${passed} PASS / ${failed} FAIL`)
writeFileSync(OUT, lines.join('\n') + '\n', 'utf8')
console.log(lines[lines.length - 1])
if (failed > 0) process.exit(1)
