// 产品官网逐页/逐区块截图与中英单语、视觉规范验收（公网入口）
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-site.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9249
const BASE = process.env.SITE_BASE || 'https://eldercare.0520888.xyz'
const OUT = path.resolve('docs/screenshots/site')
const REPORT = path.resolve('docs/site-evidence.txt')
fs.mkdirSync(OUT, { recursive: true })
const sleep = ms => new Promise(r => setTimeout(r, ms))
// 补充十一：技术专有名词保留原文，只译普通文案；中文态仍禁止普通拉丁字母与技术名意译
const PROPER_NOUNS = ['Spring Boot', 'MyBatis', 'MySQL', 'Redis', 'Android', 'uni-app', 'Hibernate', 'BaseMapper', 'Java', 'API', 'IoT', 'JPA', 'MQTT', 'APK', 'TTL', 'SETNX', 'XML', 'SQL', 'MB', 'H5']
const TRANSLATED_TECH = ['爪哇', '启动框架', '持久层映射', '对象关系映射', '安卓', '兆字节', '无线消息代理', '一套跨端框架', '关系数据库与缓存', '三点五', '十七版', '八版', '六小时', '四步', '三端构建', '三类角色', '四态', '三入口', '一套代码', '二次提交']
const TECH = ['/api/', 'HTTP ', 'SHA256', 'requestKey', 'T-DEMO', 'com.eldercare', 'versionCode', 'Web Speech', 'intent=', 'engine=', 'debug 演示', 'IOT:MQTT', 'IOT:HTTP']

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-site-capture-${Date.now()}`,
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
  const shot = async (name, full = false) => {
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: full })
    fs.writeFileSync(path.join(OUT, name), Buffer.from(data, 'base64'))
    return name
  }
  const audit = async lang => {
    const info = await evalJs(`(() => {
      const text = document.body ? document.body.innerText : '';
      const imgs = [...document.querySelectorAll('.shot img')];
      const brand = getComputedStyle(document.documentElement).getPropertyValue('--brand').trim();
      const dbg = document.querySelector('[data-debug-only]');
      const cardRadius = document.querySelector('.card') ? getComputedStyle(document.querySelector('.card')).borderRadius : '';
      return {
        text, lang: document.documentElement.lang, title: document.title,
        brand, cardRadius,
        overflow: document.documentElement.scrollWidth - window.innerWidth,
        debugHidden: dbg ? getComputedStyle(dbg).display === 'none' : true,
        images: imgs.map(i => ({ src: i.getAttribute('src') || '', ok: i.complete && i.naturalWidth > 0 }))
      };
    })()`)
    const violations = []
    if (lang === 'zh') {
      const translated = TRANSLATED_TECH.filter(k => info.text.includes(k))
      if (translated.length) violations.push('技术名被意译: ' + translated.join(','))
      let rest = String(info.text)
      for (const noun of PROPER_NOUNS) rest = rest.split(noun).join('')
      if (/[A-Za-z]/.test(rest)) violations.push('中文态普通文案含拉丁字母: ' + [...new Set(rest.match(/[A-Za-z]+/g))].join(','))
    } else if (lang === 'en') {
      if (/[\u4e00-\u9fff]/.test(info.text)) violations.push('英文态含汉字: ' + [...new Set(info.text.match(/[\u4e00-\u9fff]+/g))].join(','))
    }
    const hits = TECH.filter(k => info.text.includes(k))
    if (hits.length) violations.push('技术字段: ' + hits.join(','))
    if (info.lang !== (lang === 'zh' ? 'zh-CN' : 'en')) violations.push('html.lang 不一致: ' + info.lang)
    if (!info.debugHidden) violations.push('debug 字段未隐藏')
    if (info.brand !== '#0f766e') violations.push('品牌主色不一致: ' + info.brand)
    if (info.cardRadius !== '16px') violations.push('卡片圆角不一致: ' + info.cardRadius)
    if (info.overflow > 2) violations.push('存在横向溢出: ' + info.overflow + 'px')
    if (info.images.length !== 8) violations.push('截图数量不足: ' + info.images.length)
    if (info.images.some(i => !i.ok)) violations.push('截图加载失败: ' + info.images.filter(i => !i.ok).map(i => i.src).join(','))
    if (info.images.some(i => !i.src.includes('-' + lang + '.png'))) violations.push('截图语言未同步')
    return { info, violations }
  }
  const SECTIONS = ['highlights', 'features', 'gallery', 'ai-capabilities', 'demo']

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Network.enable')
  const lines = ['# 产品官网逐页/逐区块截图与视觉规范验收', '', `Base: ${BASE}`, `时间: ${new Date().toISOString()}`, '']
  let failures = 0

  // 桌面中文态（默认中文）
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: BASE + '/' })
  await sleep(1200)
  await evalJs(`localStorage.removeItem('eldercare_locale')`)
  await send('Page.navigate', { url: BASE + '/' })
  const zhReady = await waitFor(`document.body && document.body.innerText.includes('让科技守护每一位长辈的日常照护') && document.querySelector('.shot img')?.getAttribute('src')`)
  await waitFor(`[...document.querySelectorAll('.shot img')].every(i => i.complete && i.naturalWidth > 0)`, 25000)
  const zh = await audit('zh')
  lines.push('## 1. 桌面端中文态（默认中文）', '')
  lines.push(`- 首屏就绪: ${zhReady ? 'OK' : 'FAIL'} · 标题: ${zh.info.title}`)
  lines.push(`- 视觉规范: 品牌主色 ${zh.info.brand} · 卡片圆角 ${zh.info.cardRadius} · 横向溢出 ${zh.info.overflow}px · 调试字段隐藏 ${zh.info.debugHidden}`)
  lines.push(`- 双语截图: ${zh.info.images.length} 张，全部匹配中文版且加载=${zh.info.images.every(i => i.ok)}`)
  lines.push(`- 文案违规: ${zh.violations.length ? zh.violations.join(' | ') : 'NONE'}`)
  lines.push(`- 全页截图: docs/screenshots/site/${await shot('01-site-home-zh-desktop.png', true)}`)
  if (!zhReady || zh.violations.length) failures++
  for (const [idx, id] of SECTIONS.entries()) {
    await evalJs(`window.scrollTo(0, document.getElementById('${id}').offsetTop - 70)`)
    await sleep(350)
    const name = await shot(`${String(idx + 2).padStart(2, '0')}-${id}-zh.png`)
    lines.push(`- 区块截图 ${id}: docs/screenshots/site/${name}`)
  }
  lines.push('')

  // 真实点击语言切换 → 英文态
  await evalJs(`window.scrollTo(0, 0)`)
  await evalJs(`document.querySelector('.topbar [data-lang-toggle]')?.click()`)
  await sleep(600)
  const enReady = await waitFor(`document.body && document.body.innerText.includes('Technology that cares for every senior') && document.querySelector('.shot img')?.getAttribute('src')?.includes('-en.png')`)
  await waitFor(`[...document.querySelectorAll('.shot img')].every(i => i.complete && i.naturalWidth > 0)`, 25000)
  const en = await audit('en')
  lines.push('## 2. 桌面端英文态（点击右上角切换）', '')
  lines.push(`- 首屏就绪: ${enReady ? 'OK' : 'FAIL'} · 标题: ${en.info.title} · 存储: ${await evalJs("localStorage.getItem('eldercare_locale')")}`)
  lines.push(`- 视觉规范: 品牌主色 ${en.info.brand} · 卡片圆角 ${en.info.cardRadius} · 横向溢出 ${en.info.overflow}px · 调试字段隐藏 ${en.info.debugHidden}`)
  lines.push(`- 双语截图: ${en.info.images.length} 张，全部匹配英文版且加载=${en.info.images.every(i => i.ok)}`)
  lines.push(`- 文案违规: ${en.violations.length ? en.violations.join(' | ') : 'NONE'}`)
  lines.push(`- 全页截图: docs/screenshots/site/${await shot('07-site-home-en-desktop.png', true)}`)
  if (!enReady || en.violations.length) failures++
  for (const [idx, id] of SECTIONS.entries()) {
    await evalJs(`window.scrollTo(0, document.getElementById('${id}').offsetTop - 70)`)
    await sleep(350)
    const name = await shot(`${String(idx + 8).padStart(2, '0')}-${id}-en.png`)
    lines.push(`- 区块截图 ${id}: docs/screenshots/site/${name}`)
  }
  lines.push('')

  // 移动端中文/英文全页截图
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  await send('Page.navigate', { url: BASE + '/' })
  await waitFor(`document.body && document.body.innerText.includes('让科技守护每一位长辈的日常照护') && document.querySelector('.shot img')?.getAttribute('src')?.includes('-zh.png')`)
  await waitFor(`[...document.querySelectorAll('.shot img')].every(i => i.complete && i.naturalWidth > 0)`, 25000)
  const zhM = await audit('zh')
  lines.push('## 3. 移动端中文态与英文态', '')
  lines.push(`- 中文态违规: ${zhM.violations.length ? zhM.violations.join(' | ') : 'NONE'} · 横向溢出 ${zhM.info.overflow}px · 截图 ${await shot('13-site-home-zh-mobile.png', true)}`)
  if (zhM.violations.length) failures++
  await evalJs(`localStorage.setItem('eldercare_locale', 'en')`)
  await send('Page.navigate', { url: BASE + '/' })
  await waitFor(`document.body && document.body.innerText.includes('Technology that cares for every senior') && document.querySelector('.shot img')?.getAttribute('src')?.includes('-en.png')`)
  await waitFor(`[...document.querySelectorAll('.shot img')].every(i => i.complete && i.naturalWidth > 0)`, 25000)
  const enM = await audit('en')
  lines.push(`- 英文态违规: ${enM.violations.length ? enM.violations.join(' | ') : 'NONE'} · 横向溢出 ${enM.info.overflow}px · 截图 ${await shot('14-site-home-en-mobile.png', true)}`)
  if (enM.violations.length) failures++
  lines.push('')

  // 一键从官网进入真实演示（英文态同步到业务端）
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await send('Page.navigate', { url: BASE + '/' })
  await waitFor(`document.body && document.body.innerText.includes('Technology that cares for every senior')`)
  await evalJs(`document.querySelector('.hero-actions a.btn-primary')?.click()`)
  const appEn = await waitFor(`location.pathname.startsWith('/app/') && document.body.innerText.includes('Demo Senior A')`, 25000)
  lines.push('## 4. 官网一键进入真实演示与跨页语言同步', '')
  lines.push(`- 点击「Launch Live Demo」→ /app/ 且英文态就绪: ${appEn ? 'OK' : 'FAIL'} · 截图 docs/screenshots/site/${await shot('15-site-to-app-en.png')}`)
  if (!appEn) failures++
  for (const [name, pathname, marker] of [
    ['/robot/', '/robot/', 'Service connected'],
    ['/iot/', '/iot/', 'Monitor Console'],
    ['/download/', '/download/', 'Download App']
  ]) {
    await send('Page.navigate', { url: BASE + pathname })
    const ok = await waitFor(`document.body.innerText.includes(${JSON.stringify(marker)})`, 20000)
    lines.push(`- 语言同步 ${name}: ${ok ? 'OK（英文态）' : 'FAIL'}`)
    if (!ok) failures++
  }
  lines.push('', '## 5. 截图点击放大查看（中英双态）', '')
  for (const [lang, marker, closeText] of [['en', 'Technology that cares for every senior', 'Close'], ['zh', '让科技守护每一位长辈的日常照护', '关闭']]) {
    await evalJs(`localStorage.setItem('eldercare_locale', '${lang}')`)
    await send('Page.navigate', { url: BASE + '/' })
    await waitFor(`document.body && document.body.innerText.includes(${JSON.stringify(marker)}) && document.querySelector('.shot img')?.complete`)
    await waitFor(`[...document.querySelectorAll('.shot img')].every(i => i.complete && i.naturalWidth > 0)`, 25000)
    await evalJs(`document.querySelector('.shot')?.click()`)
    const opened = await waitFor(`(() => {
      const lb = document.getElementById('shotLightbox');
      const img = document.getElementById('lightboxImg');
      return lb && !lb.hidden && img && img.complete && img.naturalWidth > 0
        && img.getAttribute('src').includes('-${lang}.png')
        && document.getElementById('lightboxTitle').innerText.length > 0;
    })()`, 12000)
    const text = await evalJs(`document.body.innerText`)
    let rest = String(text)
    if (lang === 'zh') {
      for (const noun of PROPER_NOUNS) rest = rest.split(noun).join('')
    }
    const monoOk = lang === 'zh' ? !/[A-Za-z]/.test(rest) && !TRANSLATED_TECH.some(k => text.includes(k)) : !/[\u4e00-\u9fff]/.test(text)
    const btnOk = await evalJs(`document.querySelector('.lightbox-close')?.innerText.trim() === '${closeText}'`)
    const shotName = `1${lang === 'en' ? '6' : '7'}-lightbox-${lang}.png`
    lines.push(`- ${lang === 'zh' ? '中文态' : '英文态'}放大: ${opened ? 'OK' : 'FAIL'} · 单语=${monoOk ? 'OK' : 'FAIL'} · 关闭按钮「${closeText}」=${btnOk ? 'OK' : 'FAIL'} · 截图 docs/screenshots/site/${shotName}`)
    if (!opened || !monoOk || !btnOk) failures++
    await shot(shotName)
    if (lang === 'en') {
      await evalJs(`document.querySelector('.lightbox-close')?.click()`)
    } else {
      await send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 })
      await send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 })
    }
    const closed = await waitFor(`document.getElementById('shotLightbox')?.hidden === true`, 6000)
    lines.push(`- ${lang === 'zh' ? '中文态' : '英文态'}关闭(${lang === 'en' ? '点击按钮' : '按 Esc'}): ${closed ? 'OK' : 'FAIL'}`)
    if (!closed) failures++
  }
  lines.push('', `汇总: ${failures === 0 ? 'PASS（官网中英两态、桌面/移动端、逐区块截图、点击放大与跨页语言同步全部通过）' : 'FAIL（' + failures + ' 项未通过）'}`)
  fs.writeFileSync(REPORT, lines.join('\n') + '\n')
  console.log(lines.join('\n'))
  ws.close()
  if (failures > 0) process.exitCode = 1
} finally {
  chrome.kill('SIGTERM')
}
