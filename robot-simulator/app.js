// 智慧养老机器人 Web 模拟器：真实调用后端 API，无后端时明确报错，不使用假数据
const $ = (id) => document.getElementById(id)
const I18n = window.ElderI18n
const apiBase = () => ($('apiBase').value || '/api').replace(/\/$/, '')
let demoToken = ''
let authPromise = null
let lastHealth = null
let lastVoice = null
let lastBp = null
let backendOk = false
const medicalNote = () => (I18n.DICT[I18n.getLocale()] || I18n.DICT.zh).medicalDisclaimer

const COPY = {
  zh: {
    connecting: '正在连接服务…', connected: '演示服务正常', unavailable: '演示服务暂不可用，请稍后重试。',
    loadingHealth: '正在读取演示健康数据…', latestBp: '最近一次血压（语音查询目标）',
    measuredAt: '测量时间', source: '来源', unitBp: '毫米汞柱', unitBpm: '次/分', unitGlucose: '毫摩尔/升',
    healthFail: '健康数据读取失败，请稍后重试。', speakPrefix: 'AI 回答：',
    aiNote: 'AI 生成说明：基于规则与关键词解析，数值来自真实演示档案；可选 DeepSeek 仅做意图分类，失败自动降级规则；非医疗诊断',
    askEmpty: '请先输入或说出查询内容', asking: '正在查询…', voiceFail: '语音查询失败，请稍后重试。',
    voiceQuery: '帮我查一下上次量的血压',
    speechYes: '当前浏览器支持语音识别；不支持或拒绝麦克风时可直接点击「查询并播报」。',
    speechNo: '当前浏览器不支持语音识别，请使用文字输入查询。',
    speechErr: '语音识别不可用，请使用文字输入查询。',
    listening: '正在聆听，请说出查询内容…',
    callPlaceholder: '亲情通话为演示入口占位：未接通真实通话（防误触确认已生效）。'
  },
  en: {
    connecting: 'Connecting to service…', connected: 'Demo service ready', unavailable: 'Demo service unavailable. Please try again later.',
    loadingHealth: 'Loading demo health records…', latestBp: 'Latest blood pressure (voice query target)',
    measuredAt: 'Measured at', source: 'Source', unitBp: 'mmHg', unitBpm: 'bpm', unitGlucose: 'mmol/L',
    healthFail: 'Failed to load health records. Please try again.', speakPrefix: 'AI Reply: ',
    aiNote: 'AI generation note: rule-based intent parsing; optional DeepSeek classification with rule fallback; values from real demo records, not medical diagnosis',
    askEmpty: 'Please enter or speak your question first', asking: 'Checking…', voiceFail: 'Voice query failed. Please try again.',
    voiceQuery: 'What was my last blood pressure reading?',
    speechYes: 'Voice recognition is available. You can also type your question and tap Check and Announce.',
    speechNo: 'Voice recognition is not available in this browser. Please type your question instead.',
    speechErr: 'Voice recognition is unavailable. Please type your question instead.',
    listening: 'Listening, please speak your question…',
    callPlaceholder: 'Family Call is a demo placeholder: no real call was placed (accidental-tap protection active).'
  }
}
const L = (key) => (COPY[I18n.getLocale()] || COPY.zh)[key]

function setStatus(text, kind = '') {
  const el = $('statusLine')
  el.textContent = text
  el.className = 'status-line ' + kind
}

function showPanel(name) {
  document.querySelectorAll('.panel').forEach(p => p.classList.remove('active'))
  $('panel-' + name).classList.add('active')
  $('callConfirm').classList.remove('active')
  if (name === 'health') loadHealth()
  if (name === 'voice') renderVoice()
}

async function ensureAuth() {
  if (demoToken) return demoToken
  if (!authPromise) {
    authPromise = fetch(apiBase() + '/auth/demo-login', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }
    }).then(async (r) => {
      const body = await r.json()
      demoToken = body?.data?.accessToken || ''
      if (!demoToken) throw new Error('auth failed')
      return demoToken
    }).finally(() => { authPromise = null })
  }
  return authPromise
}

