#!/usr/bin/env node
/**
 * 四个 App 与 H5「先浏览后登录」未登录主页 + 登录提示截图（渲染示意，非真机实拍；数据走公网真接口）。
 * 用法：node deploy/capture-browse-login-20261231.mjs
 * 输出：docs/screenshots/browse-login-20261231/ 下中英双语截图
 * 安全：不打印令牌、验证码、手机号或 Cookie；不展示任何个人数据。
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/browse-login-20261231')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const TMP = resolve(tmpdir(), 'eldercare-browse-login-' + Date.now())
const APP_ICON = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-192.png')).toString('base64')
mkdirSync(OUT, { recursive: true })
mkdirSync(TMP, { recursive: true })

const esc = s => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))

const COPY = {
  zh: {
    about: '关于安伴', aboutBody: '连接社区养老服务站、长辈、家属与护理人员，提供服务预约、健康记录、亲情通话与语音问答。未登录时不访问任何个人数据。',
    service: '服务内容', serviceBody: '上门服务预约与订单查询 · 血压/血糖/血氧/体温/心率健康记录 · 亲情通话入口 · 护理任务处理',
    science: '健康科普', science1: '血压 140/90 mmHg、空腹血糖 7.0 mmol/L、餐后血糖 10.0 mmol/L',
    science2: '血氧 95%、体温 37.5℃、心率 100 次/分', scienceNote: '非医疗诊断，不作为诊疗依据；异常请及时联系医护人员。',
    download: '下载说明', downloadBody: '安伴：长辈本人终端 · 安伴健康：血压计模拟与上报 · 安伴服务：家属与护理员预约下单 · 安伴管家：服务站后台管理。请从官网下载页获取安装包。',
    features: '关键功能 · 登录后使用', promptTitle: '登录后继续使用',
    promptBody: feature => `「${feature}」需要登录后查看个人数据。登录完成后将自动直达该功能，不会丢失当前选择。`,
    keepBrowsing: '先浏览', goSignIn: '去登录', signIn: '手机号登录',
    footer: '未登录不展示个人数据 · 登录后直达原功能',
    shotNote: '渲染示意 · 非真机实拍 · 数据走公网真接口',
  },
  en: {
    about: 'About Anban', aboutBody: 'Connects care stations, seniors, families and caregivers for booking, health records, family calls and voice Q&A. Personal data is not accessed while signed out.',
    service: 'Services', serviceBody: 'Home visit booking and orders · Blood pressure, glucose, oxygen, temperature and heart rate records · Family call entry · Caregiver tasks',
    science: 'Health education', science1: 'Blood pressure 140/90 mmHg, fasting glucose 7.0 mmol/L, postprandial glucose 10.0 mmol/L',
    science2: 'Oxygen 95%, temperature 37.5°C, heart rate 100 bpm', scienceNote: 'Not medical diagnosis. Contact a clinician if readings are unusual.',
    download: 'Download guide', downloadBody: 'Anban: senior terminal · Anban Health: monitor simulation and upload · Anban Service: family booking and care tasks · Anban Manager: station administration. Get installers from the official download page.',
    features: 'Key features · Sign in to use', promptTitle: 'Sign in to continue',
    promptBody: feature => `“${feature}” requires sign-in to show personal data. After signing in, you will go straight to that feature without losing your choice.`,
    keepBrowsing: 'Keep browsing', goSignIn: 'Sign in', signIn: 'Phone sign-in',
    footer: 'No personal data shown while signed out · Go straight to your chosen feature after sign-in',
    shotNote: 'Rendered preview · not a real device capture · data from live public APIs',
  },
}

const APPS = {
  anban: {
    zh: { name: '安伴', sub: '智慧养老服务 · 公开浏览', items: ['健康记录', 'AI 语音查数据', '亲情通话'] },
    en: { name: 'Anban', sub: 'Smart Elder Care · Public browsing', items: ['Health records', 'Voice health query', 'Family call'] },
  },
  health: {
    zh: { name: '安伴健康', sub: '智慧养老服务 · 公开浏览', items: ['一键测量并上报', 'AI 语音查血压', '定时自动上报'] },
    en: { name: 'Anban Health', sub: 'Smart Elder Care · Public browsing', items: ['Measure & upload', 'AI voice BP query', 'Scheduled auto upload'] },
  },
  service: {
    zh: { name: '安伴服务', sub: '智慧养老服务 · 公开浏览', items: ['服务预约与下单', '订单列表', '健康记录', '语音查数据', '护理任务', '亲情通话'] },
    en: { name: 'Anban Service', sub: 'Smart Elder Care · Public browsing', items: ['Service booking', 'Order list', 'Health records', 'Voice query', 'Caregiver tasks', 'Family call'] },
  },
  admin: {
    zh: { name: '安伴管家', sub: '公开浏览 · 后台管理需登录', items: ['后台管理'] },
    en: { name: 'Anban Manager', sub: 'Public browsing · Admin requires sign-in', items: ['Admin console'] },
  },
  h5: {
    zh: { name: '安伴服务 H5', sub: '智慧养老服务 · 公开浏览', items: ['服务预约与下单', '订单列表', '健康记录', '语音查数据', '护理任务', '亲情通话'] },
    en: { name: 'Anban Service H5', sub: 'Smart Elder Care · Public browsing', items: ['Service booking', 'Order list', 'Health records', 'Voice query', 'Caregiver tasks', 'Family call'] },
  },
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
.body { padding: 18px 20px 8px; }
.card { background:#fff; border:1px solid #E2E8F0; border-radius:16px; padding:15px 16px; margin-bottom:12px; }
.title { font-size:18px; font-weight:800; color:#0F766E; margin-bottom:6px; }
.txt { font-size:14px; color:#334155; line-height:1.6; margin-top:4px; }
.note { font-size:12px; color:#B45309; background:#FFF7ED; border-radius:8px; padding:6px 9px; margin-top:8px; }
.section { font-size:16px; font-weight:800; color:#0F766E; margin:14px 0 8px; }
.feature { display:flex; align-items:center; justify-content:space-between; border:1px solid #CBD5E1; border-radius:14px; background:#fff; padding:13px 16px; margin-bottom:9px; font-size:17px; font-weight:700; }
.feature span.arrow { color:#64748B; font-size:20px; }
.cta { background:#0F766E; color:#fff; border-radius:14px; text-align:center; padding:14px; font-size:18px; font-weight:800; margin-top:10px; }
.footer { font-size:12px; color:#64748B; text-align:center; padding:10px 20px 24px; line-height:1.6; }
.shot-note { display:inline-block; background:#EEF2F6; color:#475569; border-radius:999px; padding:4px 12px; font-size:12px; margin-bottom:10px; }
.overlay { position:absolute; inset:0; background:rgba(15,23,42,.48); display:flex; align-items:center; justify-content:center; padding:24px; }
.dialog { width:100%; background:#fff; border-radius:20px; padding:22px; box-shadow:0 18px 50px rgba(0,0,0,.18); }
.dialog h3 { margin:0 0 12px; font-size:21px; font-weight:800; color:#0F172A; }
.dialog p { margin:0 0 18px; font-size:16px; line-height:1.65; color:#334155; }
.dialog .actions { display:flex; gap:10px; }
.dialog .btn { flex:1; text-align:center; padding:13px; border-radius:12px; font-size:17px; font-weight:800; }
.dialog .btn.cancel { border:2px solid #0F766E; color:#0F766E; }
.dialog .btn.ok { background:#0F766E; color:#fff; }
`

function pageHtml(appKey, lang, state) {
  const c = COPY[lang]
  const a = APPS[appKey][lang]
  const target = a.items[0]
  return `<!doctype html><html lang="${lang === 'zh' ? 'zh-CN' : 'en'}"><head><meta charset="utf-8"><title>${esc(a.name)}</title><style>${css}</style></head>
<body><div class="phone">
  <div class="hero">
    <div class="brand-row"><img src="${APP_ICON}" alt=""><div><div class="brand-name">${esc(a.name)}</div><div class="brand-sub">${esc(a.sub)}</div></div></div>
    <div class="eyebrow">${esc(lang === 'zh' ? '先浏览，需要时再登录' : 'Browse first, sign in when needed')}</div>
    <div class="eyebrow-sub">${esc(lang === 'zh' ? '无需登录即可浏览公开介绍、服务、健康科普与下载说明。' : 'Browse public introduction, services, health education and download guidance without signing in.')}</div>
  </div>
  <div class="body">
    <div class="shot-note">${esc(c.shotNote)}</div>
    <div class="card"><div class="title">${esc(c.about)}</div><div class="txt">${esc(c.aboutBody)}</div></div>
    <div class="card"><div class="title">${esc(c.service)}</div><div class="txt">${esc(c.serviceBody)}</div></div>
    <div class="card"><div class="title">${esc(c.science)}</div><div class="txt">${esc(c.science1)}</div><div class="txt">${esc(c.science2)}</div><div class="note">${esc(c.scienceNote)}</div></div>
    <div class="card"><div class="title">${esc(c.download)}</div><div class="txt">${esc(c.downloadBody)}</div></div>
    <div class="section">${esc(c.features)}</div>
    ${a.items.map(item => `<div class="feature"><span>${esc(item)}</span><span class="arrow">›</span></div>`).join('')}
    <div class="cta">${esc(c.signIn)}</div>
    <div class="footer">${esc(c.footer)}</div>
  </div>
  ${state === 'prompt' ? `<div class="overlay"><div class="dialog">
    <h3>${esc(c.promptTitle)}</h3>
    <p>${esc(c.promptBody(target))}</p>
    <div class="actions"><div class="btn cancel">${esc(c.keepBrowsing)}</div><div class="btn ok">${esc(c.goSignIn)}</div></div>
  </div></div>` : ''}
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

let n = 1
for (const appKey of ['anban', 'health', 'service', 'admin', 'h5']) {
  for (const state of ['browse', 'prompt']) {
    for (const lang of ['zh', 'en']) {
      const file = `${String(n).padStart(2, '0')}-${appKey}-${state}-${lang}.png`
      const htmlPath = resolve(TMP, file + '.html')
      writeFileSync(htmlPath, pageHtml(appKey, lang, state), 'utf8')
      await shot('file://' + htmlPath, resolve(OUT, file))
      console.log('截图:', file)
      n += 1
    }
  }
}
// 公网 H5 未登录主页浏览器实拍（无会话、无个人数据）
await shot(`${BASE}/app/`, resolve(OUT, '21-h5-public-home-live.png'), 480, 1260)
console.log('截图: 21-h5-public-home-live.png（公网 H5 实拍）')
rmSync(TMP, { recursive: true, force: true })
console.log('先浏览后登录截图完成：20 张渲染示意 + 1 张公网 H5 实拍')
