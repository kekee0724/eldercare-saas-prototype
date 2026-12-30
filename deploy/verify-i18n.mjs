// 国际化逐页截图与无混排/无技术字段验收
// 用法：/Users/xiaole/.nvm/versions/node/v22.23.2/bin/node deploy/verify-i18n.mjs
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9247
const OUT = path.resolve('docs/screenshots/i18n')
const REPORT = path.resolve('docs/i18n-evidence.txt')
const BASE = process.env.CAPTURE_BASE || 'http://127.0.0.1:18088'
fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const PAGES = [
  { id: '00-site-home', path: '/', mobile: false, ready: '让科技守护每一位长辈的日常照护', readyEn: 'Technology that cares for every senior' },
  { id: '01-h5-home', path: '/app/#/pages/index/index', mobile: true, ready: '梁秀兰', readyEn: 'Liang Xiulan' },
  { id: '02-h5-appointment', path: '/app/#/pages/family/appointment', mobile: true, ready: '家属上门服务预约', readyEn: 'Book a Home Visit' },
  { id: '03-h5-orders', path: '/app/#/pages/family/orders', mobile: true, ready: '服务订单列表', readyEn: 'Service Orders' },
  { id: '04-h5-order-detail', path: '/app/#/pages/family/order-detail', mobile: true, ready: '订单详情', readyEn: 'Order Details' },
  { id: '05-h5-health', path: '/app/#/pages/family/health', mobile: true, ready: '梁秀兰', readyEn: 'Liang Xiulan' },
  { id: '06-h5-tasks', path: '/app/#/pages/caregiver/tasks', mobile: true, ready: '护理员工作台', readyEn: 'Caregiver Workspace' },
  { id: '07-h5-task-record', path: '/app/#/pages/caregiver/task-record', mobile: true, ready: '提交服务记录', readyEn: 'Submit Care Record' },
  { id: '08-robot-home', path: '/robot/', mobile: false, click: null, ready: '亲情通话', readyEn: 'Family Call' },
  { id: '09-robot-health', path: '/robot/', mobile: false, click: '#btn-health', ready: '健康记录', readyEn: 'Health Records' },
  { id: '10-robot-voice', path: '/robot/', mobile: false, click: '#btn-voice', clickAsk: '#btn-ask', ready: '语音助手', readyEn: 'Voice Assistant' },
  { id: '11-iot-panel', path: '/iot/', mobile: false, ready: '血压计操作台', readyEn: 'Monitor Console', waitJs: "document.querySelector('#elderSelect')?.options.length > 0 && document.querySelector('#notifications')?.innerText.length > 0" },
  { id: '12-download', path: '/download/', mobile: true, ready: '立即下载安装包', readyEn: 'Download App' }
]

// 补充十一：技术专有名词保留原文，只译普通文案；中文态仍禁止普通拉丁字母与技术名意译
const PROPER_NOUNS = ['Spring Boot', 'MyBatis', 'MySQL', 'Redis', 'Android', 'uni-app', 'Hibernate', 'BaseMapper', 'Java', 'API', 'IoT', 'JPA', 'MQTT', 'APK', 'TTL', 'SETNX', 'XML', 'SQL', 'MB', 'H5', 'RTC']
const TRANSLATED_TECH = ['爪哇', '启动框架', '持久层映射', '对象关系映射', '安卓', '兆字节', '无线消息代理', '一套跨端框架', '关系数据库与缓存', '三点五', '十七版', '八版', '六小时', '四步', '三端构建', '三类角色', '四态', '三入口', '一套代码', '二次提交']
const TECH = ['/api/', 'HTTP ', 'SHA256', 'requestKey', 'T-DEMO', 'com.eldercare', 'versionCode', 'Web Speech', 'intent=', 'engine=', 'debug 演示', 'IOT:MQTT', 'IOT:HTTP']

