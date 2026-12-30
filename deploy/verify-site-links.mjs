// 官网演示按钮公网真实地址核验：从公网首页 DOM 提取所有演示按钮，逐个经 Cloudflare Tunnel 公网验证可达
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-site-links.mjs
import { spawn, spawnSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9251
const BASE = process.env.SITE_BASE || 'https://eldercare.0520888.xyz'
const OUT = path.resolve('docs/screenshots/site')
const REPORT = path.resolve('docs/site-links-evidence.txt')
const TMP = '/tmp/eldercare-site-links'
fs.mkdirSync(OUT, { recursive: true })
fs.mkdirSync(TMP, { recursive: true })

const sleep = ms => new Promise(r => setTimeout(r, ms))
const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-site-links-capture-${Date.now()}`,
  '--window-size=1440,900', 'about:blank'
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

// 用 curl 经公网实测每个链接（含重定向跟踪），返回状态码、最终 URL、类型、大小、正文与耗时
function probe(url) {
  const bodyFile = path.join(TMP, 'body-' + Buffer.from(url).toString('hex').slice(0, 16))
  const started = Date.now()
  const r = spawnSync('curl', [
    '-sS', '--http1.1', '-L', '--max-time', '25',
    '-o', bodyFile, '-w', '%{http_code}\t%{url_effective}\t%{content_type}\t%{size_download}', url
  ], { encoding: 'utf8', maxBuffer: 8 * 1024 * 1024 })
  const ms = Date.now() - started
  const fields = (r.stdout || '').trim().split('\t')
  const body = fs.existsSync(bodyFile) ? fs.readFileSync(bodyFile, 'utf8') : ''
  return {
    status: Number(fields[0] || 0),
    finalUrl: fields[1] || '',
    contentType: fields[2] || '',
    size: Number(fields[3] || 0),
    body,
    ms,
    curlError: r.stderr?.trim() || ''
  }
}

const EXPECT = {
  '/app/': b => b.includes('/app/assets/') && b.includes('智慧养老'),
  '/admin/': b => b.includes('<!DOCTYPE html>') && b.toLowerCase().includes('erupt'),
  '/iot/': b => b.includes('血压') && b.includes('iot-api'),
  '/robot/': b => b.includes('机器人') || b.includes('血压'),
  '/download/': b => b.includes('下载') && b.includes('apk'),
  '/api/system/health': b => {
    try {
      const j = JSON.parse(b)
      return j.code === 0 && j.data?.status === 'UP' && j.data?.mysql === 'UP' && j.data?.redis === 'UP'
    } catch { return false }
  }
}

let failures = 0
const lines = []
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
  const waitFor = async (expr, ms = 20000) => {
    for (let i = 0; i < ms / 400; i++) {
      try { const v = await evalJs(expr); if (v) return v } catch {}
      await sleep(400)
    }
    return null
  }
  const shot = async name => {
    for (let i = 0; i < 3; i++) {
      await evalJs(`(() => {
        const e = document.querySelector('#demo');
        if (e) window.scrollTo(0, e.getBoundingClientRect().top + window.scrollY - 12);
      })()`)
      await sleep(350)
    }
    const top = await evalJs(`document.querySelector('#demo')?.getBoundingClientRect().top`)
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    console.error('SHOT', name, 'demoTop=', Math.round(top))
    return name
  }

  await send('Page.enable')
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: BASE + '/' })
  const zhReady = await waitFor(`document.body && document.body.innerText.includes('真实演示入口') && !!window.ElderI18n`)
  if (!zhReady) throw new Error('官网中文态或共享 i18n 未就绪')

  const zhButtons = await evalJs(`(() => {
    return [...document.querySelectorAll('a.btn-primary, a.btn-outline, a.btn-ghost, .footer-links a')]
      .filter(a => a.getAttribute('href') && !a.getAttribute('href').startsWith('#'))
      .map(a => ({ label: a.innerText.trim(), href: a.getAttribute('href'), cls: a.className }));
  })()`)
  const zhShot = await shot('14-demo-links-zh.png')

  // 切换英文态再取一次按钮文案与截图，验证中英两态按钮均指向同一公网地址
  await evalJs(`(() => {
    window.scrollTo({ top: 0, behavior: 'instant' });
    const b = document.querySelector('[data-lang-toggle]');
    if (b) b.click();
  })()`)
  const enReady = await waitFor(`document.documentElement.lang === 'en' && document.body.innerText.includes('Live Demo Entries')`)
  if (!enReady) {
    const diag = await evalJs(`({lang: document.documentElement.lang, stored: localStorage.getItem('eldercare_locale'), btn: document.querySelector('[data-lang-toggle]')?.innerText, hasTitle: document.body.innerText.includes('Live Demo Entries'), scrollY: window.scrollY})`)
    console.error('EN_TOGGLE_DIAG', JSON.stringify(diag))
    throw new Error('官网英文态切换失败')
  }
  const enButtons = await evalJs(`(() => {
    return [...document.querySelectorAll('a.btn-primary, a.btn-outline, a.btn-ghost, .footer-links a')]
      .filter(a => a.getAttribute('href') && !a.getAttribute('href').startsWith('#'))
      .map(a => ({ label: a.innerText.trim(), href: a.getAttribute('href'), cls: a.className }));
  })()`)
  const enShot = await shot('15-demo-links-en.png')

  lines.push('# 官网演示按钮公网真实地址逐项可达性验收', '')
  lines.push(`入口: ${BASE}/`)
  lines.push(`时间: ${new Date().toISOString()}`)
  lines.push(`浏览器实测按钮: 中文态 ${zhButtons.length} 个 / 英文态 ${enButtons.length} 个`)
  lines.push(`区块截图: docs/screenshots/site/${zhShot}、docs/screenshots/site/${enShot}`)
  lines.push('')
  lines.push('## 1. 链接地址合规检查（不得出现相对路径、旧快照域名或本机地址）', '')
  for (const [lang, btns] of [['中文', zhButtons], ['英文', enButtons]]) {
    for (const b of btns) {
      const ok = b.href.startsWith(BASE + '/') || b.href === 'https://github.com/kekee0724/eldercare-saas-prototype'
      if (!ok) failures++
      lines.push(`- ${lang}「${b.label}」→ ${b.href} · ${ok ? 'PASS（公网绝对地址）' : 'FAIL（非目标公网地址）'}`)
    }
  }
  lines.push('')

  const demoLinks = [...new Set(zhButtons.map(b => b.href).filter(h => h.startsWith(BASE + '/')))]
  lines.push(`## 2. 逐个公网可达性实测（共 ${demoLinks.length} 个唯一真实部署地址）`, '')
  for (const url of demoLinks) {
    const pathname = new URL(url).pathname
    const r = probe(url)
    const expect = EXPECT[pathname]
    const contentOk = expect ? expect(r.body) : r.size > 0
    const originOk = r.finalUrl.startsWith(BASE + '/')
    const pass = r.status === 200 && originOk && contentOk
    if (!pass) failures++
    const zhLabels = zhButtons.filter(b => b.href === url).map(b => b.label).join(' / ')
    const enLabels = enButtons.filter(b => b.href === url).map(b => b.label).join(' / ')
    lines.push(`### ${pathname}`)
    lines.push(`- 按钮文案: 中文「${zhLabels}」 / 英文「${enLabels}」`)
    lines.push(`- 实际请求: ${url}`)
    lines.push(`- HTTP 状态: ${r.status} · 最终地址: ${r.finalUrl} · 耗时: ${r.ms}ms`)
    lines.push(`- 响应类型: ${r.contentType || '未声明'} · 响应大小: ${r.size} 字节`)
    lines.push(`- 内容断言: ${contentOk ? 'PASS' : 'FAIL'}（${pathname === '/api/system/health' ? 'JSON code=0 且 status/mysql/redis 均 UP' : '真实页面关键标识匹配'}）`)
    lines.push(`- 结论: ${pass ? 'PASS（公网可达且返回真实部署内容）' : 'FAIL'}`)
    lines.push('')
  }
  lines.push('## 3. 汇总', '')
  lines.push(`- 唯一公网演示地址: ${demoLinks.length} 个，全部指向 ${BASE}`)
  lines.push(`- 失败项: ${failures}`)
  lines.push(`- 总结论: ${failures === 0 ? 'PASS（官网所有演示按钮均链接真实部署地址，逐个公网验证可达）' : 'FAIL（存在不可达或地址不合规按钮）'}`)
  ws.close()
} finally {
  chrome.kill('SIGKILL')
}

fs.writeFileSync(REPORT, lines.join('\n') + '\n', 'utf8')
console.log(lines.join('\n'))
process.exit(failures === 0 ? 0 : 1)