async function api(path, options = {}) {
  const token = await ensureAuth()
  const headers = { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token, ...(options.headers || {}) }
  const res = await fetch(apiBase() + path, { ...options, headers })
  const body = await res.json()
  if (!res.ok || body.code !== 0) {
    throw new Error(body.message || 'request failed')
  }
  return body.data
}

async function checkBackend() {
  try {
    const data = await api('/system/ping')
    backendOk = data && data.mysql === 'UP' && data.redis === 'UP'
    setStatus(backendOk
      ? L('connected') + (I18n.isDebug() ? ` · ${data.mysql} · ${data.redis}` + (data.mysqlVersion ? ` (${data.mysqlVersion})` : '') : '')
      : L('unavailable'), backendOk ? 'ok' : 'err')
    return backendOk
  } catch (e) {
    backendOk = false
    setStatus(L('unavailable') + (I18n.isDebug() ? ` · ${e.message}` : ''), 'err')
    return false
  }
}

function renderHealth() {
  const box = $('healthList')
  if (!lastHealth) { box.innerHTML = `<div class="hint">${L('loadingHealth')}</div>`; return }
  const { bp, records } = lastHealth
  lastBp = bp
  const locale = I18n.getLocale()
  const unitBp = L('unitBp')
  const bpText = `${bp.systolic} / ${bp.diastolic} ${unitBp}`
  const meta = (r) => {
    const src = I18n.loc('sources', r.source)
    return `${L('measuredAt')}：${r.measuredAt}` + (I18n.isDebug() ? ` · ${r.source}` : (locale === 'en' ? ` · ${src}` : ''))
  }
  box.innerHTML = `
    <div class="record-item" style="border-color:var(--brand);">
      <div class="hint">${L('latestBp')}</div>
      <div class="val">${bpText}</div>
      <div class="meta">${meta(bp)}</div>
      <span class="medical-note">${medicalNote()}</span>
    </div>
    ${records.map(r => {
      const val = r.recordType === 'BLOOD_PRESSURE'
        ? `${r.systolic} / ${r.diastolic} ${unitBp}`
        : r.recordType === 'HEART_RATE' ? `${r.heartRate} ${L('unitBpm')}` : `${r.glucoseValue} ${L('unitGlucose')}`
      const type = I18n.loc('recordTypes', r.recordType)
      return `<div class="record-item"><div style="font-size:22px;font-weight:800;">${type}：${val}</div><div class="meta">${meta(r)}</div><span class="medical-note">${medicalNote()}</span></div>`
    }).join('')}`
}

async function loadHealth() {
  const box = $('healthList')
  box.innerHTML = `<div class="hint">${L('loadingHealth')}</div>`
  try {
    const records = await api('/health/records?elderUserId=1&limit=8')
    const bp = await api('/health/elder/1/latest-blood-pressure')
    lastHealth = { bp, records }
    renderHealth()
    await checkBackend()
  } catch (e) {
    lastHealth = null
    box.innerHTML = `<div class="status-line err">${L('healthFail')}${I18n.isDebug() ? ' · ' + e.message : ''}</div>`
  }
}

function speak(text) {
  if ('speechSynthesis' in window) {
    try {
      window.speechSynthesis.cancel()
      const utter = new SpeechSynthesisUtterance(text)
      utter.lang = I18n.getLocale() === 'zh' ? 'zh-CN' : 'en-US'
      utter.rate = 0.95
      window.speechSynthesis.speak(utter)
    } catch (e) {}
  }
}

function renderVoice() {
  const result = $('voiceResult')
  if (lastVoice) {
    result.style.display = 'block'
    const answer = I18n.locVoice(lastVoice.answer, lastBp)
    const aiNote = I18n.getLocale() === 'zh' ? (lastVoice.disclaimer || L('aiNote')) : L('aiNote')
    result.innerHTML = `<div class="ai-card-title">${L('speakPrefix')}</div><div>${answer}</div>` +
      `<div class="ai-note">${aiNote}</div><span class="medical-note">${medicalNote()}</span>` +
      (I18n.isDebug() ? `<br><small>[intent=${lastVoice.intent} · engine=${lastVoice.engine}]</small>` : '')
  } else if (result.style.display === 'block' && result.dataset.loading === '1') {
    result.textContent = L('asking')
  }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  $('speechCap').textContent = SpeechRecognition ? L('speechYes') : L('speechNo')
  $('btn-mic').disabled = !SpeechRecognition
  $('voiceDebug').textContent = I18n.isDebug() ? `apiBase=${apiBase()} | query=${L('voiceQuery')}` : ''
}

