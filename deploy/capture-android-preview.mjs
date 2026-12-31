#!/usr/bin/env node
/**
 * 补充十三：按 Compose/Material3 视觉令牌 1:1 渲染新界面预览稿并截图。
 * 数据取自公网真实接口；仅作界面确认，不替换下载页 APK。
 */
import { spawn } from 'node:child_process'
import { writeFileSync, mkdirSync, existsSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/android-preview')
const HTML = resolve('docs/android-preview/preview.html')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const previewScreen = process.env.SCREEN || 'home'
mkdirSync(OUT, { recursive: true })
mkdirSync(resolve('docs/android-preview'), { recursive: true })

const api = async (path, options = {}) => {
  for (let attempt = 0; attempt < 4; attempt++) {
    const r = await fetch(BASE + path, { ...options, headers: { 'Content-Type': 'application/json', ...(options.headers || {}) } })
    const json = await r.json()
    if (r.status === 429) {
      await new Promise(resolve => setTimeout(resolve, 3500))
      continue
    }
    return json
  }
  throw new Error('公网接口限流未恢复: ' + path)
}
const login = await api('/api/auth/demo-login', { method: 'POST', body: '{}' })
const token = login.data.accessToken
const headers = { Authorization: `Bearer ${token}` }
const latest = (await api('/api/health/elder/1/latest-blood-pressure', { headers })).data
const records = (await api('/api/health/records?elderUserId=1&limit=8', { headers })).data
const voice = (await api('/api/voice/query', {
  method: 'POST', headers,
  body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 1 }),
})).data

const friendlyTime = s => (s || '').trim().replace('T', ' ').slice(0, 16)
const friendlySource = (s, recordType = null) => s?.startsWith('IOT:')
  ? ({ BLOOD_PRESSURE: '血压计', HEART_RATE: '心率监测', BLOOD_GLUCOSE: '血糖仪', BLOOD_OXYGEN: '血氧仪', BODY_TEMPERATURE: '体温计' }[recordType] || '健康设备')
  : s === 'DEMO' ? '演示记录' : s === 'VOICE' ? '语音记录' : s === 'MANUAL' ? '手动录入' : '健康设备'
const titleOf = t => ({ BLOOD_PRESSURE: '血压', HEART_RATE: '心率', BLOOD_GLUCOSE: '血糖', BLOOD_OXYGEN: '血氧', BODY_TEMPERATURE: '体温' }[t] || '健康记录')
const hasDisplayValue = r => r.recordType === 'BLOOD_PRESSURE' ? r.systolic != null && r.diastolic != null
  : r.recordType === 'HEART_RATE' ? r.heartRate != null
  : r.recordType === 'BLOOD_GLUCOSE' ? r.glucoseValue != null
  : r.recordType === 'BLOOD_OXYGEN' ? r.spo2 != null
  : r.recordType === 'BODY_TEMPERATURE' ? r.temperature != null
  : false
const valueOf = r => r.recordType === 'BLOOD_PRESSURE'
  ? `${r.systolic ?? '-'} / ${r.diastolic ?? '-'} mmHg`
  : r.recordType === 'HEART_RATE' ? `${r.heartRate ?? '-'} 次/分`
  : r.recordType === 'BLOOD_GLUCOSE' ? `${r.glucoseValue ?? '-'} mmol/L`
  : r.recordType === 'BLOOD_OXYGEN' ? `${r.spo2 ?? '-'} %`
  : r.recordType === 'BODY_TEMPERATURE' ? `${r.temperature ?? '-'} ℃`
  : '暂无数值'

const icons = {
  health: '<path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-2 10h-4v4h-2v-4H7v-2h4V7h2v4h4v2z"/>',
  check: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>',
  call: '<path d="M6.62 10.79a15.053 15.053 0 006.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-10.17 0-18-7.83-18-18 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"/>',
  heart: '<path d="M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z"/>',
  mic: '<path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/>',
  chevron: '<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
  back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
  refresh: '<path d="M17.65 6.35A7.958 7.958 0 0012 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0112 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/>',
  monitor: '<path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-7 14c-2.21 0-4-1.79-4-4 0-2.21 4-8 4-8s4 5.79 4 8c0 2.21-1.79 4-4 4z"/>',
  send: '<path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/>',
  graphic: '<path d="M2 12h2v5H2zm4-3h2v8H6zm4-5h2v13h-2zm4 7h2v6h-2zm4-5h2v11h-2z"/>',
}
const ico = (name, size = 28, color = 'currentColor') =>
  `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="${color}" aria-hidden="true">${icons[name]}</svg>`

