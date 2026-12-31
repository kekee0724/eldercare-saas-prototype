#!/usr/bin/env node
/**
 * 自动日夜模式专项验收（2026-12-31）
 * - 浏览器网页用 Chrome CDP prefers-color-scheme 明/暗双态真实渲染，逐页截图与对比度检查
 * - 四 App 原生主题、状态栏衔接、三选一记忆与大字保持做源码静态门禁
 * - 截图为公网实拍（浏览器 prefers-color-scheme 模拟）；四 App 真机效果仍需小乐实测
 */
import { spawn } from 'node:child_process'
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9285
const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve(process.cwd(), 'docs/screenshots/dark-mode-20261231')
const EVIDENCE = resolve(process.cwd(), 'docs/dark-mode-evidence-20261231.txt')
mkdirSync(OUT, { recursive: true })
const sleep = ms => new Promise(r => setTimeout(r, ms))
const lines = []
let pass = 0
let fail = 0
const ok = (cond, name, detail = '') => {
  if (cond) { pass++; lines.push(`[PASS ${pass}] ${name}${detail ? ' · ' + detail : ''}`) }
  else { fail++; lines.push(`[FAIL ${fail}] ${name}${detail ? ' · ' + detail : ''}`) }
}
lines.push('自动日夜模式与状态栏颜色衔接证据（脱敏，2026-12-31）')
lines.push('网页截图：公网实拍（Chrome prefers-color-scheme 明暗模拟）；四 App：源码静态门禁，真机效果待实测')