async function askVoice() {
  const text = $('voiceText').value.trim()
  const result = $('voiceResult')
  if (!text) { result.textContent = L('askEmpty'); result.style.display = 'block'; return }
  result.style.display = 'block'
  result.dataset.loading = '1'
  result.textContent = L('asking')
  try {
    // 后端规则意图识别使用中文词条；英文界面由前端本地化播报，保证单语不混排
    const query = I18n.getLocale() === 'en' ? '帮我查一下上次量的血压' : text
    const data = await api('/voice/query', {
      method: 'POST', body: JSON.stringify({ text: query, elderUserId: 1 })
    })
    lastVoice = data
    delete result.dataset.loading
    renderVoice()
    speak(I18n.locVoice(data.answer, lastBp))
    await checkBackend()
  } catch (e) {
    delete result.dataset.loading
    lastVoice = null
    result.textContent = L('voiceFail') + (I18n.isDebug() ? ` · ${e.message}` : '')
  }
}

function applyLocale() {
  const input = $('voiceText')
  if (!input.dataset.touched || input.value === COPY.zh.voiceQuery || input.value === COPY.en.voiceQuery) {
    input.value = L('voiceQuery')
  }
  if (lastHealth) renderHealth()
  renderVoice()
  if (!$('statusLine').classList.contains('err')) {
    setStatus(backendOk ? L('connected') : L('connecting'), backendOk ? 'ok' : '')
  }
  updateClock()
}
$('voiceText').addEventListener('input', () => { $('voiceText').dataset.touched = '1' })

let holdTimer = null
function startHold() {
  clearTimeout(holdTimer)
  holdTimer = setTimeout(() => { $('callConfirm').classList.add('active'); holdTimer = null }, 2000)
}
function cancelHold() { clearTimeout(holdTimer); holdTimer = null }

$('btn-call').addEventListener('click', () => $('callConfirm').classList.add('active'))
$('btn-call').addEventListener('pointerdown', startHold)
$('btn-call').addEventListener('pointerup', cancelHold)
$('btn-call').addEventListener('pointerleave', cancelHold)
$('btn-call-confirm').addEventListener('click', () => {
  $('callConfirm').classList.remove('active')
  setStatus(L('callPlaceholder'))
})
$('btn-call-cancel').addEventListener('click', () => $('callConfirm').classList.remove('active'))

$('btn-health').addEventListener('click', () => showPanel('health'))
$('btn-health-refresh').addEventListener('click', loadHealth)
$('btn-voice').addEventListener('click', () => showPanel('voice'))
$('btn-ask').addEventListener('click', askVoice)
document.querySelectorAll('[data-back]').forEach(b => b.addEventListener('click', () => showPanel('home')))
$('apiBase').addEventListener('change', checkBackend)

const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
if (SpeechRecognition) {
  $('btn-mic').addEventListener('click', () => {
    const rec = new SpeechRecognition()
    rec.lang = I18n.getLocale() === 'zh' ? 'zh-CN' : 'en-US'
    rec.interimResults = false
    rec.maxAlternatives = 1
    rec.onresult = (event) => {
      $('voiceText').value = event.results[0][0].transcript
      askVoice()
    }
    rec.onerror = () => { $('speechCap').textContent = L('speechErr') }
    rec.start()
    setStatus(L('listening'))
  })
}

function updateClock() {
  const d = new Date()
  $('clock').textContent = d.toLocaleTimeString(I18n.getLocale() === 'zh' ? 'zh-CN' : 'en-US', { hour: '2-digit', minute: '2-digit' })
}
I18n.init()
applyLocale()
I18n.onChange(applyLocale)
updateClock()
setInterval(updateClock, 30000)
checkBackend()