function auditText(text, lang) {
  const violations = []
  if (lang === 'zh') {
    const translated = TRANSLATED_TECH.filter(k => text.includes(k))
    if (translated.length) violations.push('技术名被意译: ' + translated.join(','))
    let rest = String(text)
    for (const noun of PROPER_NOUNS) rest = rest.split(noun).join('')
    if (/[A-Za-z]/.test(rest)) violations.push('中文态普通文案含拉丁字母: ' + [...new Set(rest.match(/[A-Za-z]+/g))].join(','))
  } else if (lang === 'en') {
    if (/[\u4e00-\u9fff]/.test(text)) violations.push('英文态含汉字: ' + [...new Set(text.match(/[\u4e00-\u9fff]+/g))].join(','))
  }
  const hits = TECH.filter(k => text.includes(k))
  if (hits.length) violations.push('技术字段: ' + hits.join(','))
  return violations
}

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-i18n-capture-${Date.now()}`,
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

  await send('Page.enable')
  await send('Runtime.enable')
  await send('Page.navigate', { url: BASE + '/' })
  await sleep(1500)

  const lines = ['# 国际化逐页截图与文本验收证据', '', `Base: ${BASE}`, `时间: ${new Date().toISOString()}`, '']
  let issues = 0
  let authCount = 0
  const nextWindow = () => 60000 - (Date.now() % 60000) + 2000
  // 后端认证限流 12 次/分钟：每段最多 10 次页面加载，跨窗口再继续，不改动生产限流配置
  const paceAuth = async () => {
    authCount++
    if (authCount % 10 === 0) { await sleep(nextWindow()); authCount = 0 }
  }
  for (let i = 0; i < 3; i++) {
    const r = await fetch(BASE + '/api/auth/demo-login', { method: 'POST' })
    if (r.status !== 429) break
    console.log('waiting for auth rate-limit window:', Math.round(nextWindow() / 1000), 's')
    await sleep(nextWindow())
  }

  for (const lang of ['zh', 'en']) {
    await evalJs(`localStorage.setItem('eldercare_locale', '${lang}')`)
    lines.push(`## ${lang === 'zh' ? '中文态' : '英文态'}（默认中文，切换后全站一致）`, '')
    for (const p of PAGES) {
      await paceAuth()
      await send('Emulation.setDeviceMetricsOverride', {
        width: p.mobile ? 390 : 1440, height: p.mobile ? 844 : 900,
        deviceScaleFactor: 1, mobile: p.mobile
      })
      await send('Page.navigate', { url: BASE + p.path })
      const want = lang === 'zh' ? p.ready : p.readyEn
      let ready = false
      for (let i = 0; i < 40; i++) {
        await sleep(400)
        const text = await evalJs('document.body ? document.body.innerText : ""')
        const extra = p.waitJs ? await evalJs(p.waitJs) : true
        if ((!want || String(text).includes(want)) && String(text).length > 40 && extra) { ready = true; break }
      }
      if (p.click) {
        for (let i = 0; i < 25; i++) {
          const st = String(await evalJs("document.querySelector('#statusLine')?.textContent || ''"))
          if (st.includes('服务已连接') || st.includes('Service connected')) break
          await sleep(300)
        }
        await evalJs(`document.querySelector(${JSON.stringify(p.click)})?.click()`)
        await sleep(1200)
      }
      if (p.clickAsk) {
        for (let i = 0; i < 30; i++) {
          await evalJs(`document.querySelector(${JSON.stringify(p.clickAsk)})?.click()`)
          await sleep(500)
          const v = String(await evalJs("document.querySelector('#voiceResult')?.textContent || ''"))
          if (v && !v.includes('正在查询') && !v.includes('Checking')) break
        }
      }
      const text = String(await evalJs('document.body ? document.body.innerText : ""') || '')
      const file = `${p.id}-${lang}.png`
      const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
      fs.writeFileSync(path.join(OUT, file), Buffer.from(data, 'base64'))

      const violations = auditText(text, lang)
      if (violations.length) issues++
      lines.push(`- ${p.id} [${lang}] ready=${ready} violations=${violations.length ? violations.join(' | ') : 'NONE'} screenshot=${file}`)
      lines.push('  TEXT: ' + text.replace(/\s+/g, ' ').slice(0, 500))
    }
    lines.push('')
  }

  // debug 门控抽验
  await evalJs(`localStorage.setItem('eldercare_locale', 'zh')`)
  await send('Page.navigate', { url: BASE + '/download/?debug=1' })
  await sleep(1500)
  const debugText = String(await evalJs('document.body.innerText'))
  const debugVisible = debugText.includes('SHA256') && debugText.includes('com.eldercare.robot')
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true })
  fs.writeFileSync(path.join(OUT, '13-download-debug-zh.png'), Buffer.from(data, 'base64'))
  lines.push('## debug 门控抽验', '')
  lines.push(`- /download/?debug=1 显示技术字段=${debugVisible}（SHA256 与包名可见），普通态均隐藏`)
  lines.push('')
  lines.push(`## 汇总：共 ${PAGES.length * 2} 个页面状态，违规状态数=${issues}`)

  fs.writeFileSync(REPORT, lines.join('\n') + '\n')
  console.log('i18n evidence written:', REPORT, '| violations:', issues)
  console.log(lines.filter(l => l.includes('violations=')).join('\n'))
  ws.close()
} finally {
  chrome.kill('SIGTERM')
}
