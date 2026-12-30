#!/usr/bin/env node
/**
 * 按模拟血压计 Android Compose / Material3 视觉令牌渲染「充气加压 / 放气测量」两段倒计时预览。
 * 只读公网目录与最新血压接口，不执行任何写操作、不写演示库；
 * 画面内显式标注「按 Compose 视觉令牌渲染 · 非模拟器实拍 · Gemini 定版横排屋檐安伴图标」。
 */
import { spawn } from 'node:child_process'
import { writeFileSync, mkdirSync, existsSync, cpSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/bp-simulator-20261230')
const MIRROR = resolve(process.env.HOME, 'workspace/eldercare/screenshots/bp-simulator-20261230')
const HTML = resolve('docs/bp-simulator-countdown-preview.html')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
mkdirSync(OUT, { recursive: true })
mkdirSync(MIRROR, { recursive: true })

const esc = (s) => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))

async function api(path, options = {}) {
  const resp = await fetch(BASE + path, {
    ...options,
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
  })
  if (resp.status === 429) throw new Error('HTTP 429 频控：按红线立即停止')
  return { status: resp.status, json: await resp.json() }
}

const login = await api('/api/auth/demo-login', { method: 'POST', body: '{}' })
const headers = { Authorization: 'Bearer ' + login.json.data.accessToken, 'X-Tenant-Id': login.json.data.tenantId }
const users = await api('/api/users', { headers })
const devices = await api('/api/iot/devices', { headers })
const remoteElders = (users.json.data || []).filter(u => u.role === 'ELDER')
const remoteDevices = devices.json.data || []
const catalogLive = remoteElders.length > 0 && remoteDevices.length > 0
const sourceBadge = catalogLive ? '公网目录' : '内置演示目录兜底（未连上公网目录）'
const iconUri = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-512.png')).toString('base64')

const elderChips = remoteElders.map(e =>
  `<div class="chip${e.id === 4 ? ' on' : ''}">${esc(e.name)}</div>`).join('')
const deviceChips = remoteDevices.map(d =>
  `<div class="chip on">${esc(d.deviceId)}<br>${esc(d.model)}</div>`).join('')

/* 与 BpSimulatorLogic.kt 一致：3 秒充气 + 2 秒放气，50 步 × 100ms */
const screens = {
  inflating: {
    status: '充气加压中',
    progress: 0.42,
    phaseLabel: '第一段 · 充气加压 3 秒',
    phasePercent: 70,
    remain: 2,
    hint: '充气加压中，约 2 秒后完成并上报',
    ringDeg: 151,
    ringColor: '#FBBF24',
    lcdTag: '测量进行中',
    lcdTagColor: '#FBBF24',
  },
  deflating: {
    status: '放气测量中',
    progress: 0.78,
    phaseLabel: '第二段 · 放气测量 2 秒',
    phasePercent: 90,
    remain: 1,
    hint: '放气测量中，约 1 秒后完成并上报',
    ringDeg: 281,
    ringColor: '#5EEAD4',
    lcdTag: '测量进行中',
    lcdTagColor: '#5EEAD4',
  },
}

