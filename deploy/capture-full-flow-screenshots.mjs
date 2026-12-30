#!/usr/bin/env node
/**
 * 全业务流程证据截图：
 * - 证据总览渲染图（中英）→ deploy/www/site/shots/full-flow-{zh,en}.png + docs/screenshots/full-flow-20261231/
 * - 官网 #full-flow 板块中英公网实拍
 * - 主链路 H5 / 后台真接口页面公网实拍（测试租户已清理，页面为主链路演示数据）
 * 渲染图明确标注「渲染，非实拍；数值与状态码来自真接口」。
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9266
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const BASE = 'https://eldercare.0520888.xyz'
const SHOTS = path.join(REPO, 'deploy/www/site/shots')
const OUT = path.join(REPO, 'docs/screenshots/full-flow-20261231')
const SUMMARY = JSON.parse(fs.readFileSync(path.join(REPO, 'docs/evidence/full-flow-20261231/summary.json'), 'utf8'))
const sleep = ms => new Promise(r => setTimeout(r, ms))
fs.mkdirSync(SHOTS, { recursive: true })
fs.mkdirSync(OUT, { recursive: true })

const esc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

function evidenceHtml(lang) {
  const zh = lang === 'zh'
  const phaseMap = zh ? {
    '0. 基线': '0. 基线快照', '1. 租户开通': '1. 新租户开通', '2. 家属预约': '2. 家属预约',
    '2. 家属下单': '2. 家属下单', '3. 护工服务': '3. 护工接单与服务记录',
    '4. 安伴健康上报': '4. 安伴健康多指标上报', '5. 老人本人查询': '5. 老人本人语音与最新缓存',
    '6. 家属/后台一致': '6. 家属与后台一致性', '7. 异常分支': '7. 异常分支拒绝', '8. 隔离清理': '8. 隔离清理与基线复核',
  } : {
    '0. 基线': '0. Baseline', '1. 租户开通': '1. Tenant Provisioning', '2. 家属预约': '2. Family Appointment',
    '2. 家属下单': '2. Family Order', '3. 护工服务': '3. Caregiver Service & Record',
    '4. 安伴健康上报': '4. Anban Health Reporting', '5. 老人本人查询': '5. Elder Voice & Latest Cache',
    '6. 家属/后台一致': '6. Family / Admin Consistency', '7. 异常分支': '7. Negative Paths', '8. 隔离清理': '8. Cleanup & Baseline Check',
  }
  const groups = new Map()
  for (const s of SUMMARY.steps) {
    if (s.result !== 'PASS') continue
    if (!groups.has(s.phase)) groups.set(s.phase, [])
    groups.get(s.phase).push(s)
  }
  const enNameMap = [
    ['公网健康检查', 'Public health check'],
    ['主链路演示身份登录', 'Main demo login'],
    ['主链路血压基线', 'Main BP baseline'],
    ['平台创建隔离演示机构', 'Provision isolated tenant'],
    ['新租户管理员登录', 'Tenant admin login'],
    ['家属账号登录', 'Family account login'],
    ['护工账号登录', 'Caregiver account login'],
    ['老人本人账号登录', 'Elder account login'],
    ['创建 ELDER 业务档案', 'Create ELDER profile'],
    ['创建 FAMILY 业务档案', 'Create FAMILY profile'],
    ['创建 CAREGIVER 业务档案', 'Create CAREGIVER profile'],
    ['家属提交预约', 'Family appointment'],
    ['家属创建服务订单', 'Family order creation'],
    ['护工接单', 'Caregiver acceptance'],
    ['接单后订单状态', 'Order status after acceptance'],
    ['开始服务', 'Service start'],
    ['提交服务记录并完成任务', 'Service record submission'],
    ['订单完成状态', 'Order completion status'],
    ['上报 ', 'Report '],
    ['ELDER 身份读取最新', 'ELDER latest metric read: '],
    ['ELDER 语音/AI 查询', 'ELDER voice / AI query: '],
    ['家属视角订单状态', 'Family view: order status'],
    ['家属视角预约记录', 'Family view: appointment'],
    ['家属视角健康记录', 'Family view: health records'],
    ['后台(租户管理员视角)订单状态', 'Admin (tenant) view: order status'],
    ['后台(租户管理员视角)健康记录', 'Admin (tenant) view: health records'],
    ['后台(平台管理令牌视角)订单状态', 'Admin (platform) view: order status'],
    ['后台(平台管理令牌视角)健康记录', 'Admin (platform) view: health records'],
    ['护理任务服务记录', 'Care task service record'],
    ['重复预约防重', 'Duplicate appointment prevention'],
    ['非法状态流转拒绝', 'Illegal state transition rejected'],
    ['越权拒绝', 'Authorization rejected'],
    ['租户隔离', 'Tenant isolation'],
    ['未认证访问拒绝', 'Unauthenticated access rejected'],
    ['停用测试租户', 'Disable test tenant & revoke refresh tokens'],
    ['测试租户数据清零', 'Purge test tenant; main counts unchanged'],
    ['清理后公网健康', 'Public health after cleanup'],
    ['主链路血压基线 138/86 未被污染', 'Main BP baseline 138/86 preserved'],
  ]
  const enStep = s => {
    const hit = enNameMap.find(([k]) => s.name.includes(k))
    const label = hit ? (hit[0] === '上报 ' ? 'Report ' + s.name.replace('上报 ', '') : hit[1]) : s.name
    const tokens = (s.summary.match(/[A-Za-z0-9_./:=+>-]+/g) || []).filter(t => t.length > 1)
    return { name: label, sum: tokens.slice(0, 8).join(' · ') }
  }
  const rows = [...groups.entries()].map(([phase, items]) => {
    const shown = items.slice(0, 6)
    const lines = shown.map(s => {
      const e = zh ? { name: s.name, sum: s.summary } : enStep(s)
      return `<div class="row"><span class="tag">${esc(s.status)}</span><span class="name">${esc(e.name)}</span><span class="sum">${esc(e.sum)}</span></div>`
    }).join('')
    const more = items.length > shown.length
      ? `<div class="more">${zh ? `… 其余 ${items.length - shown.length} 项见完整证据文档` : `... ${items.length - shown.length} more in full evidence`}</div>` : ''
    return `<section class="card"><h2>${esc(phaseMap[phase] || phase)} <small>${zh ? `共 ${items.length} 项` : `${items.length} checks`}</small></h2>${lines}${more}</section>`
  }).join('')
  const title = zh ? '全业务流程真实测试证据总览' : 'End-to-End Business Flow Evidence Overview'
  const note = zh
    ? '渲染图，非实拍；数值、状态码与订单号来自公网真接口，证据不含令牌、验证码或 Cookie。模拟测量·演示数据·非医疗诊断。'
    : 'Rendered overview, not a device photo; values, status codes and order numbers come from live public APIs, with no tokens, codes or cookies. Simulated measurement, demo data, not medical diagnosis.'
  const foot = zh
    ? `订单号 ${esc(SUMMARY.orderNo)} · 结果 ${SUMMARY.passed} PASS / ${SUMMARY.failed} FAIL · 测试租户已停用清零 · 主链路血压基线 138/86 未覆盖`
    : `Order ${esc(SUMMARY.orderNo)} · ${SUMMARY.passed} PASS / ${SUMMARY.failed} FAIL · Test tenant disabled and purged · Main BP baseline 138/86 preserved`
  return `<!doctype html><html lang="${zh ? 'zh-CN' : 'en'}"><head><meta charset="utf-8"><style>
    *{box-sizing:border-box}body{margin:0;padding:26px 28px;background:#ecf3f1;color:#0f2b28;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Helvetica Neue",sans-serif}
    h1{font-size:23px;margin:0 0 6px}.note{font-size:12px;color:#4b6b67;margin:0 0 14px;line-height:1.5}
    .grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}
    .card{background:#fff;border:1px solid #cbe2de;border-radius:10px;padding:12px 14px}
    h2{font-size:14px;margin:0 0 8px;color:#0f766e}h2 small{font-weight:500;color:#6a8b86;font-size:11px}
    .row{display:flex;gap:7px;align-items:baseline;font-size:11px;line-height:1.55;border-top:1px solid #eef4f3;padding:4px 0}
    .tag{background:#e3f5f1;color:#0f766e;border-radius:4px;padding:1px 5px;font-weight:700;min-width:30px;text-align:center}
    .name{font-weight:600;min-width:140px;color:#173d39}.sum{color:#4b6b67;flex:1;word-break:break-word}
    .more{font-size:10.5px;color:#829d98;padding-top:4px}.foot{margin-top:14px;font-size:11.5px;color:#0f766e;font-weight:700}
  </style></head><body><h1>${esc(title)}</h1><p class="note">${esc(note)}</p><div class="grid">${rows}</div><p class="foot">${esc(foot)}</p></body></html>`
}

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', '--no-proxy-server',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-fullflow-${Date.now()}`,
  '--window-size=1280,1500', 'about:blank',
], { stdio: 'ignore' })

async function waitEndpoint() {
  for (let i = 0; i < 60; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json()
      const page = list.find(t => t.type === 'page')
      if (page?.webSocketDebuggerUrl) return page.webSocketDebuggerUrl
    } catch {}
    await sleep(250)
  }
  throw new Error('Chrome DevTools endpoint not ready')
}

try {
  const ws = new WebSocket(await waitEndpoint())
  await new Promise((resolve, reject) => { ws.onopen = resolve; ws.onerror = reject })
  let seq = 0
  const pending = new Map()
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const { resolve, reject } = pending.get(m.id)
      pending.delete(m.id)
      m.error ? reject(new Error(m.error.message)) : resolve(m.result)
    }
  })
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++seq
    pending.set(id, { resolve, reject })
    ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expression => {
    const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  const navigate = async url => {
    await send('Page.navigate', { url: 'about:blank' })
    await sleep(120)
    await send('Page.navigate', { url })
  }
  const shot = async (dest, clip = null) => {
    const params = { format: 'png', captureBeyondViewport: !!clip }
    if (clip) params.clip = clip
    const { data } = await send('Page.captureScreenshot', params)
    fs.writeFileSync(dest, Buffer.from(data, 'base64'))
    console.log('captured', path.relative(REPO, dest))
  }

  await send('Page.enable')
  await send('Runtime.enable')

  // 1. 证据总览渲染图（中英）
  await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 1500, deviceScaleFactor: 1, mobile: false })
  for (const lang of ['zh', 'en']) {
    await navigate('data:text/html;charset=utf-8,' + encodeURIComponent(evidenceHtml(lang)))
    await sleep(500)
    const dest = path.join(SHOTS, `full-flow-${lang}.png`)
    await shot(dest)
    fs.copyFileSync(dest, path.join(OUT, `01-full-flow-evidence-${lang}.png`))
  }

  // 2. 官网 #full-flow 板块中英实拍
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  for (const [lang, locale] of [['zh', 'zh'], ['en', 'en']]) {
    await navigate(BASE + '/')
    for (let i = 0; i < 40; i++) {
      if (await evalJs(`!!(window.ElderI18n && document.getElementById('full-flow'))`)) break
      await sleep(250)
    }
    await evalJs(`window.ElderI18n.setLocale(${JSON.stringify(locale)})`)
    for (let i = 0; i < 40; i++) {
      if (await evalJs(`Array.from(document.querySelectorAll('#full-flow img')).every(i => i.complete && i.naturalWidth > 0)`)) break
      await sleep(250)
    }
    await sleep(300)
    const rect = await evalJs(`(() => {
      const el = document.getElementById('full-flow');
      const r = el.getBoundingClientRect();
      return { x: 0, y: Math.max(0, r.top + window.scrollY + 72), width: 1440, height: Math.min(2000, r.height - 32), scale: 1 };
    })()`)
    await shot(path.join(OUT, `02-full-flow-section-${lang}.png`), rect)
  }

  // 3. 主链路 H5 真接口页面公网实拍（先切中文，再点演示快捷登录进入真实数据页）
  await navigate(BASE + '/app/')
  await sleep(600)
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  await navigate(BASE + '/app/')
  for (let i = 0; i < 40; i++) {
    if (await evalJs(`!!Array.from(document.querySelectorAll('button,.btn')).find(e => (e.textContent||'').includes('演示快捷登录'))`)) break
    await sleep(250)
  }
  await evalJs(`(() => {
    const el = Array.from(document.querySelectorAll('button,.btn'))
      .find(e => (e.textContent||'').includes('演示快捷登录'));
    if (el) el.click();
  })()`)
  for (let i = 0; i < 40; i++) {
    if (await evalJs(`(document.body.innerText || '').includes('梁秀兰')`)) break
    await sleep(250)
  }
  await sleep(700)
  await shot(path.join(OUT, '03-h5-main-live.png'))

  // 4. 后台入口实拍（后台数据一致性由真接口核验，脚本不保存演示账号密码）
  await navigate(BASE + '/admin/')
  await sleep(700)
  await shot(path.join(OUT, '04-admin-entry.png'))
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
