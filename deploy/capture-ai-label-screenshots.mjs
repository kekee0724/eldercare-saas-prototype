#!/usr/bin/env node
/**
 * AI 标识改造 + 设计原型区验收截图：
 * - 核心 7 张写入 docs/screenshots/ai-label-20261230/（公网实拍 / 渲染分别标注）
 * - 官网双语画廊与 AI 场景截图写入 docs/screenshots/i18n/（*-zh.png / *-en.png）
 * 用法：node deploy/capture-ai-label-screenshots.mjs
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9251
const REPO = path.resolve(process.env.HOME || '', 'eldercare-saas-prototype')
const OUT = path.join(REPO, 'docs/screenshots/ai-label-20261230')
const I18N = path.join(REPO, 'docs/screenshots/i18n')
const BASE = 'https://eldercare.0520888.xyz'
fs.mkdirSync(OUT, { recursive: true })
fs.mkdirSync(I18N, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))
const ROBOT_ONLY = process.argv.includes('--robot-only')

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-ai-label-${Date.now()}`,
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
  const bodyText = () => evalJs('document.body ? document.body.innerText.slice(0,8000) : ""')
  await send('Page.enable')
  await send('Runtime.enable')

  const navigate = async (url) => {
    await send('Page.navigate', { url: 'about:blank' })
    await sleep(150)
    await send('Page.navigate', { url })
  }
  const waitFor = async (needle, tries = 40) => {
    for (let i = 0; i < tries; i++) {
      await sleep(300)
      const t = await bodyText()
      if (!needle || (t || '').includes(needle)) return true
    }
    return false
  }
  const waitImages = async (tries = 30) => {
    for (let i = 0; i < tries; i++) {
      const ok = await evalJs('Array.from(document.images).every(im => im.complete && im.naturalWidth > 0)')
      if (ok) return true
      await sleep(250)
    }
    return false
  }
  const shot = async (name, dir = OUT) => {
    await waitImages()
    const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    fs.writeFileSync(path.join(dir, name), Buffer.from(data, 'base64'))
    console.log('captured', dir === I18N ? 'i18n/' : 'ai-label/', name)
  }
  const shotPage = async (name, url, width, height, mobile, waitText, dir = OUT, clipSelector = null) => {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile })
    await navigate(url)
    const ready = await waitFor(waitText)
    await sleep(700)
    if (clipSelector) {
      const rect = await evalJs(`(() => {
        const el = document.querySelector(${JSON.stringify(clipSelector)});
        if (!el) return null;
        const r = el.getBoundingClientRect();
        return { x: 0, y: r.top + window.scrollY, width: ${width}, height: Math.min(Math.ceil(r.height), 1050), scale: 1 };
      })()`)
      if (rect) {
        const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: rect })
        fs.writeFileSync(path.join(dir, name), Buffer.from(data, 'base64'))
        console.log('captured(clip)', dir === I18N ? 'i18n/' : 'ai-label/', name, 'ready=' + ready)
        return
      }
    }
    await shot(name, dir)
    console.log('  ready=' + ready, 'wait=' + (waitText || ''))
  }
  const scrollToSelector = async (sel, offset = 24) => {
    await evalJs(`(() => { const el = document.querySelector(${JSON.stringify(sel)}); if (el) window.scrollTo(0, el.getBoundingClientRect().top + window.scrollY - ${offset}); })()`)
    await sleep(350)
    await evalJs(`Promise.all(Array.from(document.images).map(img => img.complete ? null : new Promise(r => { img.onload = r; img.onerror = r; })))`)
    await sleep(350)
  }
  const clickText = async (text) => evalJs(`(() => {
    const pick = (list) => list.find(e => (e.textContent || '').trim() === ${JSON.stringify(text)})
      || list.find(e => (e.textContent || '').includes(${JSON.stringify(text)}) && e.children.length === 0);
    const clickable = Array.from(document.querySelectorAll('button,.btn,.ai-btn,.entry,[role=button]'));
    const el = pick(clickable) || pick(Array.from(document.querySelectorAll('*')));
    if (!el) return 'NOT_FOUND';
    (el.closest('button,.btn,.card,.type-card,.org-card,.mode-chip,.ai-btn,.entry') || el).click();
    return 'CLICKED';
  })()`)
  const setLocale = async (locale) => {
    await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true })
    await navigate(BASE + '/')
    await waitFor('安伴', 30)
    await sleep(300)
    const r = await evalJs(`(() => { try { localStorage.setItem('eldercare_locale', ${JSON.stringify(locale)}); return 'ok'; } catch (e) { return 'err:' + e.message; } })()`)
    console.log('  setLocale:', locale, r)
    await sleep(200)
  }
  const enterH5 = async (locale) => {
    await setLocale(locale)
    const quick = locale === 'zh' ? '演示快捷登录（进入榕安邻里照护站）' : 'Demo Quick Sign-in'
    await navigate(BASE + '/app/#/pages/tenant/type')
    await waitFor(quick, 30)
    const clickResult = await clickText(quick)
    console.log('  H5 quick login:', clickResult)
    await waitFor(locale === 'zh' ? '梁秀兰' : 'Liang Xiulan', 30)
    // 等待「演示服务正常」卡片加载完成，避免截到「正在连接服务…」过渡态
    for (let i = 0; i < 40; i++) {
      const t = await bodyText()
      if (!t.includes('正在连接服务') && !t.includes('Connecting to service')) break
      await sleep(300)
    }
    await sleep(600)
  }
  const askH5 = async (buttonText, answerNeedle) => {
    await waitFor(buttonText, 20)
    let clicked = await clickText(buttonText)
    if (clicked !== 'CLICKED') {
      await sleep(600)
      clicked = await clickText(buttonText)
    }
    console.log('  click H5 AI:', clicked)
    const ready = await waitFor(answerNeedle, 30)
    await sleep(600)
    return ready
  }

  const ONLY_SITE = process.argv.includes('--site-only')
  const H5_ONLY = process.argv.includes('--h5-only')
  if (!ONLY_SITE && !ROBOT_ONLY) {
  // ===== 1. 核心 01：H5 AI 语音助手入口（公网实拍）=====
  await enterH5('zh')
  await shot('01-h5-ai-entry.png')
  // 同时更新官网画廊 H5 首页双语实拍
  await shot('01-h5-home-zh.png', I18N)

  // ===== 2. 核心 02：H5 AI 回答卡（含 AI 生成说明，公网实拍）=====
  const r1 = await askH5('AI 语音助手 · 查梁秀兰的血压', 'AI 生成说明')
  console.log('  01-h5-ai-answer ready=' + r1)
  await scrollToSelector('.voice-result', 90)
  await shot('02-h5-ai-answer.png')
  await shot('ai-voice-bp-zh.png', I18N)

  // ===== 3. H5 AI 健康摘要（含 AI 生成说明，公网实拍）=====
  await enterH5('zh')
  const r2 = await askH5('AI 健康摘要 · 梁秀兰', 'AI 生成说明')
  console.log('  ai-health-summary ready=' + r2)
  await scrollToSelector('.voice-result', 90)
  await shot('ai-health-summary-zh.png', I18N)

  // ===== 4. 英文态 H5 双语截图（公网实拍）=====
  await enterH5('en')
  await shot('01-h5-home-en.png', I18N)
  await askH5('AI Voice Assistant · Liang Xiulan’s BP', 'AI generation note')
  await scrollToSelector('.voice-result', 90)
  await shot('ai-voice-bp-en.png', I18N)
  await enterH5('en')
  await askH5('AI Health Summary · Liang Xiulan', 'AI generation note')
  await scrollToSelector('.voice-result', 90)
  await shot('ai-health-summary-en.png', I18N)

  }
  if (!ONLY_SITE && !H5_ONLY) {
  // ===== 5. 核心 03：机器人 AI 语音助手（公网实拍，入口 + 回答卡）=====
  await setLocale('zh')
  await shotPage('08-robot-home-zh.png', BASE + '/robot/', 390, 844, true, 'AI 语音助手', I18N)
  const openRobotVoice = async () => {
    for (let i = 0; i < 10; i++) {
      await evalJs('document.getElementById("btn-voice").click()')
      await sleep(300)
      if (await evalJs('document.querySelector(".panel.active")?.id') === 'panel-voice') return 'panel-voice'
    }
    return await evalJs('document.querySelector(".panel.active")?.id')
  }
  const askRobotVoice = async (needle) => {
    for (let i = 0; i < 10; i++) {
      await evalJs('document.getElementById("btn-ask").click()')
      if (await waitFor(needle, 12)) return true
    }
    return false
  }
  console.log('  robot click entry:', await openRobotVoice())
  await waitFor('AI 语音助手 · 查最近血压', 30)
  await waitFor('演示服务正常', 20)
  await sleep(400)
  const rRobotZh = await askRobotVoice('AI 回答：')
  console.log('  robot voice ready=' + rRobotZh, 'active=' + await evalJs('document.querySelector(".panel.active")?.id'))
  await scrollToSelector('#voiceResult', 120)
  await shot('03-robot-ai-voice.png')
  await shot('10-robot-voice-zh.png', I18N)

  await setLocale('en')
  await shotPage('08-robot-home-en.png', BASE + '/robot/', 390, 844, true, 'AI Voice Assistant', I18N)
  console.log('  robot click entry (en):', await openRobotVoice())
  await waitFor('AI Voice Assistant · Latest Blood Pressure', 30)
  await waitFor('Demo service ready', 20)
  const rRobotEn = await askRobotVoice('AI Reply:')
  console.log('  robot voice ready (en)=' + rRobotEn)
  await scrollToSelector('#voiceResult', 120)
  await shot('10-robot-voice-en.png', I18N)

  }
  if (!ONLY_SITE && !ROBOT_ONLY && !H5_ONLY) {
  // ===== 6. 核心 04：官网 AI 能力多场景区（公网实拍）=====
  await setLocale('zh')
  await send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1000, deviceScaleFactor: 1, mobile: false })
  await navigate(BASE + '/#ai-capabilities')
  await waitFor('场景一 · AI 语音查血压')
  await scrollToSelector('#ai-capabilities', 0)
  await shot('04-site-ai-scenes.png')

  // ===== 7. 核心 05：Android AI 语音助手界面（渲染，非模拟器实拍）=====
  await shotPage('05-android-ai-voice.png',
    'file://' + path.join(REPO, 'docs/android-preview/saas-preview.html') + '?screen=voice',
    412, 915, false, 'AI 生成说明')

  // ===== 8. 核心 06：官网设计原型区（公网实拍）=====
  await shotPage('06-site-design-prototype.png', BASE + '/#design-prototype', 1440, 900, false, '真实部署架构图')

  // ===== 9. 核心 07：架构渲染图（渲染，非实拍）=====
  await shotPage('07-architecture-readme.png',
    'file://' + path.join(REPO, 'docs/design/architecture.svg'),
    1240, 820, false, null)
  }

  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