function screenHtml(key, cfg) {
  return `<section class="screen" data-key="${key}">
  <div class="row"><img class="brand" src="${iconUri}"><div><div class="brand-title">安伴 · 模拟血压计</div><div class="brand-sub">智慧养老服务 · 演示设备</div></div><span class="badge">演示模式</span></div>
  <div class="lcd"><div class="lcd-top"><span>血压计读数</span><span class="st" style="color:${cfg.lcdTagColor}">${cfg.lcdTag}</span></div>
    <div class="lcd-num"><b>152</b><span>/</span><b>96</b><small>毫米汞柱</small></div>
    <div class="lcd-meta"><span>心率 88 次/分</span><span style="color:#FBBF24;font-weight:800">高于演示阈值</span></div>
    <div class="cuff"><div class="ring" style="--deg:${cfg.ringDeg}deg;--ring:${cfg.ringColor}"></div></div>
    <div class="bar" style="background:rgba(230,255,250,.16)"><i style="background:${cfg.ringColor};width:${Math.round(cfg.progress * 100)}%"></i></div>
    <div class="cuff-txt" style="margin-top:6px">${cfg.phaseLabel} · ${cfg.phasePercent}%</div>
    <div class="cuff-txt" style="margin-top:6px">${cfg.hint}</div>
  </div>
  <div class="btn busy">${cfg.status} · 剩余约 ${cfg.remain} 秒</div>
  <div class="btn outline">取消</div>
  <div class="note" style="text-align:center;margin-top:8px">测量中不可重复点击，数值与老人/设备选择已锁定</div>
  <div class="card"><h3>演示对象与设备</h3>
    <div class="row"><span class="catalog-source">${esc(sourceBadge)}</span><span class="refresh" style="opacity:.6">刷新目录（锁定）</span></div>
    <div class="lab">测量老人</div><div class="chips">${elderChips}</div>
    <div class="lab">演示血压计</div><div class="chips">${deviceChips}</div>
    <div class="lab">上报模式（先心跳，再上报）</div><div class="chips"><div class="chip on">MQTT（默认·网关）</div><div class="chip" style="opacity:.6">HTTP（直连）</div></div>
  </div>
  <div class="card"><h3>测量数值（预设 / 滑块 / 步进 / 数字输入）</h3>
    <div class="chips" style="opacity:.7"><div class="chip">正常<br>128/82</div><div class="chip on">偏高<br>152/96</div><div class="chip">危急<br>182/112</div><div class="chip">偏低<br>85/55</div></div>
    <div class="note">展示「偏高 152/96/88」预设进入两段动画的瞬间；数值为模拟演示输入，非真实袖带测量。</div>
  </div>
  <div class="boundary">演示边界：老人、设备与数值均为演示数据；充气加压与放气测量动画为手机端模拟；公网 MQTT Broker 只绑回环，手机不直连 MQTT TCP；告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。</div>
  <div class="render-tag">按 Compose / Material3 视觉令牌渲染 · 非模拟器实拍 · Gemini 定版横排屋檐安伴图标</div>
</section>`
}