const seen = new Set()
const recordRows = records
  .filter(hasDisplayValue)
  .filter(r => { const k = [r.recordType, r.measuredAt, r.systolic, r.diastolic, r.heartRate, r.glucoseValue, r.spo2, r.temperature].join('|'); if (seen.has(k)) return false; seen.add(k); return true })
  .map(r => `
  <div class="rec-card">
    <div class="rec-icon" style="background:var(--soft);color:var(--brand)">${ico('heart', 26, '#0F766E')}</div>
    <div class="rec-main">
      <div class="rec-title">${titleOf(r.recordType)}</div>
      <div class="rec-sub">${friendlyTime(r.measuredAt)} · ${friendlySource(r.source, r.recordType)}</div>
    </div>
    <div class="rec-val">${valueOf(r)}</div>
  </div>`).join('\n')

const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=412,initial-scale=1">
<title>Android 新界面预览（Material3 / Compose）</title>
<style>
:root{--brand:#0F766E;--brand2:#14B8A6;--brand-dark:#0B5A54;--ink:#0F172A;--muted:#64748B;--bg:#F4F7F6;--card:#FFFFFF;--line:#DCE7E4;--soft:#E7F5F2;--warn:#B45309;--warn-soft:#FFF3E6}
*{box-sizing:border-box}body{margin:0;background:#e2e8f0;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;color:var(--ink)}
.toolbar{max-width:900px;margin:16px auto;display:flex;gap:10px;align-items:center;flex-wrap:wrap}
.toolbar b{font-size:15px;color:var(--brand-dark)}.toolbar a{text-decoration:none;border:1px solid var(--brand);color:var(--brand);border-radius:999px;padding:6px 14px;font-size:13px;font-weight:700;background:#fff}
.toolbar a.on{background:var(--brand);color:#fff}
.phone{width:412px;height:915px;margin:0 auto;background:var(--bg);overflow:hidden;position:relative;box-shadow:0 18px 48px rgba(15,23,42,.18)}
.statusbar{height:28px;background:var(--brand);color:#fff;display:flex;justify-content:space-between;align-items:center;padding:0 16px;font-size:12px;font-weight:600}
.screen{display:none}.screen.active{display:block}
.hero{background:linear-gradient(135deg,#0F766E,#0D9488 60%,#14B8A6);color:#fff;padding:22px 20px}
.hero-top{display:flex;align-items:center;gap:12px}
.brand-mark{width:48px;height:48px;border-radius:999px;background:rgba(255,255,255,.18);display:grid;place-items:center;flex:none}
.hero h1{font-size:27px;line-height:1.2;margin:0;font-weight:800}
.hero .sub{font-size:15px;opacity:.9;margin-top:2px}
.large-row{margin-top:16px;background:rgba(255,255,255,.14);border-radius:999px;padding:8px 16px;display:flex;align-items:center;gap:8px;font-size:18px;font-weight:700}
.large-row .sp{flex:1}.large-row small{font-size:15px;font-weight:500;opacity:.9}
.switch{width:44px;height:24px;border-radius:12px;background:#fff;position:relative;flex:none}
.switch i{position:absolute;right:3px;top:3px;width:18px;height:18px;border-radius:999px;background:var(--brand)}
.body{padding:20px;display:flex;flex-direction:column;gap:16px}
.card{background:var(--card);border:1px solid var(--line);border-radius:16px;box-shadow:0 2px 14px rgba(15,23,42,.05)}
.status-card{display:flex;align-items:center;gap:12px;padding:16px;background:var(--soft);border:none;font-size:20px;font-weight:600;line-height:1.4}
.section-label{display:flex;align-items:center;gap:10px;font-size:22px;font-weight:700}
.section-label::before{content:"";width:4px;height:22px;border-radius:2px;background:var(--brand2)}
.entry{display:flex;align-items:center;gap:16px;padding:20px;min-height:112px}
.entry .ic{width:56px;height:56px;border-radius:16px;display:grid;place-items:center;flex:none}
.entry .ic.amber{background:var(--warn-soft);color:var(--warn)}
.entry .ic.teal{background:var(--soft);color:var(--brand)}
.entry .txt{flex:1}.entry .t{font-size:27px;font-weight:800;line-height:1.25}.entry .d{font-size:20px;color:var(--muted);margin-top:4px;line-height:1.35}
.foot{text-align:center;color:var(--muted);font-size:15px;padding:8px 0 12px}
.topbar{height:64px;background:var(--card);display:flex;align-items:center;justify-content:space-between;padding:0 8px;border-bottom:1px solid var(--line)}
.topbar .title{font-size:24px;font-weight:800;color:var(--brand-dark)}
.tb-btn{width:56px;height:56px;display:grid;place-items:center;color:var(--brand)}
.latest{padding:20px;background:var(--soft);border:none}
.latest .lab{display:flex;align-items:center;gap:10px;font-size:20px;font-weight:700;color:var(--brand-dark)}
.latest .num{font-size:44px;font-weight:800;color:var(--brand-dark);line-height:1.15;margin-top:12px}
.latest .num small{font-size:20px;font-weight:700;margin-left:8px}
.latest .meta{font-size:18px;margin-top:10px;line-height:1.5}
.latest .src{font-size:16px;color:var(--muted)}
.rec-card{display:flex;align-items:center;gap:14px;padding:16px}
.rec-icon{width:48px;height:48px;border-radius:14px;display:grid;place-items:center;flex:none}
.rec-main{flex:1;min-width:0}.rec-title{font-size:20px;font-weight:700}.rec-sub{font-size:16px;color:var(--muted);margin-top:2px;white-space:nowrap;overflow:hidden}
.rec-val{font-size:20px;font-weight:700;color:var(--brand-dark);white-space:nowrap}
.voice-intro{font-size:20px;color:var(--muted);line-height:1.45}
.mic-wrap{display:flex;flex-direction:column;align-items:center;gap:10px;padding:8px 0}
.mic{width:104px;height:104px;border-radius:999px;background:var(--brand);display:grid;place-items:center}
.mic-btn{background:var(--brand);color:#fff;border:none;border-radius:12px;padding:12px 28px;font-size:22px;font-weight:700;font-family:inherit}
.input{background:#fff;border:1.5px solid var(--line);border-radius:16px;padding:14px 16px;min-height:96px;font-size:20px;line-height:1.5}
.input .ph{color:var(--muted);font-size:16px;margin-bottom:6px}
.big-btn{background:var(--brand-dark);color:#fff;border:none;border-radius:12px;height:68px;display:flex;align-items:center;justify-content:center;gap:10px;font-size:24px;font-weight:800;font-family:inherit}
.hint{font-size:16px;color:var(--muted);text-align:center}
.result{padding:20px;background:var(--soft);border:none}
.result .lab{font-size:20px;font-weight:700;color:var(--brand-dark)}
.result .ans{font-size:20px;font-weight:600;margin-top:10px;line-height:1.5}
.overlay{position:absolute;inset:0;background:rgba(15,23,42,.55);display:none;align-items:center;justify-content:center;padding:24px;z-index:10}
.overlay.show{display:flex}
.dialog{width:100%;background:#fff;border-radius:28px;padding:24px;box-shadow:0 24px 64px rgba(0,0,0,.28)}
.dialog h2{font-size:26px;margin:0 0 12px}.dialog p{font-size:20px;line-height:1.5;margin:0 0 24px;color:var(--ink)}
.dialog .actions{display:flex;justify-content:flex-end;gap:12px}
.btn-out{border:1.5px solid var(--line);background:#fff;color:var(--brand);border-radius:12px;padding:10px 18px;font-size:20px;font-weight:700;font-family:inherit}
.btn-warn{border:none;background:var(--warn);color:#fff;border-radius:12px;padding:10px 18px;font-size:20px;font-weight:700;font-family:inherit}
body.capture .toolbar{display:none}body.capture .phone{margin:0;box-shadow:none}
</style></head><body>
<div class="toolbar"><b>Android 新界面预览 · Material3 / Compose 视觉令牌 1:1</b>
<a href="?screen=home" class="${previewScreen === 'home' ? 'on' : ''}">首页</a>
<a href="?screen=dialog" class="${previewScreen === 'dialog' ? 'on' : ''}">通话防误触弹窗</a>
<a href="?screen=health" class="${previewScreen === 'health' ? 'on' : ''}">健康记录</a>
<a href="?screen=voice" class="${previewScreen === 'voice' ? 'on' : ''}">语音助手</a>
<span style="font-size:12px;color:#64748b">数据来自公网真实接口 · 仅作确认预览，不替换下载页 APK</span></div>
<div class="phone"><div class="statusbar"><span>16:30</span><span>▮▮▮  ᯤ  86%</span></div>

<div class="screen ${previewScreen === 'home' || previewScreen === 'dialog' ? 'active' : ''}">
  <div class="hero">
    <div class="hero-top">
      <div class="brand-mark">${ico('health', 30, '#fff')}</div>
      <div><h1>智慧养老助老机器人</h1><div class="sub">大字适老 · 一键查健康 · 防误触</div></div>
    </div>
    <div class="large-row"><span>大字模式</span><span class="sp"></span><small>已开启</small><span class="switch"><i></i></span></div>
  </div>
  <div class="body">
    <div class="card status-card">${ico('check', 28, '#0F766E')}<span>服务已连接，可以正常使用</span></div>
    <div class="section-label">常用功能</div>
    <div class="card entry"><div class="ic amber">${ico('call', 32, '#B45309')}</div><div class="txt"><div class="t">亲情通话</div><div class="d">点击后需再确认一次，防止误触</div></div>${ico('chevron', 28, '#64748B')}</div>
    <div class="card entry"><div class="ic teal">${ico('heart', 32, '#0F766E')}</div><div class="txt"><div class="t">健康记录</div><div class="d">查看最近血压与健康记录</div></div>${ico('chevron', 28, '#64748B')}</div>
    <div class="card entry"><div class="ic teal">${ico('mic', 32, '#0F766E')}</div><div class="txt"><div class="t">语音助手</div><div class="d">说出来或打字，查最近血压</div></div>${ico('chevron', 28, '#64748B')}</div>
    <div class="foot">关键操作防误触</div>
  </div>
  <div class="overlay ${previewScreen === 'dialog' ? 'show' : ''}">
    <div class="dialog"><h2>要给家人打电话吗？</h2><p>这是通话入口占位，不会真的拨通电话。确认后仅展示防误触提示。</p>
    <div class="actions"><button class="btn-out">先不打了</button><button class="btn-warn">确认拨打</button></div></div>
  </div>
</div>

<div class="screen ${previewScreen === 'health' ? 'active' : ''}">
  <div class="topbar"><div class="tb-btn">${ico('back', 30, '#0F766E')}</div><div class="title">健康记录</div><div class="tb-btn">${ico('refresh', 28, '#0F766E')}</div></div>
  <div class="body">
    <div class="card latest">
      <div class="lab">${ico('monitor', 30, '#0F766E')}<span>最近一次血压</span></div>
      <div class="num">${latest.systolic} / ${latest.diastolic}<small>mmHg</small></div>
      <div class="meta">测量时间：${friendlyTime(latest.measuredAt)}</div>
      <div class="src">来源：${friendlySource(latest.source, latest.recordType)}</div>
    </div>
    <div class="section-label">历史记录</div>
    ${recordRows}
  </div>
</div>

<div class="screen ${previewScreen === 'voice' ? 'active' : ''}">
  <div class="topbar"><div class="tb-btn">${ico('back', 30, '#0F766E')}</div><div class="title">语音助手</div><div class="tb-btn"></div></div>
  <div class="body">
    <div class="voice-intro">说出「帮我查一下上次量的血压」，或直接打字查询</div>
    <div class="mic-wrap"><div class="mic">${ico('mic', 52, '#fff')}</div><button class="mic-btn">点我说话</button></div>
    <div class="input"><div class="ph">也可以直接输入查询内容</div>帮我查一下上次量的血压</div>
    <div class="big-btn">${ico('send', 24, '#fff')}<span>查询并播报</span></div>
    <div class="hint">查询已完成，并已为您读出结果</div>
    <div class="card result"><div class="lab">查询结果</div><div class="ans">${voice.answer}</div></div>
  </div>
</div>
</div>
<script>
const q = new URLSearchParams(location.search);
const s = q.get('screen') || 'home';
if (q.get('capture') === '1') document.body.classList.add('capture');
const screens = document.querySelectorAll('.screen');
const overlay = document.querySelector('.overlay');
screens.forEach(el => el.classList.remove('active'));
overlay.classList.remove('show');
if (s === 'home' || s === 'dialog') screens[0].classList.add('active');
if (s === 'health') screens[1].classList.add('active');
if (s === 'voice') screens[2].classList.add('active');
if (s === 'dialog') overlay.classList.add('show');
document.querySelectorAll('.toolbar a').forEach(a => a.classList.toggle('on', a.getAttribute('href') === '?screen=' + s));
</script>
</body></html>`

writeFileSync(HTML, html, 'utf8')
console.log('预览稿已生成:', HTML)
console.log('公网真实数据:', voice.answer)

const screens = ['home', 'dialog', 'health', 'voice']
const captureList = (process.env.CAPTURE || screens.join(',')).split(',')
for (const s of captureList) {
  const i = screens.indexOf(s)
  const png = resolve(OUT, `${String(i + 1).padStart(2, '0')}-${s}.png`)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
    `--user-data-dir=/tmp/eldercare-android-preview-${s}-${Date.now()}`,
    '--window-size=412,915', `--screenshot=${png}`,
    `file://${HTML}?screen=${s}&capture=1`,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`截图失败 ${s}: ${code}`)))
  })
  console.log('截图:', png)
}
