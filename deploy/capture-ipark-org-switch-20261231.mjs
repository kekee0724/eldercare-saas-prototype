#!/usr/bin/env node
/**
 * 登录后默认机构 + 切换机构列表带距离截图（渲染示意，非真机实拍；数据走公网真接口）。
 * 用法：node deploy/capture-ipark-org-switch-20261231.mjs
 * 安全：不打印令牌、验证码、Cookie 或手机号；距离与默认机构均来自公网真接口返回。
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/ipark-org-switch-20261231')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const TMP = resolve(tmpdir(), 'eldercare-ipark-org-' + Date.now())
const ICON_ANBAN = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-192.png')).toString('base64')
const ICON_SERVICE = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-service-icon-contrast-192.png')).toString('base64')
mkdirSync(OUT, { recursive: true })
mkdirSync(TMP, { recursive: true })

const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))

/** 统一登录顺序：先手机号发码+验证，再带凭证查询机构绑定（不打印凭证/验证码）。 */
async function liveBinding(query) {
  const phone = '13800000001'
  const sms = await fetch(`${BASE}/api/auth/sms-code`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ phone })
  })
  const code = (await sms.json())?.data?.demoCode
  if (!code) throw new Error('live sms-code failed')
  const geo = query.split('&').filter(p => p.startsWith('lat=') || p.startsWith('lng=')).join('&')
  const v = await fetch(`${BASE}/api/auth/phone-verify${geo ? '?' + geo : ''}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ phone, code })
  })
  const vj = await v.json()
  const verifyToken = vj?.data?.phoneVerifyToken
  if (!verifyToken) throw new Error('live phone-verify failed')
  const r = await fetch(`${BASE}/api/public/phone-binding?${query}`, {
    headers: { 'X-Phone-Verify-Token': verifyToken }
  })
  if (!r.ok) throw new Error('live binding failed: ' + r.status)
  const j = await r.json()
  if (j?.code !== 0 || !j?.data?.bound) throw new Error('binding payload invalid')
  return j.data
}

const demo = await liveBinding('phone=13800000001')
const device = await liveBinding('phone=13800000001&lat=30.2890&lng=120.1720')

const COPY = {
  zh: {
    shotNote: '渲染示意 · 非真机实拍 · 数据走公网真接口',
    demoNote: '演示位置 · 定位权限未授予，机构距离按演示坐标计算',
    deviceNote: '设备定位已启用，机构距离按当前位置计算',
    anbanName: '安伴', serviceName: '安伴服务 H5',
    anbanSub: '老人本人终端 · 手机号登录',
    serviceSub: '家属护工端 · 手机号登录',
    defaultBadge: '默认机构',
    choiceTitle: '已绑定机构 · 点选切换',
    switchTitle: '切换已绑定机构',
    switchSub: '切换后身份、健康记录与亲情通话按所选机构隔离展示。',
    orderTitle: '多机构服务下单',
    orderSub: '可为长辈向多家机构下单，订单按机构隔离。',
    defaultHint: '最近使用优先，无使用记录时按距离最近',
    recentUse: '最近使用', nearest: '距离最近', current: '当前',
    distance: km => `距您 ${km} km`,
    demoPill: '演示',
    elder: '已绑定长辈',
    close: '关闭',
  },
  en: {
    shotNote: 'Rendered preview · not a real device capture · data from live public APIs',
    demoNote: 'Demo location · permission denied, distances use demo coordinates',
    deviceNote: 'Device location enabled, distances use current position',
    anbanName: 'Anban', serviceName: 'Anban Service H5',
    anbanSub: 'Senior terminal · Phone sign-in',
    serviceSub: 'Family & care staff · Phone sign-in',
    defaultBadge: 'Default',
    choiceTitle: 'Bound organisations · Tap to switch',
    switchTitle: 'Switch organisation',
    switchSub: 'Identity, health records and family calls are isolated per organisation.',
    orderTitle: 'Multi-organisation order',
    orderSub: 'Place orders for the senior across bound organisations; orders stay isolated.',
    defaultHint: 'Recent use first, otherwise nearest by distance',
    recentUse: 'Recent use', nearest: 'Nearest', current: 'Current',
    distance: km => `${km} km away`,
    demoPill: 'Demo',
    elder: 'Bound senior',
    close: 'Close',
    confirmOrder: 'Confirm Order',
  },
}

const EN_MAP = {
  '榕安邻里照护站': 'Rong’an Neighbourhood Care Station',
  '松和长者颐养中心': 'Songhe Senior Care Centre',
  '榕安社区': 'Rong’an Community',
  '松和院区': 'Songhe Campus',
  '社区养老站': 'Community Station',
  '养老机构': 'Care Facility',
  '梁秀兰': 'Liang Xiulan',
}
const en = s => EN_MAP[s] || s

function hintEn(item) {
  const parts = [COPY.en.defaultBadge, item.lastUsed ? COPY.en.recentUse : '', item.nearestTenant ? COPY.en.nearest : '', COPY.en.distance(item.distanceKm)].filter(Boolean)
  return parts.join(' · ')
}

const css = `
* { box-sizing: border-box; }
body { margin: 0; background: #E2E8F0; font-family: "PingFang SC","Microsoft YaHei",-apple-system,"Helvetica Neue",Arial,sans-serif; color: #0F172A; }
.phone { width: 480px; margin: 0 auto; background: #F4F7F6; min-height: 1260px; position: relative; }
.hero { background: linear-gradient(135deg,#0F766E,#0D9488,#115E59); color: #fff; padding: 22px 22px 18px; }
.brand-row { display:flex; align-items:center; gap:12px; }
.brand-row img { width:48px; height:48px; border-radius:10px; }
.brand-name { font-size:26px; font-weight:800; }
.brand-sub { font-size:14px; opacity:.92; margin-top:2px; }
.eyebrow { margin-top:14px; font-size:21px; font-weight:800; }
.eyebrow-sub { margin-top:6px; font-size:14px; line-height:1.5; opacity:.95; }
.body { padding: 16px 20px 12px; }
.shot-note { display:inline-block; background:#0F172A; color:#fff; font-size:12px; padding:5px 10px; border-radius:999px; margin-bottom:12px; }
.card { background:#fff; border:1px solid #E2E8F0; border-radius:16px; padding:15px 16px; margin-bottom:12px; }
.location { background:#EAF6F3; border:1px solid #B6DDD6; color:#0F4C46; border-radius:12px; padding:10px 12px; font-size:14px; font-weight:700; margin-bottom:12px; }
.title { font-size:18px; font-weight:800; margin-bottom:8px; }
.txt { font-size:14px; color:#475569; line-height:1.5; margin-top:4px; }
.pill { display:inline-block; padding:3px 9px; border-radius:999px; background:#0D9488; color:#fff; font-size:12px; font-weight:700; margin-left:8px; }
.org { border:2px solid #E2E8F0; border-radius:14px; padding:13px 14px; margin-top:10px; background:#fff; }
.org.active { border-color:#0D9488; background:#EAF6F3; }
.org-name { font-size:18px; font-weight:800; }
.org-meta { font-size:13px; color:#64748B; margin-top:4px; }
.org-distance { font-size:15px; font-weight:800; color:#0F766E; margin-top:6px; }
.row { display:flex; align-items:center; justify-content:space-between; }
.cta { background:#0D9488; color:#fff; text-align:center; padding:14px; border-radius:14px; font-size:18px; font-weight:800; margin-top:14px; }
.overlay { position:absolute; inset:0; background:rgba(15,23,42,.55); display:flex; align-items:center; justify-content:center; padding:20px; }
.dialog { width:100%; background:#fff; border-radius:20px; padding:20px; box-shadow:0 18px 50px rgba(0,0,0,.25); }
.dialog h3 { margin:0 0 8px; font-size:21px; }
.footer { font-size:13px; color:#64748B; margin-top:16px; text-align:center; line-height:1.5; }
`

function orgRow(item, lang, active, current) {
  const c = COPY[lang]
  const tx = s => lang === 'en' ? en(s) : s
  const name = `${esc(tx(item.tenantName))}${current ? ' · ' + esc(c.current) : ''}${item.nearestTenant ? ' · ' + esc(c.nearest) : ''}`
  const hint = lang === 'zh' ? (item.selectionHint || c.distance(item.distanceKm)) : hintEn(item)
  return `<div class="org ${active ? 'active' : ''}">
    <div class="row"><div class="org-name">${name}</div>${active ? `<span class="pill">${esc(c.defaultBadge)}</span>` : ''}</div>
    <div class="org-meta">${esc(tx(item.communityLabel))} · ${esc(tx(item.tenantTypeName))} · ${esc(c.elder)} ${esc(tx(item.elderName))} <span class="pill">${esc(c.demoPill)}</span></div>
    <div class="org-distance">${esc(hint)}</div>
  </div>`
}

function pageHtml({ app, lang, variant, binding }) {
  const c = COPY[lang]
  const isAnban = app === 'anban'
  const icon = isAnban ? ICON_ANBAN : ICON_SERVICE
  const name = isAnban ? c.anbanName : c.serviceName
  const sub = isAnban ? c.anbanSub : c.serviceSub
  const note = binding.locationSource === 'DEVICE' ? c.deviceNote : c.demoNote
  const chosen = binding.tenants.find(t => t.tenantId === binding.defaultTenantId) || binding.tenants[0]
  const bodyDefault = `
    <div class="location">${esc(note)}</div>
    <div class="card">
      <div class="title">${esc(c.choiceTitle)}</div>
      <div class="txt">${esc(c.defaultHint)}</div>
      ${binding.tenants.map(t => orgRow(t, lang, t.tenantId === chosen.tenantId, false)).join('')}
    </div>
    <div class="card">
      <div class="title">${esc(isAnban ? (lang === 'zh' ? '手机号登录 · 默认最近机构' : 'Phone sign-in · Default organisation') : c.orderTitle)}</div>
      <div class="txt">${esc(isAnban ? (lang === 'zh' ? '登录后将进入默认机构，也可点选上方机构切换。' : 'Sign in to the default organisation, or tap another above to switch.') : c.orderSub)}</div>
      <div class="cta">${esc(isAnban ? (lang === 'zh' ? '获取验证码并登录' : 'Get code & Sign in') : (lang === 'zh' ? '确认下单' : c.confirmOrder))}</div>
    </div>`
  const bodyOrder = `
    <div class="location">${esc(note)}</div>
    <div class="card">
      <div class="title">${esc(c.orderTitle)}</div>
      <div class="txt">${esc(c.orderSub)}</div>
      <div class="org active"><div class="row"><div class="org-name">${esc(lang === 'en' ? en(chosen.tenantName) : chosen.tenantName)}</div><span class="pill">${esc(c.defaultBadge)}</span></div>
      <div class="org-distance">${esc(lang === 'zh' ? (chosen.selectionHint || c.distance(chosen.distanceKm)) : hintEn(chosen))}</div></div>
      <div class="txt">${esc(lang === 'zh' ? '可选机构列表（下单按机构隔离）：' : 'Switchable organisations (orders isolated per organisation):')}</div>
      ${binding.tenants.map(t => orgRow(t, lang, false, false)).join('')}
    </div>`
  const overlay = variant === 'switch' ? `<div class="overlay"><div class="dialog">
    <h3>${esc(c.switchTitle)}</h3>
    <p class="txt">${esc(c.switchSub)}</p>
    <div class="location" style="margin-top:10px">${esc(note)}</div>
    ${binding.tenants.map(t => orgRow(t, lang, t.tenantId === chosen.tenantId, t.tenantId === chosen.tenantId)).join('')}
    <div class="cta">${esc(c.close)}</div>
  </div></div>` : ''
  const content = variant === 'order' ? bodyOrder : bodyDefault
  return `<!doctype html><html lang="${lang === 'zh' ? 'zh-CN' : 'en'}"><head><meta charset="utf-8"><title>${esc(name)}</title><style>${css}</style></head>
<body><div class="phone">
  <div class="hero"><div class="brand-row"><img src="${icon}" alt=""><div><div class="brand-name">${esc(name)}</div><div class="brand-sub">${esc(sub)}</div></div></div>
    <div class="eyebrow">${esc(lang === 'zh' ? '默认机构与距离' : 'Default organisation & distance')}</div>
    <div class="eyebrow-sub">${esc(lang === 'zh' ? '手机号登录 → 默认最近机构（最近使用优先、距离兜底）→ 切换列表显示距离' : 'Phone sign-in → default nearest organisation → switchable list with distances')}</div>
  </div>
  <div class="body">
    <div class="shot-note">${esc(c.shotNote)}</div>
    ${content}
    <div class="footer">${esc(c.shotNote)}</div>
  </div>
  ${overlay}
</div></body></html>`
}

function shot(url, pngPath, width = 480, height = 1260) {
  return new Promise((done, fail) => {
    const p = spawn(CHROME, [
      '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
      '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=2200',
      `--user-data-dir=${TMP}/chrome-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      `--window-size=${width},${height}`, `--screenshot=${pngPath}`, url,
    ], { stdio: 'pipe' })
    p.on('exit', code => code === 0 ? done() : fail(new Error(`Chrome 截图失败: ${code}`)))
  })
}

const SHOTS = [
  ['01-anban-default-org-zh.png', { app: 'anban', lang: 'zh', variant: 'default', binding: demo }],
  ['02-anban-switch-list-zh.png', { app: 'anban', lang: 'zh', variant: 'switch', binding: demo }],
  ['03-anban-switch-list-device-zh.png', { app: 'anban', lang: 'zh', variant: 'switch', binding: device }],
  ['04-h5-phone-binding-zh.png', { app: 'h5', lang: 'zh', variant: 'default', binding: demo }],
  ['05-h5-phone-binding-en.png', { app: 'h5', lang: 'en', variant: 'default', binding: demo }],
  ['06-h5-order-tenant-zh.png', { app: 'h5', lang: 'zh', variant: 'order', binding: demo }],
  ['07-h5-order-tenant-en.png', { app: 'h5', lang: 'en', variant: 'order', binding: device }],
]

for (const [file, opts] of SHOTS) {
  const htmlPath = resolve(TMP, file + '.html')
  writeFileSync(htmlPath, pageHtml(opts), 'utf8')
  await shot('file://' + htmlPath, resolve(OUT, file))
  console.log('截图:', file)
}
rmSync(TMP, { recursive: true, force: true })
console.log(`iPark 机构切换参考截图完成：${SHOTS.length} 张渲染示意（数据走公网真接口）`)