const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<title>安伴模拟血压计 · 两段充气倒计时预览（渲染）</title>
<style>
:root{--brand:#0F766E;--brand-dark:#0B5D56;--bg:#F4F7F6;--card:#FFF;--lcd:#083344;--lcdtext:#E6FFFA;--text:#1E293B;--muted:#64748B;--soft:#E6F4F1;--warn-soft:#FFF7E6}
*{box-sizing:border-box}body{margin:0;background:var(--bg);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Noto Sans CJK SC",sans-serif;display:flex;justify-content:center;padding:0}
.phone{width:500px;min-height:1320px;background:var(--bg);position:relative;overflow:hidden}
.statusbar{height:36px;background:var(--brand);color:#fff;display:flex;align-items:center;justify-content:space-between;padding:0 20px;font-size:13px;font-weight:700}
.screen{display:none;padding:16px}.screen.active{display:block}
.row{display:flex;align-items:center;gap:12px}
.brand{width:48px;height:48px;border-radius:12px;object-fit:cover}
.brand-title{font-size:21px;font-weight:800;color:var(--brand-dark)}
.brand-sub{font-size:13px;color:var(--muted);margin-top:2px}
.badge{margin-left:auto;background:var(--soft);color:var(--brand-dark);font-size:12px;font-weight:800;padding:5px 10px;border-radius:999px}
.lcd{background:var(--lcd);border-radius:20px;padding:18px;color:var(--lcdtext);margin-top:14px}
.lcd-top{display:flex;justify-content:space-between;font-size:15px;color:rgba(230,255,250,.8)}
.lcd-top .st{font-weight:800}
.lcd-num{display:flex;align-items:baseline;justify-content:center;gap:4px;margin:10px 0 4px}
.lcd-num b{font-size:62px;line-height:1.05;letter-spacing:-2px}
.lcd-num span{font-size:42px;color:rgba(230,255,250,.65)}
.lcd-num small{font-size:14px;color:rgba(230,255,250,.8);margin-left:4px}
.lcd-meta{display:flex;justify-content:space-between;font-size:16px;margin-top:4px}
.cuff{height:104px;display:flex;align-items:center;justify-content:center;position:relative;margin:10px 0 6px}
.ring{width:78px;height:78px;border-radius:999px;background:conic-gradient(var(--ring) var(--deg), rgba(230,255,250,.16) 0);position:relative;display:grid;place-items:center}
.ring::before{content:"";width:58px;height:58px;border-radius:999px;background:var(--lcd)}
.ring::after{content:"";position:absolute;width:20px;height:20px;border-radius:999px;background:var(--ring)}
.cuff-txt{text-align:center;font-size:12px;color:rgba(230,255,250,.75)}
.btn{height:60px;border-radius:16px;color:#fff;font-size:19px;font-weight:800;display:flex;align-items:center;justify-content:center;margin-top:14px}
.btn.busy{background:#B45309}
.btn.outline{background:#fff;color:var(--brand-dark);border:2px solid var(--brand);height:52px;font-size:17px;margin-top:10px}
.card{background:var(--card);border-radius:16px;padding:16px;margin-top:14px;box-shadow:0 1px 3px rgba(15,23,42,.06)}
.card h3{margin:0 0 10px;font-size:17px;font-weight:800}
.lab{font-size:15px;color:var(--muted);margin:8px 0 6px}
.chips{display:flex;gap:8px}.chip{flex:1;height:56px;border:1px solid #CBD5E1;border-radius:12px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:13px;font-weight:800;color:var(--text);line-height:1.25}
.chip.on{background:var(--soft);border:2px solid var(--brand);color:var(--brand-dark)}
.note{font-size:13px;color:var(--muted);margin-top:6px;line-height:1.45}
.catalog-source{display:inline-block;background:var(--soft);color:var(--brand-dark);font-size:12px;font-weight:800;padding:4px 10px;border-radius:999px}
.refresh{font-size:12px;color:var(--brand-dark);border:1px solid #CBD5E1;border-radius:8px;padding:4px 8px;margin-left:auto}
.bar{height:6px;border-radius:6px;background:#E2E8F0;margin-top:8px;position:relative}.bar i{display:block;height:6px;border-radius:6px}
.boundary{background:var(--warn-soft);color:#8A5A00;border-radius:14px;padding:14px;font-size:13px;line-height:1.45;margin-top:14px}
.render-tag{text-align:center;font-size:12px;color:var(--muted);padding:10px}
</style></head><body><div class="phone"><div class="statusbar"><span>22:30</span><span>▮▮▮  ᯤ  86%</span></div>
${screenHtml('inflating', screens.inflating)}
${screenHtml('deflating', screens.deflating)}
</div><script>
const s=new URLSearchParams(location.search).get('screen')||'inflating';
document.querySelectorAll('.screen').forEach(el=>el.classList.toggle('active',el.dataset.key===s));
</script></body></html>`
writeFileSync(HTML, html, 'utf8')
console.log('倒计时预览稿已生成:', HTML)
console.log('只读公网目录（脱敏）:', JSON.stringify({ elders: remoteElders.length, devices: remoteDevices.length, catalogLive }))

for (const [file, key] of [['02-inflating-countdown', 'inflating'], ['03-deflating-countdown', 'deflating']]) {
  const png = resolve(OUT, `${file}.png`)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
    `--user-data-dir=/tmp/eldercare-bp-countdown-${key}-${Date.now()}`,
    '--window-size=500,1320', `--screenshot=${png}`,
    `file://${HTML}?screen=${key}`,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`截图失败 ${key}: ${code}`)))
  })
  cpSync(png, resolve(MIRROR, `${file}.png`))
  console.log('截图:', png)
}