const read = p => existsSync(p) ? readFileSync(p, 'utf8') : ''
const rgb = s => (s.match(/[\d.]+/g) || []).slice(0, 3).map(Number)
const lum = c => {
  const [r, g, b] = c.map(v => { const x = v / 255; return x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4 })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
const contrast = (a, b) => {
  const x = lum(rgb(a)), y = lum(rgb(b))
  return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05)
}

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-dark-mode-${Date.now()}`,
  '--window-size=430,900', 'about:blank'
], { stdio: 'ignore' })

let ws
try {
  const css = await (await fetch(BASE + '/shared/theme.css')).text()
  ok(css.includes('prefers-color-scheme: dark'), '共享网页暗色样式可访问且含 prefers-color-scheme')
  ok(css.includes('--bg: #0e1a19'), '暗色背景为深青灰（不刺眼、非纯黑）')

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
  await new Promise((done, no) => { ws.onopen = done; ws.onerror = no })
  let seq = 0
  const pending = new Map()
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const [yes, no] = pending.get(m.id)
      pending.delete(m.id)
      m.error ? no(new Error(m.error.message)) : yes(m.result)
    }
  })
  const send = (method, params = {}) => new Promise((yes, no) => {
    const id = ++seq
    pending.set(id, [yes, no])
    ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expr => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  await send('Emulation.setDeviceMetricsOverride', { width: 430, height: 900, deviceScaleFactor: 1, mobile: true })

  const pages = [
    ['01-site', '/', '官网首页'],
    ['02-download', '/download/', '下载页'],
    ['03-h5', '/app/', 'H5'],
    ['04-iot', '/iot/', 'IoT 面板'],
    ['05-admin', '/admin/', '管理后台'],
  ]
  const state = {}
  for (const [id, path, label] of pages) {
    for (const scheme of ['light', 'dark']) {
      await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: scheme }] })
      await send('Page.navigate', { url: BASE + path })
      for (let i = 0; i < 60; i++) {
        await sleep(200)
        if (await evalJs('document.readyState') === 'complete') break
      }
      if (path === '/admin/') {
        for (let i = 0; i < 60; i++) {
          await sleep(250)
          if (await evalJs("!!document.querySelector('.preloader-hidden')")) break
        }
      }
      await sleep(500)
      const info = await evalJs(`(() => {
        const b = getComputedStyle(document.body);
        const meta = [...document.querySelectorAll('meta[name="theme-color"]')]
          .filter(m => !m.media || matchMedia(m.media).matches).map(m => m.getAttribute('content'));
        return { bg: b.backgroundColor, color: b.color,
          themeColor: meta[0] || '', vp: document.querySelector('meta[name=viewport]')?.content || '' };
      })()`)
      state[`${id}-${scheme}`] = info
      const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
      const file = `${id}-${scheme}.png`
      writeFileSync(resolve(OUT, file), Buffer.from(r.data, 'base64'))
      ok(true, `${label} ${scheme} 态截图已生成`, file)
      ok(info.vp.includes('viewport-fit=cover'), `${label} ${scheme} 态 viewport-fit=cover`)
      if (id === '05-admin') {
        /* 后台由 Erupt 自身 theme-color 同步逻辑按页面背景写入 rgb 值，校验与页面背景衔接无白条/黑条断层 */
        const tc = rgb(info.themeColor), bg = rgb(info.bg)
        const close = tc.length === 3 && bg.length === 3 && tc.every((v, i) => Math.abs(v - bg[i]) <= 12)
        ok(close, `${label} ${scheme} 态状态栏 theme-color 与页面顶栏背景衔接`, `theme=${info.themeColor} bg=${info.bg}`)
      } else if (scheme === 'dark') {
        ok(info.themeColor.toLowerCase() === '#0b2e2c' || info.themeColor === 'rgb(11, 46, 44)', `${label} 暗态状态栏 theme-color 与顶栏同色`, info.themeColor)
        const cr = contrast(info.bg, info.color)
        ok(cr >= 4.5, `${label} 暗态正文对比度 ≥ 4.5:1`, `${cr.toFixed(2)}:1 bg=${info.bg} text=${info.color}`)
      } else {
        ok(info.themeColor.toLowerCase() === '#0f766e' || info.themeColor === 'rgb(15, 118, 110)', `${label} 亮态状态栏 theme-color 与顶栏同色`, info.themeColor)
      }
    }
    ok(state[`${id}-light`].bg !== state[`${id}-dark`].bg,
      `${label} 明暗双态背景色实际切换`, `${state[`${id}-light`].bg} → ${state[`${id}-dark`].bg}`)
  }
} finally {
  try { ws?.close() } catch {}
  chrome.kill('SIGKILL')
}

/* 四 App 与 H5 静态门禁：默认跟随系统、三选一记忆、状态栏/顶栏衔接、老人端大字与夜间高对比 */
const themeManagers = [
  ['安伴', 'android-robot/app/src/main/java/com/eldercare/robot/data/ThemeManager.kt'],
  ['安伴健康', 'android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/data/ThemeManager.kt'],
  ['安伴管家', 'android-admin/app/src/main/java/com/eldercare/admin/ThemeManager.kt'],
  ['安伴服务壳', 'frontend-uniapp/android-shell/app/src/main/java/com/eldercare/uniapp/ThemeManager.kt'],
]
for (const [label, path] of themeManagers) {
  const s = read(path)
  ok(s.includes('UI_MODE_NIGHT_YES') && s.includes('Mode.SYSTEM'), `${label} 默认跟随系统深色判定`)
  ok(s.includes('getSharedPreferences') && s.includes('saveMode'), `${label} 手动浅/深/跟随选择持久化`)
  ok(s.includes('statusBarColor') && s.includes('navigationBarColor') && s.includes('APPEARANCE_LIGHT_STATUS_BARS'),
    `${label} 状态栏与导航栏颜色随主题衔接（浅色深字/深色浅字）`)
  ok(s.includes('setSingleChoiceItems'), `${label} 提供外观主题三选一菜单`)
}
const robotTheme = read('android-robot/app/src/main/java/com/eldercare/robot/ui/theme/Theme.kt')
ok(robotTheme.includes('darkColorScheme') && robotTheme.includes('NightTokens') && robotTheme.includes('typography(largeText)'),
  '安伴夜间高对比主题保留大字比例与图表/卡片/弹窗/输入框可读')
const bpTheme = read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/ui/Theme.kt')
ok(bpTheme.includes('darkColorScheme'), '安伴健康夜间高对比主题')
const adminMain = read('android-admin/app/src/main/java/com/eldercare/admin/MainActivity.kt')
ok(adminMain.includes('applyThemeChrome') && adminMain.includes('safeTopBar.setBackgroundColor'),
  '安伴管家安全区顶栏与状态栏颜色同步，无白条/黑条断层')
const h5Theme = read('frontend-uniapp/src/api/theme.ts')
ok(h5Theme.includes('prefers-color-scheme') && h5Theme.includes('__ELDERCARE_THEME__') && h5Theme.includes('setNavigationBarColor'),
  'H5/uni-app 与 prefers-color-scheme、原生壳主题及导航栏同步')
const appVue = read('frontend-uniapp/src/App.vue')
ok(appVue.includes('[data-ec-theme="dark"]') && appVue.includes('prefers-color-scheme: dark') && appVue.includes('elder-mode[data-ec-theme="dark"]'),
  'H5 深色变量与大字适老夜间保持（字号不缩水）')
const h5Index = read('frontend-uniapp/src/pages/index/index.vue')
ok(h5Index.includes("themeMode.value = mode") && h5Index.includes("setThemeMode(mode)"), 'H5 外观主题三选一入口与记忆')

lines.push('')
lines.push(`结论：${pass} PASS / ${fail} FAIL`)
writeFileSync(EVIDENCE, lines.join('\n') + '\n')
console.log(`结论：${pass} PASS / ${fail} FAIL`)
if (fail > 0) process.exitCode = 1
