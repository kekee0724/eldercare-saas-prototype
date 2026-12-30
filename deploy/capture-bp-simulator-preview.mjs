#!/usr/bin/env node
/**
 * 按模拟血压计 Android Compose / Material3 视觉令牌渲染 2 张界面预览图并截图。
 * 数据来自公网真实接口（只读，不重复上报）；标注：按视觉令牌渲染（非模拟器实拍）。
 */
import { spawn } from 'node:child_process'
import { writeFileSync, mkdirSync, existsSync, cpSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/bp-simulator')
const MIRROR = resolve(process.env.HOME, 'workspace/eldercare/screenshots/bp-simulator')
const HTML = resolve('docs/bp-simulator-preview.html')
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
const token = login.json.data.accessToken
const tenant = login.json.data.tenantId
const headers = { Authorization: 'Bearer ' + token, 'X-Tenant-Id': tenant }
const latest = await api('/api/health/elder/4/latest-blood-pressure', { headers })
const voice = await api('/api/voice/query', {
  method: 'POST', headers,
  body: JSON.stringify({ text: '帮我查一下上次量的血压', elderUserId: 4, mode: 'rule' }),
})
const bp = latest.json.data
const answer = voice.json.data.answer
const disclaimer = voice.json.data.disclaimer

const iconUri = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-512.png')).toString('base64')

const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<title>安伴模拟血压计 · 界面预览（渲染）</title>
<style>
:root{--brand:#0F766E;--brand-dark:#0B5D56;--bg:#F4F7F6;--card:#FFF;--lcd:#083344;--lcdtext:#E6FFFA;--text:#1E293B;--muted:#64748B;--soft:#E6F4F1;--normal:#0F8A5F;--warn:#D97706;--warn-soft:#FFF7E6}
*{box-sizing:border-box}body{margin:0;background:var(--bg);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Noto Sans CJK SC",sans-serif;display:flex;justify-content:center;padding:0}
.phone{width:500px;min-height:1080px;background:var(--bg);position:relative;overflow:hidden}
.statusbar{height:36px;background:var(--brand);color:#fff;display:flex;align-items:center;justify-content:space-between;padding:0 20px;font-size:13px;font-weight:700}
.screen{display:none;padding:16px}.screen.active{display:block}
.row{display:flex;align-items:center;gap:12px}
.brand{width:48px;height:48px;border-radius:12px;object-fit:cover}
.brand-title{font-size:21px;font-weight:800;color:var(--brand-dark)}
.brand-sub{font-size:13px;color:var(--muted);margin-top:2px}
.badge{margin-left:auto;background:var(--soft);color:var(--brand-dark);font-size:12px;font-weight:800;padding:5px 10px;border-radius:999px}
.lcd{background:var(--lcd);border-radius:20px;padding:18px;color:var(--lcdtext);margin-top:14px}
.lcd-top{display:flex;justify-content:space-between;font-size:15px;color:rgba(230,255,250,.8)}
.lcd-top .st{font-weight:800;color:#FBBF24}
.lcd-num{display:flex;align-items:baseline;justify-content:center;gap:4px;margin:10px 0 4px}
.lcd-num b{font-size:62px;line-height:1.05;letter-spacing:-2px}
.lcd-num span{font-size:42px;color:rgba(230,255,250,.65)}
.lcd-num small{font-size:14px;color:rgba(230,255,250,.8);margin-left:4px}
.lcd-meta{display:flex;justify-content:space-between;font-size:16px;margin-top:4px}
.cuff{height:104px;display:flex;align-items:center;justify-content:center;position:relative;margin:10px 0 6px}
.ring{width:78px;height:78px;border-radius:999px;border:10px solid rgba(230,255,250,.16);position:relative}
.ring::after{content:"";position:absolute;inset:-10px;border-radius:999px;border:10px solid transparent;border-top-color:#5EEAD4;border-right-color:#5EEAD4;transform:rotate(45deg)}
.cuff-txt{text-align:center;font-size:12px;color:rgba(230,255,250,.7)}
.btn{height:60px;border-radius:16px;background:var(--brand);color:#fff;font-size:19px;font-weight:800;display:flex;align-items:center;justify-content:center;margin-top:14px}
.btn.outline{background:#fff;color:var(--brand-dark);border:2px solid var(--brand);height:52px;font-size:17px;margin-top:0}
.card{background:var(--card);border-radius:16px;padding:16px;margin-top:14px;box-shadow:0 1px 3px rgba(15,23,42,.06)}
.card h3{margin:0 0 10px;font-size:17px;font-weight:800}
.lab{font-size:15px;color:var(--muted);margin:8px 0 6px}
.chips{display:flex;gap:8px}.chip{flex:1;height:56px;border:1px solid #CBD5E1;border-radius:12px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:13px;font-weight:800;color:var(--text);line-height:1.25}
.chip.on{background:var(--soft);border:2px solid var(--brand);color:var(--brand-dark)}
.note{font-size:13px;color:var(--muted);margin-top:6px;line-height:1.45}
.slider-row{margin-top:10px}.slider-head{display:flex;justify-content:space-between;font-size:15px}.slider-head b{color:var(--brand-dark)}
.bar{height:6px;border-radius:6px;background:#E2E8F0;margin-top:8px;position:relative}.bar i{display:block;height:6px;border-radius:6px;background:var(--brand)}
.bar em{position:absolute;top:-5px;width:16px;height:16px;border-radius:999px;background:var(--brand);border:3px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.2)}
.result{background:#FFF7E6;border-radius:12px;padding:12px;margin-top:10px}
.result .rt{font-size:17px;font-weight:800;color:var(--warn)}
.result .rb{font-size:15px;margin-top:6px;line-height:1.5}
.ai{background:var(--soft);border-radius:12px;padding:12px;margin-top:10px;border-left:5px solid var(--brand)}
.ai .at{font-size:14px;font-weight:800;color:var(--brand-dark)}
.ai .ab{font-size:16px;margin-top:4px;line-height:1.45}
.ai .ad{font-size:13px;color:var(--muted);margin-top:8px;padding-top:8px;border-top:1px solid #C7E3DE;line-height:1.45}
.boundary{background:var(--warn-soft);color:#8A5A00;border-radius:14px;padding:14px;font-size:13px;line-height:1.45;margin-top:14px}
</style></head><body><div class="phone"><div class="statusbar"><span>22:21</span><span>▮▮▮  ᯤ  86%</span></div>
<section class="screen active" data-key="main">
  <div class="row"><img class="brand" src="${iconUri}"><div><div class="brand-title">安伴 · 模拟血压计</div><div class="brand-sub">智慧养老服务 · 演示设备</div></div><span class="badge">演示模式</span></div>
  <div class="lcd"><div class="lcd-top"><span>血压计读数</span><span class="st">待测量</span></div>
    <div class="lcd-num"><b>128</b><span>/</span><b>82</b><small>毫米汞柱</small></div>
    <div class="lcd-meta"><span>心率 72 次/分</span><span style="color:#34D399;font-weight:800">正常范围</span></div>
    <div class="cuff"><div class="ring"></div></div>
    <div class="cuff-txt">袖带充气演示 · 0%</div>
    <div class="cuff-txt" style="margin-top:8px">选择预设或滑块数值后，点下方按钮开始模拟测量</div>
  </div>
  <div class="btn">开始测量并上报</div>
  <div class="card"><h3>演示对象与设备</h3>
    <div class="lab">测量老人</div><div class="chips"><div class="chip">演示老人甲</div><div class="chip on">演示老人丁</div></div>
    <div class="lab">演示血压计</div><div class="chips"><div class="chip">BP-DEMO-001</div><div class="chip on">BP-DEMO-002</div></div>
    <div class="lab">上报通道（演示标记）</div><div class="chips"><div class="chip on">HTTP</div><div class="chip">模拟 MQTT</div></div>
    <div class="note">通道仅影响演示记录标记，均经公网接口完成上报；本机不直连设备。</div>
  </div>
  <div class="card"><h3>测量数值（可预设或自定义）</h3>
    <div class="chips"><div class="chip on">正常<br>128/82</div><div class="chip">偏高<br>152/96</div><div class="chip">危急<br>182/112</div><div class="chip">偏低<br>85/55</div></div>
    <div class="slider-row"><div class="slider-head"><span>收缩压（高压）</span><b>128 毫米汞柱</b></div><div class="bar"><i style="width:35%"></i><em style="left:35%"></em></div></div>
    <div class="slider-row"><div class="slider-head"><span>舒张压（低压）</span><b>82 毫米汞柱</b></div><div class="bar"><i style="width:30%"></i><em style="left:30%"></em></div></div>
    <div class="slider-row"><div class="slider-head"><span>心率</span><b>72 次/分</b></div><div class="bar"><i style="width:22%"></i><em style="left:22%"></em></div></div>
  </div>
  <div class="boundary">演示边界：老人、设备与数值全虚构；充气动画为手机端模拟，告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。</div>
</section>
<section class="screen" data-key="result">
  <div class="row"><img class="brand" src="${iconUri}"><div><div class="brand-title">安伴 · 模拟血压计</div><div class="brand-sub">智慧养老服务 · 演示设备</div></div><span class="badge">演示模式</span></div>
  <div class="lcd"><div class="lcd-top"><span>血压计读数</span><span class="st" style="color:#34D399">测量完成</span></div>
    <div class="lcd-num"><b>${esc(bp.systolic)}</b><span>/</span><b>${esc(bp.diastolic)}</b><small>毫米汞柱</small></div>
    <div class="lcd-meta"><span>心率 ${esc(bp.heartRate)} 次/分</span><span style="color:#FBBF24;font-weight:800">高于演示阈值</span></div>
    <div class="cuff"><div class="ring"></div></div>
    <div class="cuff-txt">袖带充气演示 · 100%</div>
    <div class="cuff-txt" style="margin-top:8px">测量已完成并上报，可再次测量</div>
  </div>
  <div class="btn">开始测量并上报</div>
  <div class="card"><h3>本次上报结果</h3>
    <div class="result"><div class="rt">⚠ 血压偏高阈值提醒（演示）</div>
      <div class="rb">数据来源：血压计 · 上报数值 ${esc(bp.systolic)}/${esc(bp.diastolic)} 毫米汞柱，心率 ${esc(bp.heartRate)} 次/分</div>
      <div class="rb" style="color:var(--muted);font-size:14px">家属站内通知记录 1 条（仅站内记录，非真实推送）</div></div>
  </div>
  <div class="card"><h3>AI 语音查血压</h3>
    <div class="row" style="justify-content:space-between"><div><div style="font-size:15px">测量完成自动语音播报</div><div class="note">使用设备语音合成朗读演示结果</div></div><div style="width:44px;height:26px;border-radius:999px;background:var(--brand);color:#fff;font-size:12px;display:grid;place-items:center;margin-left:auto">开</div></div>
    <div class="btn outline" style="margin-top:10px">AI 语音查血压</div>
    <div class="ai"><div class="at">AI 回答</div><div class="ab">${esc(answer)}</div><div class="ad">${esc(disclaimer)}</div></div>
  </div>
  <div class="boundary">演示边界：老人、设备与数值全虚构；充气动画为手机端模拟，告警仅落家属站内通知记录，非真实推送，非医疗诊断依据。</div>
</section>
</div><script>
const s=new URLSearchParams(location.search).get('screen')||'main';
document.querySelectorAll('.screen').forEach(el=>el.classList.toggle('active',el.dataset.key===s));
</script></body></html>`
writeFileSync(HTML, html, 'utf8')
console.log('预览稿已生成:', HTML)
console.log('真实接口数据（脱敏）:', JSON.stringify({ systolic: bp.systolic, diastolic: bp.diastolic, heartRate: bp.heartRate, answer }))

for (const [file, key] of [['01-main-lcd', 'main'], ['02-result-ai', 'result']]) {
  const png = resolve(OUT, `${file}.png`)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
    `--user-data-dir=/tmp/eldercare-bp-preview-${key}-${Date.now()}`,
    '--window-size=500,1080', `--screenshot=${png}`,
    `file://${HTML}?screen=${key}`,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`截图失败 ${key}: ${code}`)))
  })
  cpSync(png, resolve(MIRROR, `${file}.png`))
  console.log('截图:', png)
}
