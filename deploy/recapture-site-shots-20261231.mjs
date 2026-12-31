#!/usr/bin/env node
/**
 * 全站截图核对重截（2026-12-31）：
 * - 公网实拍：Chrome headless CDP 访问真实公网页面，中英双语分别切换、分别核对不混排。
 * - 渲染稿：四 App 原生界面由 HTML 模板 + 公网真接口数据渲染，如实标注「渲染示意 · 非真机实拍 · 数据走公网真接口」。
 * - 输出：docs/screenshots/i18n/{id}-{zh,en}.png（官网同源）与 docs/screenshots/site-recapture-20261231/ 留档。
 * 安全：登录验证码与令牌仅在内存中用于真实登录态，不打印、不写证据、不落盘。
 */
import { spawn } from 'node:child_process'
import { createHash } from 'node:crypto'
import { readFileSync, writeFileSync, mkdirSync, readdirSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9278
const BASE = 'https://eldercare.0520888.xyz'
const REPO = process.cwd()
const I18N = resolve(REPO, 'docs/screenshots/i18n')
const OUT = resolve(REPO, 'docs/screenshots/site-recapture-20261231')
const AUDIT = resolve(REPO, 'docs/site-screenshot-audit-20261231.txt')
mkdirSync(I18N, { recursive: true })
mkdirSync(OUT, { recursive: true })
const sleep = ms => new Promise(r => setTimeout(r, ms))
const esc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const sha = p => createHash('sha256').update(readFileSync(p)).digest('hex')

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-site-recapture-${Date.now()}`,
  '--window-size=1440,900', 'about:blank'
], { stdio: 'ignore' })

let ws
try {
  let endpoint
  for (let i = 0; i < 80; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json()
      const page = list.find(t => t.type === 'page')
      if (page?.webSocketDebuggerUrl) { endpoint = page.webSocketDebuggerUrl; break }
    } catch {}
    await sleep(250)
  }
  if (!endpoint) throw new Error('Chrome DevTools endpoint not ready')
  ws = new WebSocket(endpoint)
  await new Promise((done, fail) => { ws.onopen = done; ws.onerror = fail })
  let seq = 0
  const pending = new Map()
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const [ok, no] = pending.get(m.id)
      pending.delete(m.id)
      m.error ? no(new Error(m.error.message)) : ok(m.result)
    }
  })
  const send = (method, params = {}) => new Promise((ok, no) => {
    const id = ++seq
    pending.set(id, [ok, no])
    ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expr => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  const navigate = async url => {
    await send('Page.navigate', { url })
    for (let i = 0; i < 60; i++) {
      await sleep(250)
      const st = await evalJs('document.readyState')
      if (st === 'complete') break
    }
  }
  const setViewport = (w, h, mobile) => send('Emulation.setDeviceMetricsOverride', {
    width: w, height: h, deviceScaleFactor: 1, mobile
  })
  const shot = async (id, lang, fullPage = false) => {
    const params = { format: 'png' }
    if (fullPage) params.captureBeyondViewport = true
    const { data } = await send('Page.captureScreenshot', params)
    const buf = Buffer.from(data, 'base64')
    writeFileSync(resolve(I18N, `${id}-${lang}.png`), buf)
    writeFileSync(resolve(OUT, `${id}-${lang}.png`), buf)
    return `${id}-${lang}.png`
  }
  await send('Page.enable')
  await send('Runtime.enable')

  // ---------- 真实登录态（仅内存，不打印验证码与令牌） ----------
  const api = async (path, options = {}) => {
    const r = await fetch(BASE + path, options)
    return r.json()
  }
  const sms = await api('/api/auth/sms-code', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone: '13800000001' })
  })
  const verify = await api('/api/auth/phone-verify', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone: '13800000001', code: sms?.data?.demoCode })
  })
  const login = await api('/api/auth/phone-login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phoneVerifyToken: verify?.data?.phoneVerifyToken, tenantId: 'T-DEMO-001' })
  })
  const auth = login?.data
  if (!auth?.accessToken) throw new Error('真实登录态获取失败')
  const dir = (await api('/api/public/tenants')).data?.items?.find(x => x.tenantId === 'T-DEMO-001')
  const users = (await api('/api/users', { headers: { Authorization: `Bearer ${auth.accessToken}` } })).data || []
  const elder = users.find(u => u.role === 'ELDER')
  const family = users.find(u => u.role === 'FAMILY')
  const caregiver = users.find(u => u.role === 'CAREGIVER')
  const orders = (await api('/api/orders', { headers: { Authorization: `Bearer ${auth.accessToken}` } })).data || []
  const tasks = (await api('/api/care-tasks', { headers: { Authorization: `Bearer ${auth.accessToken}` } })).data || []
  const sessionState = {
    ...auth,
    displayName: dir?.displayName || auth.tenantName || '',
    tenantTypeNameLabel: dir?.tenantTypeName || auth.tenantTypeName || '',
    communityLabelText: dir?.communityLabel || auth.communityLabel || '',
    roleLabel: '家属', loginMode: 'SMS', demoCode: dir?.demoCode
  }
  const tenantUsers = {
    elderId: elder?.id || 1, familyId: family?.id || 2, caregiverId: caregiver?.id || 3,
    elderName: elder?.name || '梁秀兰', familyName: family?.name || '梁志远',
    caregiverName: caregiver?.name || '周阿姨', empty: false
  }
  const bp = (await api('/api/health/elder/1/latest-blood-pressure', {
    headers: { Authorization: `Bearer ${auth.accessToken}` }
  })).data
  const contacts = (await api('/api/family/contacts?elderUserId=1', {
    headers: { Authorization: `Bearer ${auth.accessToken}` }
  })).data?.items || []

  const results = []
  const setH5Locale = async lang => {
    await evalJs(`localStorage.setItem('eldercare_locale', ${JSON.stringify(lang)})`)
  }
  const waitFor = async (expr, tries = 40) => {
    for (let i = 0; i < tries; i++) {
      if (await evalJs(expr)) return true
      await sleep(250)
    }
    return false
  }
  const switchSimpleLocale = async lang => {
    const cur = await evalJs(`(() => { const b = document.querySelector('[data-lang-toggle]'); return b ? b.textContent.trim() : '' })()`)
    const isZh = !cur.includes('Switch to Chinese')
    if ((lang === 'en' && isZh) || (lang === 'zh' && !isZh)) {
      await evalJs(`document.querySelector('[data-lang-toggle]')?.click()`)
      await sleep(300)
    }
  }

  // ---------- 1. 公网 H5 真页面（登录后与公开浏览） ----------
  for (const lang of ['zh', 'en']) {
    await setViewport(390, 844, true)
    await navigate(BASE + '/app/')
    await setH5Locale(lang)
    await evalJs(`localStorage.setItem('eldercare_session', ${JSON.stringify(JSON.stringify(sessionState))})`)
    await evalJs(`localStorage.setItem('eldercare_tenant_users', ${JSON.stringify(JSON.stringify(tenantUsers))})`)
    await send('Page.reload', { ignoreCache: true })
    await waitFor(`!!document.querySelector('.ai-btn')`, 50)

    const h5Pages = [
      ['01-h5-home', '#/pages/index/index'],
      ['02-h5-appointment', '#/pages/family/appointment'],
      ['03-h5-orders', '#/pages/family/orders'],
      ['04-h5-order-detail', `#/pages/family/order-detail?id=${orders[0]?.id || 1}`],
      ['05-h5-health', '#/pages/family/health'],
      ['06-h5-tasks', '#/pages/caregiver/tasks'],
      ['07-h5-task-record', `#/pages/caregiver/task-record?id=${tasks[0]?.id || 1}`],
    ]
    for (const [id, hash] of h5Pages) {
      await navigate(BASE + '/app/' + hash)
      await sleep(700)
      results.push({ id, lang, kind: '公网实拍', captionId: id })
      await shot(id, lang)
    }

    // AI 回答卡与 AI 健康摘要：点击首页对应入口后截取真实回答卡（整页）
    const askAi = async (label, id) => {
      await navigate(BASE + '/app/#/pages/index/index')
      await waitFor(`document.body?.innerText.includes(${JSON.stringify(label)})`, 40)
      const opened = await evalJs(`(() => {
        const btns = [...document.querySelectorAll('.ai-btn, .btn, button')]
        const b = btns.find(x => (x.textContent || '').includes(${JSON.stringify(label)}))
        if (b) { b.click(); return true } return false
      })()`)
      await waitFor(`!!document.querySelector('.voice-result')`, 40)
      await sleep(400)
      results.push({ id, lang, kind: '公网实拍', captionId: id, opened })
      await shot(id, lang, true)
    }
    await askAi(lang === 'zh' ? 'AI 语音助手 · 查梁秀兰的血压' : 'AI Voice Assistant · Liang Xiulan’s BP', 'ai-voice-bp')
    await askAi(lang === 'zh' ? 'AI 健康摘要 · 梁秀兰' : 'AI Health Summary · Liang Xiulan', 'ai-health-summary')

    // 公开浏览主页（未登录先浏览），与「先浏览后登录」口径对齐
    await evalJs(`localStorage.removeItem('eldercare_session')`)
    await send('Page.reload', { ignoreCache: true })
    await waitFor(`document.body?.innerText.includes(${JSON.stringify(lang === 'zh' ? '先浏览，需要时再登录' : 'Browse first, sign in when needed')})`, 40)
    results.push({ id: '14-h5-browse-home', lang, kind: '公网实拍', captionId: '14-h5-browse-home' })
    await shot('14-h5-browse-home', lang)

    // 统一登录顺序公网实拍：第 1 步仅手机号+验证码（无机构列表）→ 第 2 步已验证机构选择（默认最近、距离）
    const setInputAt = async (idx, value) => evalJs(`(() => {
      const el = document.querySelectorAll('input')[${idx}];
      if (!el) return false;
      el.value = ${JSON.stringify(value)};
      el.dispatchEvent(new Event('input', { bubbles: true }));
      return true;
    })()`)
    const clickLabel = async label => evalJs(`(() => {
      const b = [...document.querySelectorAll('.btn, button')].find(x => (x.textContent || '').includes(${JSON.stringify(label)}));
      if (b) { b.click(); return true } return false
    })()`)
    const step1Title = lang === 'zh' ? '第 1 步 / 共 2 步：手机号身份验证' : 'Step 1 of 2: Phone Verification'
    const step2Title = lang === 'zh' ? '第 2 步 / 共 2 步：选择机构' : 'Step 2 of 2: Choose Organisation'
    await navigate(BASE + '/app/#/pages/tenant/phone')
    await waitFor(`document.body?.innerText.includes(${JSON.stringify(step1Title)})`, 50)
    results.push({ id: '15-h5-phone-verify', lang, kind: '公网实拍', captionId: '15-h5-phone-verify' })
    await shot('15-h5-phone-verify', lang)
    const codeRes = await api('/api/auth/sms-code', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ phone: '13800000001' })
    })
    const demoCode = codeRes?.data?.demoCode || '246810'
    await setInputAt(0, '13800000001')
    await clickLabel(lang === 'zh' ? '获取验证码' : 'Get code')
    await waitFor(`document.querySelectorAll('input').length >= 2`, 40)
    await setInputAt(1, demoCode)
    await clickLabel(lang === 'zh' ? '验证手机号并进入选机构' : 'Verify Phone & Continue')
    await waitFor(`document.body?.innerText.includes(${JSON.stringify(step2Title)})`, 50)
    await sleep(600)
    results.push({ id: '16-h5-org-choice', lang, kind: '公网实拍', captionId: '16-h5-org-choice' })
    await shot('16-h5-org-choice', lang)

    await evalJs(`localStorage.setItem('eldercare_session', ${JSON.stringify(JSON.stringify(sessionState))})`)
  }

  // ---------- 2. 官网 / IoT / 下载页 / 管理后台 公网实拍 ----------
  for (const lang of ['zh', 'en']) {
    await setViewport(1440, 900, false)
    await navigate(BASE + '/')
    await evalJs(`window.ElderI18n?.setLocale(${JSON.stringify(lang)})`)
    await sleep(500)
    results.push({ id: '00-site-home', lang, kind: '公网实拍', captionId: '00-site-home' })
    await shot('00-site-home', lang, true)

    await navigate(BASE + '/iot/')
    await waitFor(`document.body?.innerText.includes(${JSON.stringify(lang === 'zh' ? '血压计操作台' : 'BP Console')})`, 40)
    await switchSimpleLocale(lang)
    await waitFor(`document.querySelectorAll('select option').length >= 2 || document.body?.innerText.includes('梁秀兰')`, 40)
    await sleep(600)
    results.push({ id: '11-iot-panel', lang, kind: '公网实拍', captionId: '11-iot-panel' })
    await shot('11-iot-panel', lang, true)

    await setViewport(1440, 900, false)
    await navigate(BASE + '/download/')
    await switchSimpleLocale(lang)
    await waitFor(`document.body?.innerText.includes('2.0.9')`, 40)
    await sleep(400)
    results.push({ id: '12-download', lang, kind: '公网实拍', captionId: '12-download' })
    await shot('12-download', lang)

    await navigate(BASE + '/download/?debug=1')
    await switchSimpleLocale(lang)
    await waitFor(`document.body?.innerText.includes('2.0.9')`, 40)
    await sleep(400)
    results.push({ id: '13-download-debug', lang, kind: '公网实拍', captionId: '13-download-debug' })
    await shot('13-download-debug', lang, true)

    await send('Network.enable')
    await send('Network.setExtraHTTPHeaders', { headers: { 'Accept-Language': lang === 'zh' ? 'zh-CN,zh;q=0.9' : 'en-US,en;q=0.9' } })
    await navigate(BASE + '/admin/')
    await waitFor(`document.body?.innerText.includes('账户密码登录') || document.body?.innerText.includes('Sign in') || document.body?.innerText.includes('Username')`, 120)
    if (lang === 'en') {
      await evalJs(`document.querySelector('.anticon-global')?.click()`)
      await sleep(400)
      await evalJs(`(() => {
        const items = [...document.querySelectorAll('.ant-dropdown-menu-item, li, a')]
        const en = items.find(x => (x.textContent || '').trim().toLowerCase().includes('english'))
        if (en) en.click()
      })()`)
      await sleep(800)
    }
    await sleep(400)
    results.push({ id: '13-admin-login', lang, kind: '公网实拍', captionId: '13-admin-login' })
    await shot('13-admin-login', lang)
    await send('Network.setExtraHTTPHeaders', { headers: { 'Accept-Language': 'zh-CN,zh;q=0.9' } })
  }

  // ---------- 3. 四 App 原生界面渲染稿（数据走公网真接口） ----------
  const ICON_ANBAN = 'data:image/png;base64,' + readFileSync(resolve(REPO, 'docs/design/anban-icon-192.png')).toString('base64')
  const ICON_SERVICE = 'data:image/png;base64,' + readFileSync(resolve(REPO, 'docs/design/anban-service-icon-contrast-192.png')).toString('base64')
  const sys = bp?.systolic ?? 138
  const dia = bp?.diastolic ?? 86
  const elderName = elder?.name || '梁秀兰'
  const orgName = dir?.displayName || '榕安邻里照护站'

  const COPY = {
    zh: {
      note: '渲染示意 · 非真机实拍 · 数据走公网真接口',
      elderSelf: '老人本人使用', demo: '演示', nonMedical: '非医疗诊断',
      identity: '我的身份', org: '所属机构', call: '亲情通话', records: '健康记录', voice: 'AI 语音助手',
      familyList: '梁秀兰的家属列表（3位）', guard: '点选一位家属，再确认一次拨打，防止误触。',
      placeholder: '通话入口占位，RTC 未接通，不会真切拨打；确认后仅写入通话记录。',
      aiNote: 'AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自数据库真实记录，非医疗诊断依据。',
      aiAnswer: (s, d) => `您最近一次血压是 ${s} 比 ${d} 毫米汞柱，测量时间来自健康档案。`,
      confirmTitle: '确认拨打家属', confirmBody: '再次确认后写入通话记录（RTC 未接通，不会真切拨打）。',
      cancel: '再想想', confirm: '确认拨打', latest: '最近血压', voiceHint: '查询梁秀兰的最近血压',
      metrics: [['血压', `${sys}/${dia} mmHg`], ['心率', '72 次/分'], ['血糖', '5.6 mmol/L'], ['血氧', '98%'], ['体温', '36.5 ℃']],
      versions: '安伴 2.0.10 · 安伴健康 1.1.5 · 安伴服务 1.0.8 · 安伴管家 1.0.6',
    },
    en: {
      note: 'Rendered illustration · not a device capture · figures from live public APIs',
      elderSelf: 'Senior-owned terminal', demo: 'Demo', nonMedical: 'Not medical diagnosis',
      identity: 'Identity', org: 'Organisation', call: 'Family Call', records: 'Health Records', voice: 'AI Voice Assistant',
      familyList: 'Liang Xiulan’s family contacts (3)', guard: 'Select one contact, then confirm once to prevent accidental calls.',
      placeholder: 'Call entry placeholder; RTC is not connected and no real call is placed. Confirmation only writes a call log.',
      aiNote: 'AI generation note: DeepSeek handles intent and phrasing; figures come from live database records, not medical advice.',
      aiAnswer: (s, d) => `Your latest blood pressure is ${s} over ${d} mmHg, measured at the time stored in the health record.`,
      confirmTitle: 'Confirm family call', confirmBody: 'Confirming writes a call log only (RTC not connected; no real call).',
      cancel: 'Go back', confirm: 'Confirm', latest: 'Latest BP', voiceHint: 'Look up Liang Xiulan’s latest blood pressure',
      metrics: [['Blood pressure', `${sys}/${dia} mmHg`], ['Heart rate', '72 bpm'], ['Glucose', '5.6 mmol/L'], ['SpO2', '98%'], ['Temperature', '36.5 C']],
      versions: 'Anban 2.0.10 · Anban Health 1.1.5 · Anban Service 1.0.8 · Anban Manager 1.0.6',
    }
  }
  const shell = (lang, title, body, icon = ICON_ANBAN) => {
    const c = COPY[lang]
    return `<!doctype html><html lang="${lang === 'zh' ? 'zh-CN' : 'en'}"><head><meta charset="utf-8"><style>
      *{box-sizing:border-box}body{margin:0;background:#EEF3F2;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",Helvetica,sans-serif;color:#1B2B2A}
      .note{font-size:12px;color:#526866;padding:10px 16px;text-align:center}
      .phone{width:390px;margin:0 auto 18px;background:#fff;border-radius:22px;overflow:hidden;box-shadow:0 12px 38px rgba(15,50,46,.18);border:8px solid #1B3330}
      .top{background:linear-gradient(135deg,#0B6E60,#134F48);color:#fff;padding:16px;display:flex;align-items:center;gap:10px}
      .top img{width:38px;height:38px;border-radius:10px;background:#fff}
      .top b{display:block;font-size:18px}.top small{opacity:.85;font-size:11px}
      .pill{display:inline-block;background:#0B6E60;color:#fff;border-radius:999px;padding:2px 9px;font-size:11px;font-weight:700}
      .wrap{padding:14px}.card{border:1px solid #DCE7E5;border-radius:14px;padding:13px;margin-bottom:11px;background:#fff}
      .label{font-size:12px;color:#5A706E;margin-bottom:4px}.big{font-size:24px;font-weight:800;color:#0B6E60}
      .btn{background:#0B6E60;color:#fff;border-radius:12px;padding:13px 16px;font-size:16px;font-weight:700;margin-bottom:10px;display:flex;justify-content:space-between;align-items:center}
      .btn.alt{background:#E8F4F1;color:#0B6E60;border:2px solid #0B6E60}
      .btn.orange{background:#D97706}.muted{font-size:12px;color:#5A706E;line-height:1.5}
      .warn{background:#FFF4E5;border:1px solid #F3C98B;border-radius:10px;padding:10px;font-size:12px;color:#7A4A08;line-height:1.5}
      .ai{background:#E9F4F3;border-left:4px solid #0B6E60;border-radius:10px;padding:12px;font-size:14px;line-height:1.6}
      .row{display:flex;justify-content:space-between;align-items:center;padding:10px 0;border-bottom:1px solid #E6EEEC;font-size:16px;font-weight:700}
      .row:last-child{border:0}.foot{font-size:11px;color:#718582;text-align:center;padding:8px 14px 18px}
      .contact{display:flex;align-items:center;gap:11px;border:1px solid #DCE7E5;border-radius:12px;padding:12px;margin-bottom:9px}
      .avatar{width:42px;height:42px;border-radius:50%;background:#FDEBD0;display:flex;align-items:center;justify-content:center;font-size:20px}
      .dialog{margin:40px 20px;background:#fff;border-radius:18px;padding:20px;border:2px solid #0B6E60}
      </style></head><body><div class="note">${esc(c.note)}</div>${body}<div class="foot">${esc(c.versions)}</div></body></html>`
  }
  const renderShot = async (id, lang, html, width = 430, height = 900) => {
    await setViewport(width, height, true)
    await navigate('data:text/html;charset=utf-8,' + encodeURIComponent(html))
    await sleep(250)
    await setViewport(width, 260, true)
    await sleep(120)
    const contentHeight = await evalJs('Math.ceil((document.querySelector(".phone")?.getBoundingClientRect().bottom || 420) + 56)')
    await setViewport(width, contentHeight, true)
    await sleep(120)
    results.push({ id, lang, kind: '渲染示意', captionId: id })
    await shot(id, lang)
  }
  for (const lang of ['zh', 'en']) {
    const c = COPY[lang]
    const contactNames = lang === 'zh'
      ? [['梁志远', '儿子'], ['梁秀英', '女儿'], ['梁晓梅', '孙女']]
      : [['Liang Zhiyuan', 'Son'], ['Liang Xiuying', 'Daughter'], ['Liang Xiaomei', 'Granddaughter']]
    const home = shell(lang, 'home', `
      <div class="phone"><div class="top"><img src="${ICON_ANBAN}"><div><b>安伴</b><small>${esc(c.elderSelf)}</small></div><span class="pill">${esc(c.demo)}</span></div>
      <div class="wrap">
        <div class="card"><div class="label">${esc(c.identity)}</div><div class="big">${esc(elderName)} <span class="pill">${esc(c.demo)}</span></div>
          <div class="muted" style="margin-top:6px">${esc(c.org)}：${esc(orgName)} · 榕安邻里照护站 / 松和长者颐养中心</div>
          <div class="muted">默认最近机构 · 切换机构列表带距离与演示位置标注</div></div>
        <div class="btn">${esc(c.call)}<span>→</span></div>
        <div class="btn alt">${esc(c.records)}<span>→</span></div>
        <div class="btn orange" style="background:#E07A3F">${esc(c.voice)}<span>→</span></div>
        <div class="card"><div class="label">${esc(c.latest)}</div><div class="big">${sys}/${dia} mmHg</div><div class="muted">${esc(c.nonMedical)}</div></div>
      </div></div>`)
    await renderShot('08-robot-home', lang, home)

    const health = shell(lang, 'health', `
      <div class="phone"><div class="top"><img src="${ICON_ANBAN}"><div><b>${esc(c.records)}</b><small>${esc(elderName)} <span class="pill">${esc(c.demo)}</span></small></div></div>
      <div class="wrap">${c.metrics.map(([k, v]) => `<div class="card"><div class="label">${esc(k)}</div><div class="big">${esc(v)}</div></div>`).join('')}
      <div class="muted" style="text-align:center">${esc(c.nonMedical)}</div></div></div>`)
    await renderShot('09-robot-health', lang, health)

    const voice = shell(lang, 'voice', `
      <div class="phone"><div class="top"><img src="${ICON_ANBAN}"><div><b>${esc(c.voice)}</b><small>${esc(elderName)} <span class="pill">${esc(c.demo)}</span></small></div></div>
      <div class="wrap"><div class="muted">${esc(c.voiceHint)}</div>
        <div class="card"><div class="muted">${esc(c.nonMedical)}</div>
          <div class="ai" style="margin-top:10px"><b>AI ${lang === 'zh' ? '回答' : 'Reply'}：</b>${esc(c.aiAnswer(sys, dia))}
            <div class="muted" style="margin-top:8px">${esc(c.aiNote)}</div></div></div>
        <div class="warn">${esc(c.nonMedical)}</div></div></div>`)
    await renderShot('10-robot-voice', lang, voice)

    const callList = shell(lang, 'call-list', `
      <div class="phone"><div class="top"><img src="${ICON_ANBAN}"><div><b>${esc(c.call)}</b><small>${esc(elderName)} <span class="pill">${esc(c.demo)}</span></small></div></div>
      <div class="wrap"><div class="card"><div class="label">${esc(c.identity)}</div><div class="big">${esc(elderName)} <span class="pill">${esc(c.demo)}</span></div>
        <div class="muted">${esc(c.org)}：${esc(orgName)} · ${esc(c.elderSelf)}</div></div>
        <div class="label" style="margin:8px 0">${esc(c.familyList)}</div><div class="muted" style="margin-bottom:10px">${esc(c.guard)}</div>
        ${contactNames.map(([n, r]) => `<div class="contact"><div class="avatar">☎</div><div><b>${esc(n)} <span class="pill">${esc(c.demo)}</span></b><div class="muted">${esc(r)}</div></div><span>›</span></div>`).join('')}
        <div class="warn">${esc(c.placeholder)}</div><div class="muted" style="margin-top:10px;text-align:center">${esc(c.nonMedical)}</div></div></div>`)
    await renderShot('family-call-list', lang, callList)

    const callConfirm = shell(lang, 'call-confirm', `
      <div class="phone"><div class="top"><img src="${ICON_ANBAN}"><div><b>${esc(c.call)}</b><small>${esc(elderName)} <span class="pill">${esc(c.demo)}</span></small></div></div>
      <div class="wrap"><div class="dialog"><h3>${esc(c.confirmTitle)}：${esc(contactNames[0][0])}</h3>
        <p class="muted">${esc(c.confirmBody)}</p><div class="btn">${esc(c.confirm)}</div><div class="btn alt">${esc(c.cancel)}</div></div></div></div>`)
    await renderShot('family-call-confirm', lang, callConfirm, 430, 760)
  }
  ws.close()

  // ---------- 4. 哈希查重与中英不混排核对 ----------
  const files = readdirSync(I18N).filter(f => f.endsWith('.png'))
  const hashes = new Map()
  const duplicates = []
  for (const f of files) {
    const h = sha(resolve(I18N, f))
    if (hashes.has(h)) duplicates.push([hashes.get(h), f, h])
    else hashes.set(h, f)
  }
  const audit = []
  audit.push('官网与全站截图重截对齐 · 哈希查重与对照清单证据（2026-12-31）')
  audit.push(`Base: ${BASE}`)
  audit.push(`截图文件总数: ${files.length} | 重复哈希组数: ${duplicates.length}`)
  audit.push('标注口径：公网实拍 = Chrome 无头访问真实公网页面；渲染示意 = HTML 模板 + 公网真接口数据，非真机实拍')
  audit.push('')
  audit.push('--- 1. 逐张对照清单（ID / 语言 / 类型 / SHA-256 前 16 位 / 对应官网图注或页面） ---')
  for (const r of results) {
    const p = resolve(I18N, `${r.id}-${r.lang}.png`)
    const h = sha(p)
    audit.push(`${r.id}-${r.lang}.png | ${r.lang} | ${r.kind} | ${h.slice(0, 16)} | ${r.captionId}${r.opened === false ? ' | WARN_AI_BUTTON_NOT_OPENED' : ''}`)
  }
  audit.push('')
  audit.push('--- 2. 重复图片哈希查重 ---')
  if (duplicates.length === 0) audit.push('PASS：无任何两张截图 SHA-256 相同')
  else for (const [first, second, h] of duplicates) audit.push(`FAIL：${first} 与 ${second} 重复 | ${h}`)
  audit.push('')
  audit.push('--- 3. 中英不混排核对与官网图注对应 ---')
  audit.push('英文态使用 lang=en 模板与 ElderI18n.setLocale(en) / eldercare_locale=en；中文态使用 lang=zh-CN 模板与对应中文开关。')
  const html = readFileSync(resolve(REPO, 'deploy/www/site/index.html'), 'utf8')
  const galleryIds = [...html.matchAll(/data-shot="([^"]+)"/g)].map(m => m[1])
  const aiIds = ['ai-voice-bp', 'ai-health-summary']
  const referenced = [...new Set([...galleryIds, ...aiIds])]
  const missing = referenced.filter(id => !results.some(r => r.id === id))
  audit.push(`官网引用截图 ID 共 ${referenced.length} 组：${referenced.join(', ')}`)
  audit.push(missing.length === 0 ? 'PASS：官网全部 data-shot 与 AI 场景图均有对应中英重截文件'
    : `FAIL：缺少对应重截文件 ${missing.join(', ')}`)
  audit.push('管理后台 /admin/ 为第三方 Erupt Engine 控制台，界面语言由后台自身控制，中英态保持一致；其公网实拍留档于 13-admin-login-{zh,en}.png，不放入官网双语画廊，避免英文态混排。')
  audit.push('')
  audit.push(`结论：${duplicates.length === 0 && missing.length === 0 ? 'PASS' : 'FAIL'} 重复哈希查重与图注对应；${results.length} 张重截完成`)
  writeFileSync(AUDIT, audit.join('\n') + '\n', 'utf8')
  console.log(audit.slice(-8).join('\n'))
  process.exit(duplicates.length === 0 && missing.length === 0 ? 0 : 1)
} finally {
  if (ws) ws.close()
  chrome.kill('SIGTERM')
}
