#!/usr/bin/env node
/**
 * 老人多机构绑定切换 + 家属多机构下单截图（渲染示意，非真机实拍；数据走公网真接口）。
 * 用法：node deploy/capture-multi-tenant-shots.mjs
 * 输出：docs/screenshots/multi-tenant-20261231/ 下 6 张中英截图
 * 安全：不打印令牌、验证码、手机号或 Cookie；仅展示机构、姓名、关系与健康数值。
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'
import { verifiedPhoneBinding } from '../scripts/node/lib/check-core.mjs'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/multi-tenant-20261231')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const TMP = resolve(tmpdir(), 'eldercare-multi-tenant-' + Date.now())
const APP_ICON = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-192.png')).toString('base64')
mkdirSync(OUT, { recursive: true })
mkdirSync(TMP, { recursive: true })

const sleep = ms => new Promise(r => setTimeout(r, ms))
async function api(path, body, token) {
  for (let i = 0; i < 5; i++) {
    const r = await fetch(BASE + path, {
      method: body ? 'POST' : 'GET',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: 'Bearer ' + token } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    })
    const json = await r.json()
    if (r.status === 429) { await sleep(2500); continue }
    if (!r.ok || json.code !== 0) throw new Error(`API ${path} → ${r.status} ${json.message || ''}`)
    return json.data
  }
  throw new Error('公网限流未恢复: ' + path)
}

const PHONE = '13800000001'
const verified = await verifiedPhoneBinding(PHONE)
const binding = verified.data
if (binding?.tenants?.length !== 2) throw new Error('绑定机构不是 2 家')
const login1 = await api('/api/auth/elder-login',
  { phoneVerifyToken: verified.verifyToken, tenantId: 'T-DEMO-001' })
const bp1 = await api('/api/health/elder/1/latest-blood-pressure', null, login1.accessToken)
const contacts1 = await api('/api/family/contacts?elderUserId=999', null, login1.accessToken)

const switched = await api('/api/auth/elder-switch-tenant',
  { tenantId: 'T-DEMO-002', refreshToken: login1.refreshToken }, login1.accessToken)
const bp2 = await api('/api/health/elder/999/latest-blood-pressure', null, switched.accessToken)
const contacts2 = await api('/api/family/contacts?elderUserId=999', null, switched.accessToken)
// 切回默认上次机构，保持主链路 138/86
await api('/api/auth/elder-switch-tenant',
  { tenantId: 'T-DEMO-001', refreshToken: switched.refreshToken }, switched.accessToken)

const staff1 = await api('/api/auth/demo-login', {})
const code2 = await api('/api/auth/sms-code', { tenantId: 'T-DEMO-002', phone: '13800000002' })
const staff2 = await api('/api/auth/phone-login', {
  tenantId: 'T-DEMO-002', phone: '13800000002', code: code2.demoCode,
})
const orders1 = await api('/api/orders', null, staff1.accessToken)
const orders2 = await api('/api/orders', null, staff2.accessToken)
const crossOrder = orders2.find(o => o.tenantId === 'T-DEMO-002' && o.familyUserId === 107 && o.elderUserId === 106)
  || orders2[0]
if (!crossOrder) throw new Error('T-DEMO-002 暂无订单')

const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))
const NAMES = {
  '榕安邻里照护站': 'Rong’an Neighbourhood Care Station',
  '松和长者颐养中心': 'Songhe Senior Care Centre',
  '榕安社区': 'Rong’an Community',
  '松和院区': 'Songhe Campus',
  '社区养老站': 'Community Station',
  '养老机构': 'Care Facility',
  '梁秀兰': 'Liang Xiulan',
  '梁志远': 'Liang Zhiyuan',
  '梁秀英': 'Liang Xiuying',
  '康复按摩': 'Rehabilitation Massage',
  '助浴护理': 'Bathing Care',
  '上门测血压': 'Home Blood Pressure Check',
  '松和院区 1 号楼 101': 'Songhe Campus, Building 1, Room 101',
  '榕安社区 1 号楼 101': 'Rong’an Community, Building 1, Room 101',
}
const loc = (value, lang) => lang === 'en' ? (NAMES[value] || value) : value

const COPY = {
  zh: {
    brand: '安伴', sub: '智慧养老服务', large: '大字模式 · 已开启',
    loginTitle: '手机号登录 · 已绑定机构',
    loginStep: '输入已登记手机号，点选本次登录机构',
    boundElder: '已绑定长辈', demo: '演示', boundCount: n => `已绑定 ${n} 家机构 · 点选本次登录机构`,
    lastUsed: '上次机构', defaultNote: '默认上次机构', loginNote: '验证码来自真实发码接口，正式短信通道未接通',
    switchTitle: '切换已绑定机构',
    switchHint: '切换后身份、健康与亲情通话随机构隔离',
    current: '当前', before: '切换前', after: '切换后',
    identity: '我的身份', self: '老人本人使用', org: '所属机构',
    bp: '最近血压', medical: '非医疗诊断', family: '位家属',
    orderTitle: '家属下单 · 选择机构与服务',
    orderHint: '选择长辈已绑定的机构，订单按机构隔离',
    orderTenant: '下单机构', orderService: '服务类型',
    orderIsolation: '订单按机构隔离', orderIsolationDetail: '护工只见本机构任务，越权返回 403 / 404',
    createdOrder: '真接口回读订单', recipient: '长辈与家属',
    footer: '渲染示意 · 非真机实拍 · 数据走公网真接口',
  },
  en: {
    brand: 'Anban', sub: 'Smart Elder Care', large: 'Large text · On',
    loginTitle: 'Phone Sign-in · Bound Organisations',
    loginStep: 'Enter the registered phone and choose the sign-in organisation',
    boundElder: 'Bound senior', demo: 'Demo', boundCount: n => `${n} bound organisations · Choose one for sign-in`,
    lastUsed: 'Last used', defaultNote: 'Last used by default', loginNote: 'Code comes from the real code endpoint; production SMS is not connected',
    switchTitle: 'Switch Bound Organisation',
    switchHint: 'Identity, health and family calls are isolated by organisation',
    current: 'Current', before: 'Before', after: 'After',
    identity: 'My identity', self: 'Used by the senior', org: 'Organisation',
    bp: 'Latest blood pressure', medical: 'Not medical diagnosis', family: 'family contacts',
    orderTitle: 'Family Order · Organisation & Service',
    orderHint: 'Choose a bound organisation; orders are isolated by organisation',
    orderTenant: 'Ordering Organisation', orderService: 'Service Type',
    orderIsolation: 'Orders isolated by organisation', orderIsolationDetail: 'Caregivers see only their own organisation’s tasks; 403 / 404 on cross-access',
    createdOrder: 'Live API order readback', recipient: 'Senior & family',
    footer: 'Rendered preview · not a real device capture · data from live public APIs',
  },
}

const css = `
* { box-sizing: border-box; }
body { margin: 0; background: #E2E8F0; font-family: "PingFang SC", "Microsoft YaHei", -apple-system, "Helvetica Neue", Arial, sans-serif; color: #0F172A; }
.phone { width: 480px; margin: 0 auto; background: #F8FAFC; min-height: 1260px; }
.hero { background: linear-gradient(135deg,#0F766E,#0D9488,#115E59); color: #fff; padding: 22px 22px 18px; }
.brand-row { display:flex; align-items:center; gap:12px; }
.brand-row img { width:48px; height:48px; border-radius:10px; }
.brand-name { font-size:26px; font-weight:800; }
.brand-sub { font-size:14px; opacity:.92; }
.large-pill { margin-top:12px; display:inline-block; background:rgba(255,255,255,.16); border-radius:999px; padding:6px 14px; font-size:14px; }
.body { padding: 18px 20px 10px; }
.card { background:#fff; border:1px solid #E2E8F0; border-radius:16px; padding:16px; margin-bottom:14px; }
.soft { background:#EAF6F3; border-color:#B7E4DA; }
.title { font-size:22px; font-weight:800; color:#0F766E; margin-bottom:6px; }
.sub { font-size:15px; color:#475569; line-height:1.5; margin-bottom:12px; }
.field-label { font-size:15px; font-weight:700; color:#334155; margin:10px 0 6px; }
.box { border:2px solid #CBD5E1; border-radius:12px; padding:12px 14px; font-size:18px; background:#fff; }
.tenant { border:2px solid #CBD5E1; border-radius:14px; padding:14px; margin-top:10px; background:#fff; }
.tenant.active { border-color:#0F766E; background:#EAF6F3; }
.tenant-name { font-size:19px; font-weight:800; color:#0F172A; }
.tenant-meta { font-size:14px; color:#64748B; margin-top:4px; }
.pill { display:inline-block; background:#0F766E; color:#fff; border-radius:999px; padding:3px 10px; font-size:13px; font-weight:700; margin-left:8px; }
.pill.demo { background:#0F766E; }
.pill.warn { background:#D97706; }
.name-row { display:flex; align-items:center; }
.identity-name { font-size:26px; font-weight:800; }
.bp-row { display:flex; align-items:baseline; gap:10px; margin-top:6px; }
.bp-val { font-size:28px; font-weight:800; color:#0F766E; }
.medical { font-size:13px; color:#B45309; background:#FFF7ED; border-radius:8px; padding:4px 8px; display:inline-block; margin-top:6px; }
.compare { display:flex; gap:10px; }
.compare .card { flex:1; margin:0; }
.compare .tag { font-size:13px; font-weight:700; color:#0F766E; }
.footer { font-size:13px; color:#64748B; text-align:center; padding:8px 20px 26px; line-height:1.6; }
.note { font-size:14px; color:#475569; background:#FFFBEB; border-left:4px solid #F59E0B; padding:10px 12px; border-radius:8px; line-height:1.5; }
`

function tenantCard(t, lang, active) {
  const c = COPY[lang]
  return `<div class="tenant ${active ? 'active' : ''}">
    <div class="name-row"><span class="tenant-name">${esc(loc(t.tenantName, lang))}</span>
      ${t.lastUsed || active ? `<span class="pill">${esc(active ? c.lastUsed : c.defaultNote)}</span>` : ''}</div>
    <div class="tenant-meta">${esc(loc(t.communityLabel, lang))} · ${esc(loc(t.tenantTypeName, lang))} · ${esc(loc(t.elderName, lang))} · ${esc(t.tenantId)}</div>
  </div>`
}

function identityCard(lang, elderName, tenantName, bp) {
  const c = COPY[lang]
  return `<div class="card">
    <div class="title">${esc(c.identity)}</div>
    <div class="name-row"><span class="identity-name">${esc(loc(elderName, lang))}</span><span class="pill demo">${esc(c.demo)}</span></div>
    <div class="sub" style="margin-top:6px">${esc(c.org)}：${esc(loc(tenantName, lang))}</div>
    <div class="sub" style="margin-bottom:0">${esc(c.self)}</div>
    <div class="field-label">${esc(c.bp)}</div>
    <div class="bp-row"><span class="bp-val">${bp.systolic} / ${bp.diastolic}</span><span>mmHg</span></div>
    <span class="medical">${esc(c.medical)}</span>
  </div>`
}

function shell(lang, title, content) {
  const c = COPY[lang]
  return `<!doctype html><html lang="${lang === 'zh' ? 'zh-CN' : 'en'}"><head><meta charset="utf-8">
    <title>${esc(title)}</title><style>${css}</style></head><body><div class="phone">
      <div class="hero">
        <div class="brand-row"><img src="${APP_ICON}" alt=""><div><div class="brand-name">${esc(c.brand)}</div><div class="brand-sub">${esc(c.sub)}</div></div></div>
        <div class="large-pill">${esc(c.large)}</div>
      </div>
      <div class="body">${content}</div>
      <div class="footer">${esc(c.footer)}</div>
    </div></body></html>`
}

function pageHtml(lang, kind) {
  const c = COPY[lang]
  if (kind === 'login') {
    return shell(lang, c.loginTitle, `
      <div class="card"><div class="title">${esc(c.loginTitle)}</div>
        <div class="sub">${esc(c.loginStep)}</div>
        <div class="field-label">${esc(c.boundElder)}</div>
        <div class="name-row"><span class="identity-name">${esc(loc(binding.elderName, lang))}</span><span class="pill demo">${esc(c.demo)}</span></div>
        <div class="sub" style="margin-top:12px;margin-bottom:0">${esc(c.boundCount(binding.tenants.length))}</div>
        ${binding.tenants.map(t => tenantCard(t, lang, t.lastUsed)).join('')}
        <div class="note" style="margin-top:12px">${esc(c.loginNote)}</div>
      </div>`)
  }
  if (kind === 'switch') {
    return shell(lang, c.switchTitle, `
      <div class="card"><div class="title">${esc(c.switchTitle)}</div>
        <div class="sub" style="margin-bottom:0">${esc(c.switchHint)}</div>
        ${binding.tenants.map(t => tenantCard(t, lang, t.tenantId === 'T-DEMO-001')).join('')}
      </div>
      <div class="compare">
        <div><div class="tag" style="margin-bottom:6px">${esc(c.before)} · ${esc(loc('榕安邻里照护站', lang))}</div>
          ${identityCard(lang, '梁秀兰', '榕安邻里照护站', bp1).replace('<div class="title">' + esc(c.identity) + '</div>', '')}
        </div>
        <div><div class="tag" style="margin-bottom:6px">${esc(c.after)} · ${esc(loc('松和长者颐养中心', lang))}</div>
          ${identityCard(lang, '梁秀兰', '松和长者颐养中心', bp2).replace('<div class="title">' + esc(c.identity) + '</div>', '')}
        </div>
      </div>
      <div class="card"><div class="sub" style="margin-bottom:0">${esc(loc('梁秀兰', lang))} · ${contacts1.items.length} ${esc(c.family)} → ${contacts2.items.length} ${esc(c.family)}</div></div>`)
  }
  return shell(lang, c.orderTitle, `
    <div class="card"><div class="title">${esc(c.orderTitle)}</div>
      <div class="sub" style="margin-bottom:0">${esc(c.orderHint)}</div>
      <div class="field-label">${esc(c.orderTenant)}</div>
      ${tenantCard({ ...binding.tenants[0], lastUsed: false }, lang, false)}
      ${tenantCard({ ...binding.tenants[1], lastUsed: false }, lang, true)}
      <div class="field-label">${esc(c.orderService)}</div>
      <div class="box">${esc(loc(crossOrder.serviceType, lang))}</div>
      <div class="field-label">${esc(c.recipient)}</div>
      <div class="box">${esc(loc('梁秀兰', lang))} · ${esc(loc('梁志远', lang))}</div>
      <div class="field-label">${esc(c.createdOrder)}</div>
      <div class="box">${esc(crossOrder.orderNo)} · ${esc(loc(crossOrder.tenantId === 'T-DEMO-002' ? '松和长者颐养中心' : '榕安邻里照护站', lang))}</div>
      <div class="note" style="margin-top:12px"><b>${esc(c.orderIsolation)}</b> · ${esc(c.orderIsolationDetail)}</div>
    </div>
    <div class="card"><div class="sub" style="margin-bottom:0">${esc(loc('榕安邻里照护站', lang))} ${orders1.length} · ${esc(loc('松和长者颐养中心', lang))} ${orders2.length}</div></div>`)
}

const shot = (htmlPath, pngPath) => new Promise((done, fail) => {
  const p = spawn(CHROME, [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1800',
    `--user-data-dir=${TMP}/chrome-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    '--window-size=480,1260', `--screenshot=${pngPath}`, 'file://' + htmlPath,
  ], { stdio: 'pipe' })
  p.on('exit', code => code === 0 ? done() : fail(new Error(`Chrome 截图失败: ${code}`)))
})

const FILES = [
  ['login', '01-login-bound-tenants-zh.png', 'zh'],
  ['login', '02-login-bound-tenants-en.png', 'en'],
  ['switch', '03-switch-tenant-dialog-zh.png', 'zh'],
  ['switch', '04-switch-tenant-dialog-en.png', 'en'],
  ['order', '05-multi-tenant-order-zh.png', 'zh'],
  ['order', '06-multi-tenant-order-en.png', 'en'],
]
for (const [kind, file, lang] of FILES) {
  const htmlPath = resolve(TMP, file + '.html')
  const pngPath = resolve(OUT, file)
  writeFileSync(htmlPath, pageHtml(lang, kind), 'utf8')
  await shot(htmlPath, pngPath)
  console.log('截图:', pngPath)
}
rmSync(TMP, { recursive: true, force: true })
console.log('多机构绑定切换与多机构下单截图完成 · 渲染示意（非真机实拍）· 数据走公网真接口')
