#!/usr/bin/env node
/**
 * 安伴终端「老人本人身份」四页归属截图（渲染示意，非真机实拍；数据走公网真接口）。
 * 用法：node deploy/capture-identity-bind-screenshots.mjs
 * 输出：docs/screenshots/identity-bind-20261230/01-home-identity.png
 *                                             02-health-records.png
 *                                             03-family-call.png
 *                                             04-voice-assistant.png
 * 安全：不打印令牌、验证码；页面只呈现真实登录返回的老人/家属/机构与真实健康数值。
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/identity-bind-20261230')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const TMP = resolve(tmpdir(), 'eldercare-identity-bind-' + Date.now())
mkdirSync(OUT, { recursive: true })
mkdirSync(TMP, { recursive: true })

const sleep = ms => new Promise(r => setTimeout(r, ms))
async function api(path, options = {}) {
  for (let i = 0; i < 4; i++) {
    const r = await fetch(BASE + path, {
      ...options,
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    })
    const json = await r.json()
    if (r.status === 429) { await sleep(2500); continue }
    if (!r.ok || json.code !== 0) throw new Error(`API ${path} → ${r.status}`)
    return json.data
  }
  throw new Error('公网限流未恢复: ' + path)
}
const post = (p, body, token) => api(p, {
  method: 'POST', body: JSON.stringify(body),
  headers: token ? { Authorization: 'Bearer ' + token } : {},
})
const get = (p, token) => api(p, { headers: token ? { Authorization: 'Bearer ' + token } : {} })

// 真接口：演示验证码 → 老人本人身份登录 → 绑定老人健康与语音
const PHONE = '13800000001'
const TENANT = 'T-DEMO-001'
const demo = await post('/api/auth/sms-code', { tenantId: TENANT, phone: PHONE })
const login = await post('/api/auth/elder-login', { tenantId: TENANT, phone: PHONE, code: demo.demoCode })
const token = login.accessToken
const elderUserId = login.elderUserId
const elderName = login.elderName
const familyName = login.familyName
const tenantName = login.tenantName
const [latest, records, voice] = await Promise.all([
  get(`/api/health/elder/${elderUserId}/latest-blood-pressure`, token),
  get(`/api/health/records?elderUserId=${elderUserId}&recordType=BLOOD_PRESSURE`, token),
  post('/api/voice/query', { text: '帮我查一下上次量的血压', elderUserId, mode: 'rule' }, token),
])
if (!elderName || !familyName || !latest || !voice?.answer) throw new Error('真接口返回缺少绑定档案或健康数据')

const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))
const icon = (name, size = 30, color = '#0F766E') => {
  const paths = {
    call: '<path d="M6.62 10.79a15.053 15.053 0 006.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-10.17 0-18-7.83-18-18 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"/>',
    health: '<path d="M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3z"/>',
    mic: '<path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/>',
    back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
    check: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 2 12zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>',
  }
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="${color}" aria-hidden="true">${paths[name] || ''}</svg>`
}
const APP_ICON = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-192.png')).toString('base64')
const fmtTime = s => String(s || '').replace('T', ' ').slice(0, 16)
const topbar = title => `<div class="topbar"><div class="tb-btn">${icon('back', 30, '#0F766E')}</div><div class="title">${esc(title)}</div><div class="tb-btn"></div></div>`
const note = '模拟测量·演示数据·非医疗诊断 · 关键操作防误触'

const css = `
* { box-sizing: border-box; }
html, body { margin: 0; padding: 0; background: #F4F7F6; font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans CJK SC", sans-serif; color: #142422; }
.phone { width: 430px; min-height: 932px; margin: 0 auto; background: #F4F7F6; box-shadow: 0 10px 40px rgba(15,76,70,.12); }
.hero { background: linear-gradient(135deg, #1E6F67, #0D9488, #0F4C46); color: #fff; padding: 22px 20px; }
.brand-row { display: flex; align-items: center; gap: 12px; }
.brand-row img { width: 48px; height: 48px; border-radius: 10px; }
.brand-name { font-size: 26px; font-weight: 800; }
.brand-sub { font-size: 15px; opacity: .92; }
.large-pill { margin-top: 16px; background: rgba(255,255,255,.14); border-radius: 999px; padding: 8px 16px; display: flex; justify-content: space-between; font-size: 18px; font-weight: 700; }
.body { padding: 16px 20px; display: flex; flex-direction: column; gap: 14px; }
.topbar { height: 64px; background: #FFFFFF; display: flex; align-items: center; justify-content: space-between; padding: 0 12px; border-bottom: 1px solid #E2ECE9; }
.topbar .title { font-size: 21px; font-weight: 700; color: #0F4C46; text-align: center; flex: 1; }
.tb-btn { width: 44px; height: 44px; display: flex; align-items: center; justify-content: center; }
.card { background: #FFFFFF; border: 1px solid #DCEAE6; border-radius: 18px; padding: 18px; }
.card.soft { background: #E6F5F1; border-color: #B6DDD6; }
.card.warn { background: #FFF6E8; border-color: #F2D5AA; }
.status { display: flex; align-items: center; gap: 10px; font-size: 17px; font-weight: 600; color: #0F4C46; }
.identity-title { font-size: 17px; font-weight: 700; color: #0F4C46; margin-bottom: 10px; }
.identity-name-row { display: flex; align-items: center; gap: 10px; }
.identity-name { font-size: 30px; font-weight: 800; }
.demo-pill { background: #1FA88C; color: #fff; font-size: 15px; font-weight: 700; padding: 4px 12px; border-radius: 999px; }
.identity-org { font-size: 18px; margin-top: 8px; }
.identity-sub { font-size: 15px; color: #0F766E; margin-top: 6px; }
.identity-src { font-size: 13px; color: #0F766E; margin-top: 8px; }
.section-head { display: flex; align-items: center; gap: 10px; font-size: 18px; font-weight: 700; }
.section-head::before { content: ''; width: 4px; height: 22px; background: #14B8A6; border-radius: 2px; }
.entry { display: flex; align-items: center; gap: 14px; min-height: 112px; }
.entry .ic { width: 56px; height: 56px; border-radius: 16px; background: #E6F5F1; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.entry .ic.warn { background: #FFF0DC; }
.entry .txt { flex: 1; }
.entry .t { font-size: 21px; font-weight: 700; }
.entry .d { font-size: 15px; color: #5A706C; margin-top: 5px; }
.big-value { font-size: 44px; font-weight: 800; color: #0F4C46; line-height: 1.1; }
.unit { font-size: 20px; font-weight: 700; color: #0F4C46; margin-left: 8px; }
.meta { font-size: 15px; color: #35524E; margin-top: 8px; }
.small { font-size: 13px; color: #5A706C; margin-top: 6px; }
.warn-text { font-size: 13px; color: #B45309; margin-top: 8px; }
.dialog-mask { position: fixed; inset: 0; background: rgba(15,23,42,.35); display: flex; align-items: center; justify-content: center; }
.dialog { width: 350px; background: #fff; border-radius: 20px; padding: 24px; }
.dialog h3 { margin: 0 0 12px; font-size: 21px; color: #142422; }
.dialog p { margin: 0 0 18px; font-size: 17px; line-height: 1.5; color: #35524E; }
.dialog .row { display: flex; gap: 10px; }
.dialog .btn { flex: 1; text-align: center; padding: 14px 0; border-radius: 12px; font-size: 19px; font-weight: 700; }
.dialog .btn.cancel { border: 1px solid #CBD5E1; color: #475569; }
.dialog .btn.ok { background: #D97706; color: #fff; }
.footer { font-size: 13px; color: #64748B; text-align: center; padding: 6px 20px 24px; line-height: 1.6; }
`

const pages = [
  {
    file: '01-home-identity.png',
    title: '首页身份 · 老人本人梁秀兰',
    html: `<div class="phone">
      <div class="hero">
        <div class="brand-row"><img src="${APP_ICON}" alt="安伴图标"><div><div class="brand-name">安伴</div><div class="brand-sub">智慧养老服务</div></div></div>
        <div class="large-pill"><span>大字模式</span><span>已开启</span></div>
      </div>
      <div class="body">
        <div class="card soft"><div class="status">${icon('check', 26, '#0F766E')} 演示服务正常</div></div>
        <div class="card">
          <div class="identity-title">我的身份</div>
          <div class="identity-name-row"><span class="identity-name">${esc(elderName)}</span><span class="demo-pill">演示</span></div>
          <div class="identity-org">所属机构：${esc(tenantName)}</div>
          <div class="identity-sub">老人本人使用 · 演示数据</div>
          <div class="identity-src">以上信息来自真实登录返回</div>
        </div>
        <div class="section-head">常用功能</div>
        <div class="card entry"><div class="ic warn">${icon('call', 32, '#D97706')}</div><div class="txt"><div class="t">打给家属${esc(familyName)}</div><div class="d">亲情通话 · 点击后需再确认一次，防止误触</div></div></div>
        <div class="card entry"><div class="ic">${icon('health', 32, '#0F766E')}</div><div class="txt"><div class="t">${esc(elderName)}的健康记录</div><div class="d">查看${esc(elderName)}最近血压与健康记录</div></div></div>
        <div class="card entry"><div class="ic">${icon('mic', 32, '#0F766E')}</div><div class="txt"><div class="t">AI 语音助手 · 查${esc(elderName)}</div><div class="d">查${esc(elderName)}的健康数据 · AI 生成回答</div></div></div>
      </div>
      <div class="footer">${note}<br>渲染示意 · 非真机实拍 · 数据走真接口</div>
    </div>`,
  },
  {
    file: '02-health-records.png',
    title: '健康记录 · 梁秀兰的健康记录',
    html: `<div class="phone">
      ${topbar(`${elderName}的健康记录`)}
      <div class="body">
        <div class="card soft">
          <div class="identity-title">${esc(elderName)}的最近一次血压</div>
          <div><span class="big-value">${latest.systolic} / ${latest.diastolic}</span><span class="unit">mmHg</span></div>
          <div class="meta">测量时间：${esc(fmtTime(latest.measuredAt))}</div>
          <div class="small">来源：演示数据</div>
          <div class="warn-text">模拟测量·演示数据·非医疗诊断</div>
        </div>
        <div class="section-head">${esc(elderName)}的历史记录</div>
        ${records.slice(0, 4).map(r => `<div class="card">
          <div class="identity-title">血压 · ${esc(fmtTime(r.measuredAt))}</div>
          <div style="font-size:22px;font-weight:700;color:#0F4C46">${r.systolic} / ${r.diastolic} mmHg</div>
          <div class="warn-text">模拟测量·演示数据·非医疗诊断</div>
        </div>`).join('')}
      </div>
      <div class="footer">${note}<br>渲染示意 · 非真机实拍 · 数据走真接口</div>
    </div>`,
  },
  {
    file: '03-family-call.png',
    title: '亲情通话 · 打给家属梁志远',
    html: `<div class="phone">
      ${topbar('首页 · 亲情通话')}
      <div class="body">
        <div class="card soft"><div class="status">${icon('check', 26, '#0F766E')} 演示服务正常</div></div>
        <div class="card">
          <div class="identity-title">我的身份</div>
          <div class="identity-name-row"><span class="identity-name">${esc(elderName)}</span><span class="demo-pill">演示</span></div>
          <div class="identity-org">所属机构：${esc(tenantName)}</div>
          <div class="identity-sub">老人本人使用 · 演示数据</div>
        </div>
        <div class="card entry"><div class="ic warn">${icon('call', 32, '#D97706')}</div><div class="txt"><div class="t">打给家属${esc(familyName)}</div><div class="d">亲情通话 · 点击后需再确认一次，防止误触</div></div></div>
      </div>
      <div class="dialog-mask"><div class="dialog">
        <h3>要打给家属${esc(familyName)}吗？</h3>
        <p>这是打给家属${esc(familyName)}的演示入口，不会真的拨通电话。确认后仅展示防误触提示。</p>
        <div class="row"><div class="btn cancel">先不打了</div><div class="btn ok">确认拨打</div></div>
      </div></div>
      <div class="footer">${note}<br>渲染示意 · 非真机实拍 · 数据走真接口</div>
    </div>`,
  },
  {
    file: '04-voice-assistant.png',
    title: 'AI 语音助手 · 查梁秀兰的健康数据',
    html: `<div class="phone">
      ${topbar(`AI 语音助手 · 查${elderName}`)}
      <div class="body">
        <div class="card soft">这里查的是${esc(elderName)}的健康数据：说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</div>
        <div class="card">
          <div class="identity-title">AI 生成说明：回答由规则与关键词解析生成，数值来自${esc(elderName)}的真实演示健康档案，非医疗诊断</div>
          <div style="text-align:center;padding:10px 0 4px"><div style="width:96px;height:96px;border-radius:50%;background:#1FA88C;color:#fff;display:flex;align-items:center;justify-content:center;margin:0 auto">${icon('mic', 48, '#FFFFFF')}</div><div class="meta" style="text-align:center">点按开始 · 最长 30 秒</div></div>
        </div>
        <div class="card">
          <div class="identity-title">${esc(elderName)}的 AI 回答</div>
          <div style="font-size:18px;font-weight:600;line-height:1.6">${esc(voice.answer)}</div>
          <div class="small">AI 生成说明：规则与关键词解析，数值来自${esc(elderName)}的真实演示档案，非医疗诊断</div>
          <div class="warn-text">模拟测量·演示数据·非医疗诊断</div>
        </div>
      </div>
      <div class="footer">${note}<br>渲染示意 · 非真机实拍 · 数据走真接口</div>
    </div>`,
  },
]

const shot = (htmlPath, pngPath) => new Promise((done, fail) => {
  const p = spawn(CHROME, [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1800',
    `--user-data-dir=${TMP}/chrome-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    '--window-size=430,1040', `--screenshot=${pngPath}`, 'file://' + htmlPath,
  ], { stdio: 'pipe' })
  p.on('exit', code => code === 0 ? done() : fail(new Error(`Chrome 截图失败: ${code}`)))
})

for (const p of pages) {
  const htmlPath = resolve(TMP, p.file + '.html')
  const pngPath = resolve(OUT, p.file)
  writeFileSync(htmlPath, `<!doctype html><html lang="zh"><head><meta charset="utf-8"><title>${esc(p.title)}</title><style>${css}</style></head><body>${p.html}</body></html>`, 'utf8')
  await shot(htmlPath, pngPath)
  console.log('截图:', pngPath)
}
rmSync(TMP, { recursive: true, force: true })
console.log('四页截图完成 · 渲染示意（非真机实拍）· 数据走真接口 · 绑定老人=' + elderName + ' · 家属=' + familyName)
