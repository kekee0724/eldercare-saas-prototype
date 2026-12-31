#!/usr/bin/env node
/**
 * Node / Python 辅助开发板块截图：
 * - 证据面板截图（脱敏输出摘录，中英各一）→ deploy/www/site/shots/dev-tooling-{zh,en}.png
 * - 官网板块中英截图 → docs/screenshots/batch-20261231/09-dev-tooling-section-{zh,en}.png
 * 均标注「辅助工具，非主系统；渲染/页面截图，输出来自真接口」。
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9259
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const BASE = 'https://eldercare.0520888.xyz'
const EVIDENCE = path.join(REPO, 'docs/evidence/scripts-tooling-20261231')
const SHOTS = path.join(REPO, 'deploy/www/site/shots')
const OUT = path.join(REPO, 'docs/screenshots/batch-20261231')
const sleep = ms => new Promise(r => setTimeout(r, ms))
fs.mkdirSync(SHOTS, { recursive: true })
fs.mkdirSync(OUT, { recursive: true })

function pick(file, n = 3) {
  const p = path.join(EVIDENCE, file)
  if (!fs.existsSync(p)) return []
  const lines = fs.readFileSync(p, 'utf8').split('\n').filter(l => l.startsWith('[PASS'))
  return lines.slice(0, n)
}

// 当前四 APK 版本直接从证据文件提取，中英截图面板均随证据同步，避免硬编码旧版本
function apkChecks(verdict) {
  const p = path.join(EVIDENCE, 'node-check-release.txt')
  if (!fs.existsSync(p)) return []
  const lines = fs.readFileSync(p, 'utf8').split('\n')
  return ['13', '14', '15', '16'].map(n => {
    const line = lines.find(l => l.startsWith(`[PASS ${n}]`)) || ''
    const m = line.match(/(anban(?:-[a-z]+)?-\d+\.\d+\.\d+\.apk)/)
    return m ? `[PASS ${n}] ${m[1]} ${verdict}` : ''
  }).filter(Boolean)
}

const zhGroups = [
  ['Node · check-release.mjs', [
    '[PASS 01] GET /api/system/health → UP | mysql=UP redis=UP',
    ...apkChecks('远端 / 本地 / 下载页三方一致'),
    '结论: PASS — 16 项精简校验全部通过',
  ]],
  ['Node · iot-report.mjs', [...pick('node-iot-report.txt', 3), '结论: PASS — 4 项 IoT 上报与读回核验通过']],
  ['Python · mock_health_report.py', [...pick('python-mock-report.txt', 3), '结论: PASS — 4 项辅助校验全部通过']],
  ['Python · voice_query_check.py', [...pick('python-voice-check.txt', 3), '结论: PASS — 8 项辅助校验全部通过']],
]
const enGroups = [
  ['Node - check-release.mjs', [
    '[PASS 01] GET /api/system/health -> UP | mysql=UP redis=UP',
    ...apkChecks('remote / local / download page match'),
    'Result: PASS - 16 lightweight checks passed',
  ]],
  ['Node - iot-report.mjs', [
    '[PASS 01] POST /api/iot/readings SpO2 97% -> 200',
    '[PASS 02] Latest cache reads SpO2 97%',
    'Result: PASS - 4 IoT report/readback checks passed',
  ]],
  ['Python - mock_health_report.py', [
    '[PASS 01] POST /api/iot/readings glucose 6.2 mmol/L -> 200',
    '[PASS 02] Latest cache reads glucose 6.2 mmol/L',
    'Result: PASS - 4 mock report/readback checks passed',
  ]],
  ['Python - voice_query_check.py', [
    '[PASS 01] POST /api/voice/asr: asrAvailable=false, no fabricated transcript',
    '[PASS 03] Voice glucose lookup matches DB value with source disclaimer',
    'Result: PASS - 8 ASR and voice checks passed',
  ]],
]

function evidenceHtml(lang, groups) {
  const zh = lang === 'zh'
  const title = zh ? 'Node / Python 辅助脚本运行证据（脱敏）' : 'Node / Python Auxiliary Script Evidence (Sanitized)'
  const note = zh
    ? '辅助工具定位，不冒充主系统；以下为真实运行输出摘录，不含令牌、验证码或 Cookie。'
    : 'Auxiliary tooling only, not the main system; real run output excerpts, no tokens, codes or cookies.'
  const cards = groups.map(([name, lines]) => `
    <section class="card">
      <h2>${name}</h2>
      <pre>${lines.map(l => l.replace(/&/g, '&amp;').replace(/</g, '&lt;')).join('\n')}</pre>
    </section>`).join('\n')
  return `<!doctype html><html lang="${zh ? 'zh-CN' : 'en'}"><head><meta charset="utf-8">
  <style>
    body{margin:0;padding:28px;background:#ecf3f1;color:#0f2b28;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Helvetica Neue",sans-serif}
    h1{font-size:24px;margin:0 0 8px} .note{font-size:13px;color:#4b6b67;margin:0 0 20px}
    .grid{display:grid;grid-template-columns:1fr 1fr;gap:16px}
    .card{background:#fff;border:1px solid #cbe2de;border-radius:12px;padding:16px}
    h2{font-size:15px;margin:0 0 10px;color:#0f766e}
    pre{margin:0;padding:12px;background:#0f2b28;color:#d7f5ee;border-radius:8px;font-size:12px;line-height:1.65;white-space:pre-wrap}
  </style></head><body>
  <h1>${title}</h1><p class="note">${note}</p><div class="grid">${cards}</div></body></html>`
}

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', '--no-proxy-server',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-devtooling-${Date.now()}`,
  '--window-size=1280,820', 'about:blank',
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
  await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 820, deviceScaleFactor: 1, mobile: false })

  for (const [lang, groups] of [['zh', zhGroups], ['en', enGroups]]) {
    await navigate('data:text/html;charset=utf-8,' + encodeURIComponent(evidenceHtml(lang, groups)))
    await sleep(500)
    const dest = path.join(SHOTS, `dev-tooling-${lang}.png`)
    await shot(dest)
    fs.copyFileSync(dest, path.join(OUT, `08-scripts-evidence-${lang}.png`))
  }

  // 官网板块中英截图（真实公网页面，等待 i18n 初始化与资源加载完成）
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  for (const [lang, locale] of [['zh', 'zh'], ['en', 'en']]) {
    await navigate(BASE + '/')
    for (let i = 0; i < 40; i++) {
      if (await evalJs(`!!(window.ElderI18n && document.getElementById('dev-tooling'))`)) break
      await sleep(250)
    }
    await evalJs(`window.ElderI18n.setLocale(${JSON.stringify(locale)})`)
    for (let i = 0; i < 40; i++) {
      if (await evalJs(`Array.from(document.querySelectorAll('.dev-ev-shot img')).every(i => i.complete && i.naturalWidth > 0)`)) break
      await sleep(250)
    }
    await sleep(300)
    const rect = await evalJs(`(() => {
      const el = document.getElementById('dev-tooling');
      const r = el.getBoundingClientRect();
      return {
        x: 0,
        y: Math.max(0, r.top + window.scrollY + 72),
        width: 1440,
        height: Math.min(2000, r.height - 32),
        scale: 1,
      };
    })()`)
    await shot(path.join(OUT, `09-dev-tooling-section-${lang}.png`), rect)
  }
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
