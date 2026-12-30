#!/usr/bin/env node
/**
 * 安伴「亲情通话 · 多位家属列表」双语截图（渲染示意，非真机实拍；数据走公网真接口）。
 * 用法：node deploy/capture-family-call-screenshots.mjs
 * 输出：docs/screenshots/i18n/family-call-list-{zh,en}.png
 *       docs/screenshots/i18n/family-call-confirm-{zh,en}.png
 * 安全：不打印令牌、验证码；仅展示姓名、关系与演示胶囊，不含真实联系方式。
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/i18n')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const TMP = resolve(tmpdir(), 'eldercare-family-call-' + Date.now())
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

// 老人本人身份真接口登录（手机号后台预绑定自动带入机构）
const PHONE = '13800000001'
const code = await api('/api/auth/sms-code', { tenantId: 'T-DEMO-001', phone: PHONE })
const login = await api('/api/auth/elder-login', { tenantId: 'T-DEMO-001', phone: PHONE, code: code.demoCode })
const token = login.accessToken
const elderUserId = login.elderUserId
const contacts = await api(`/api/family/contacts?elderUserId=${elderUserId}`, null, token)
if (!contacts?.items || contacts.items.length < 3) throw new Error('家属联系人不足 3 位')
// 防误触确认拨打一次（演示入口占位，RTC 未接通），验证通话记录落库并在截图呈现；--no-post 复用已有记录
const noPost = process.argv.includes('--no-post')
const placed = noPost ? null : await api('/api/family/calls', { elderUserId, contactId: contacts.items[0].id }, token)
const calls = await api(`/api/family/calls?elderUserId=${elderUserId}&limit=3`, null, token)
if (!noPost && (placed.connected !== false || placed.rtcConnected !== false || !placed.record?.id)) {
  throw new Error('演示通话记录未正确落库')
}
if (!calls.items.length) throw new Error('暂无已落库通话记录')

const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))
const icon = (name, size = 30, color = '#0F766E') => {
  const paths = {
    call: '<path d="M6.62 10.79a15.053 15.053 0 006.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-10.17 0-18-7.83-18-18 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"/>',
    back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
    check: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 2 12zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>',
    chevron: '<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
  }
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="${color}" aria-hidden="true">${paths[name] || ''}</svg>`
}
const APP_ICON = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-192.png')).toString('base64')
const EN_LABELS = {
  '安伴': 'Anban',
  '梁秀兰': 'Liang Xiulan',
  '梁志远': 'Liang Zhiyuan',
  '梁秀英': 'Liang Xiuying',
  '梁晓梅': 'Liang Xiaomei',
  '榕安邻里照护站': "Rong'an Neighbourhood Care Station",
  '儿子': 'Son',
  '女儿': 'Daughter',
  '孙女': 'Granddaughter',
  '演示': 'Demo',
}
const loc = (value, lang) => lang === 'en' ? (EN_LABELS[value] || value) : value

const COPY = {
  zh: {
    title: '亲情通话 · 选家属',
    backTitle: '首页',
    service: '演示服务正常',
    identity: '我的身份',
    elderDemo: '演示',
    org: '所属机构：',
    self: '老人本人使用 · 演示数据',
    section: n => `${contacts.elderName}的家属列表（${n}位）`,
    hint: '点选一位家属，再确认一次拨打，防止误触。',
    pick: '点选拨打',
    callNote: '演示入口占位，RTC 未接通，不会真的拨通电话；确认后仅写入演示通话记录。',
    dialogTitle: c => `要打给${c.name}（${c.relation}）吗？`,
    dialogBody: c => `这是打给${c.name}的演示入口占位，RTC 未接通，不会真的拨通电话。确认后写入演示通话记录，可在首页查询。`,
    cancel: '先不打了',
    confirm: '确认拨打',
    recent: '最近亲情通话记录（演示）',
    record: r => `${r.familyName}（${r.relation}）· ${r.createdAt} · 演示入口占位`,
    recordEmpty: '确认拨打后，通话记录将显示在这里',
    footer: '模拟测量·演示数据·非医疗诊断 · 关键操作防误触<br>渲染示意 · 非真机实拍 · 数据走真接口',
  },
  en: {
    title: 'Family Call · Choose Family',
    backTitle: 'Home',
    service: 'Demo service is available',
    identity: 'My identity',
    elderDemo: 'Demo',
    org: 'Organisation: ',
    self: 'Used by the senior · demo data',
    section: n => `${loc(contacts.elderName, 'en')}’s Family List (${n})`,
    hint: 'Choose one family member, then confirm once to prevent accidental calls.',
    pick: 'Tap to call',
    callNote: 'Demo entry placeholder; RTC is not connected and no real call is placed. Confirmation only writes a demo call record.',
    dialogTitle: c => `Call ${loc(c.name, 'en')} (${loc(c.relation, 'en')})?`,
    dialogBody: c => `This is a demo entry placeholder for ${loc(c.name, 'en')}; RTC is not connected and no real call is placed. Confirming writes a demo call record viewable on Home.`,
    cancel: 'Not now',
    confirm: 'Confirm call',
    recent: 'Recent Family Call Records (Demo)',
    record: r => `${loc(r.familyName, 'en')} (${loc(r.relation, 'en')}) · ${r.createdAt} · Demo placeholder`,
    recordEmpty: 'Confirmed call records will appear here',
    footer: 'Simulated measurement · demo data · not medical diagnosis · confirmation guard<br>Rendered preview · not a real device capture · data from live APIs',
  },
}

const css = `
* { box-sizing: border-box; }
html, body { margin: 0; padding: 0; background: #F4F7F6; font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans CJK SC", sans-serif; color: #142422; }
.phone { width: 430px; min-height: 932px; margin: 0 auto; background: #F4F7F6; box-shadow: 0 10px 40px rgba(15,76,70,.12); position: relative; }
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
.status { display: flex; align-items: center; gap: 10px; font-size: 17px; font-weight: 600; color: #0F4C46; }
.identity-title { font-size: 17px; font-weight: 700; color: #0F4C46; margin-bottom: 10px; }
.identity-name-row { display: flex; align-items: center; gap: 10px; }
.identity-name { font-size: 30px; font-weight: 800; }
.demo-pill { background: #1FA88C; color: #fff; font-size: 15px; font-weight: 700; padding: 4px 12px; border-radius: 999px; }
.identity-org { font-size: 18px; margin-top: 8px; }
.identity-sub { font-size: 15px; color: #0F766E; margin-top: 6px; }
.section-head { display: flex; align-items: center; gap: 10px; font-size: 19px; font-weight: 800; color: #0F4C46; }
.section-head::before { content: ''; width: 4px; height: 22px; background: #14B8A6; border-radius: 2px; }
.hint { font-size: 15px; color: #5A706C; margin-top: -6px; }
.contact { display: flex; align-items: center; gap: 14px; min-height: 92px; padding: 14px 16px; border-radius: 16px; border: 1px solid #DCEAE6; background: #FFFFFF; }
.contact .ic { width: 52px; height: 52px; border-radius: 16px; background: #FFF0DC; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.contact .txt { flex: 1; }
.contact .name-row { display: flex; align-items: center; gap: 8px; }
.contact .name { font-size: 23px; font-weight: 800; color: #142422; }
.contact .pill { background: #1FA88C; color: #fff; font-size: 14px; font-weight: 700; padding: 3px 10px; border-radius: 999px; }
.contact .rel { font-size: 16px; color: #5A706C; margin-top: 6px; }
.note { font-size: 14px; color: #B45309; line-height: 1.5; padding: 12px 14px; background: #FFF6E8; border: 1px solid #F2D5AA; border-radius: 14px; }
.record { font-size: 15px; color: #35524E; margin-top: 6px; }
.dialog-mask { position: absolute; inset: 0; background: rgba(15,23,42,.35); display: flex; align-items: center; justify-content: center; }
.dialog { width: 360px; background: #fff; border-radius: 20px; padding: 24px; box-shadow: 0 18px 50px rgba(15,23,42,.25); }
.dialog h3 { margin: 0 0 12px; font-size: 22px; color: #142422; }
.dialog p { margin: 0 0 18px; font-size: 17px; line-height: 1.55; color: #35524E; }
.dialog .row { display: flex; gap: 10px; }
.dialog .btn { flex: 1; text-align: center; padding: 14px 0; border-radius: 12px; font-size: 19px; font-weight: 700; }
.dialog .btn.cancel { border: 1px solid #CBD5E1; color: #475569; }
.dialog .btn.ok { background: #D97706; color: #fff; }
.footer { font-size: 13px; color: #64748B; text-align: center; padding: 6px 20px 24px; line-height: 1.6; }
`

function pageHtml(lang, kind) {
  const c = COPY[lang]
  const first = contacts.items[0]
  const list = contacts.items.map(item => `<div class="contact">
      <div class="ic">${icon('call', 28, '#D97706')}</div>
      <div class="txt">
        <div class="name-row"><span class="name">${esc(loc(item.name, lang))}</span><span class="pill">${esc(loc(item.demoTag, lang))}</span></div>
        <div class="rel">${esc(loc(item.relation, lang))} · ${esc(c.pick)}</div>
      </div>
      ${icon('chevron', 26, '#0F766E')}
    </div>`).join('')
  const records = calls.items.length
    ? calls.items.slice(0, 1).map(r => `<div class="record">${esc(c.record(r))}</div>`).join('')
    : `<div class="record">${esc(c.recordEmpty)}</div>`
  const dialog = kind === 'confirm' ? `<div class="dialog-mask"><div class="dialog">
      <h3>${esc(c.dialogTitle(first))}</h3>
      <p>${esc(c.dialogBody(first))}</p>
      <div class="row"><div class="btn cancel">${esc(c.cancel)}</div><div class="btn ok">${esc(c.confirm)}</div></div>
    </div></div>` : ''
  return `<!doctype html><html lang="${lang === 'zh' ? 'zh-CN' : 'en'}"><head><meta charset="utf-8">
    <title>${esc(c.title)}</title><style>${css}</style></head><body><div class="phone">
      <div class="hero">
        <div class="brand-row"><img src="${APP_ICON}" alt=""><div><div class="brand-name">${esc(loc('安伴', lang))}</div><div class="brand-sub">${lang === 'zh' ? '智慧养老服务' : 'Smart Elder Care'}</div></div></div>
        <div class="large-pill"><span>${lang === 'zh' ? '大字模式' : 'Large text'}</span><span>${lang === 'zh' ? '已开启' : 'On'}</span></div>
      </div>
      <div class="topbar"><div class="tb-btn">${icon('back', 28, '#0F766E')}</div><div class="title">${esc(c.title)}</div><div class="tb-btn"></div></div>
      <div class="body">
        <div class="card soft"><div class="status">${icon('check', 24, '#0F766E')} ${esc(c.service)}</div></div>
        <div class="card">
          <div class="identity-title">${esc(c.identity)}</div>
          <div class="identity-name-row"><span class="identity-name">${esc(loc(contacts.elderName, lang))}</span><span class="demo-pill">${esc(c.elderDemo)}</span></div>
          <div class="identity-org">${esc(c.org)}${esc(loc(login.tenantName, lang))}</div>
          <div class="identity-sub">${esc(c.self)}</div>
        </div>
        <div class="section-head">${esc(c.section(contacts.items.length))}</div>
        <div class="hint">${esc(c.hint)}</div>
        ${list}
        <div class="note">${esc(c.callNote)}</div>
        <div class="card">
          <div class="identity-title">${esc(c.recent)}</div>
          ${records}
        </div>
      </div>
      <div class="footer">${c.footer}</div>
      ${dialog}
    </div></body></html>`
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

for (const lang of ['zh', 'en']) {
  for (const kind of ['list', 'confirm']) {
    const name = `family-call-${kind}-${lang}.png`
    const htmlPath = resolve(TMP, name + '.html')
    const pngPath = resolve(OUT, name)
    writeFileSync(htmlPath, pageHtml(lang, kind), 'utf8')
    await shot(htmlPath, pngPath)
    console.log('截图:', pngPath)
  }
}
rmSync(TMP, { recursive: true, force: true })
console.log(`亲情通话列表截图完成 · 渲染示意（非真机实拍）· 家属数=${contacts.items.length} · 最新通话记录ID=${calls.items[0].id}`)
