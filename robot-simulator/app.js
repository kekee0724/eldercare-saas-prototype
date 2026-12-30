// 智慧养老机器人 Web 模拟器：真实调用后端 API，无后端时明确报错，不使用假数据
const $ = (id) => document.getElementById(id)
// 同源相对路径，经 Nginx 单入口网关；也允许在输入框手动覆盖用于本地直连调试
const apiBase = () => ($('apiBase').value || '/api').replace(/\/$/, '')
let demoToken = ''
let authPromise = null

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
}

async function ensureAuth() {
  if (demoToken) return demoToken
  if (!authPromise) {
    authPromise = fetch(apiBase() + '/auth/demo-login', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }
    }).then(async (r) => {
      const body = await r.json()
      demoToken = body?.data?.accessToken || ''
      if (!demoToken) throw new Error(body.message || '演示租户认证失败')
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
    throw new Error(body.message || `HTTP ${res.status}`)
  }
  return body.data
}

async function checkBackend() {
  try {
    const data = await api('/system/ping')
    setStatus(`后端已连接 · ${data.mysql} · ${data.redis}`, 'ok')
    return true
  } catch (e) {
    setStatus(`后端未连接：${e.message}。请启动 Spring Boot + MySQL/Redis 后刷新。`, 'err')
    return false
  }
}

async function loadHealth() {
  const box = $('healthList')
  box.innerHTML = '<div class="hint">正在读取真实后端健康数据...</div>'
  try {
    const records = await api('/health/records?elderUserId=1&limit=8')
    const bp = await api('/health/elder/1/latest-blood-pressure')
    box.innerHTML = `
      <div class="record-item" style="border-color:var(--brand);">
        <div class="hint">最近一次血压（语音查询目标）</div>
        <div class="val">${bp.systolic} / ${bp.diastolic} mmHg</div>
        <div class="meta">测量时间：${bp.measuredAt} · 来源：${bp.source}</div>
      </div>
      ${records.map(r => {
        const val = r.recordType === 'BLOOD_PRESSURE'
          ? `${r.systolic} / ${r.diastolic} mmHg`
          : r.recordType === 'HEART_RATE' ? `${r.heartRate} 次/分` : `${r.glucoseValue} mmol/L`
        const type = { BLOOD_PRESSURE: '血压', HEART_RATE: '心率', BLOOD_GLUCOSE: '血糖' }[r.recordType]
        return `<div class="record-item"><div style="font-size:22px;font-weight:800;">${type}：${val}</div><div class="meta">${r.measuredAt} · ${r.source}</div></div>`
      }).join('')}`
    await checkBackend()
  } catch (e) {
    box.innerHTML = `<div class="status-line err">健康数据读取失败：${e.message}（未使用假数据替代）</div>`
  }
}

function speak(text) {
  if ('speechSynthesis' in window) {
    try {
      window.speechSynthesis.cancel()
      const utter = new SpeechSynthesisUtterance(text)
      utter.lang = 'zh-CN'
      utter.rate = 0.95
      window.speechSynthesis.speak(utter)
    } catch (e) {
      // 无语音引擎时仅显示文字
    }
  }
}

async function askVoice() {
  const text = $('voiceText').value.trim()
  const result = $('voiceResult')
  if (!text) { result.textContent = '请先输入或说出查询内容'; result.style.display = 'block'; return }
  result.style.display = 'block'
  result.textContent = '正在查询后端...'
  try {
    const data = await api('/voice/query', {
      method: 'POST',
      body: JSON.stringify({ text, elderUserId: 1 })
    })
    result.textContent = `【播报】${data.answer}\n【意图】${data.intent} · ${data.engine}`
    speak(data.answer)
    await checkBackend()
  } catch (e) {
    result.textContent = `查询失败：${e.message}（未使用假数据替代）`
  }
}

// 防误触：二次确认大按钮 + 长按确认
let holdTimer = null
function startHold() {
  clearTimeout(holdTimer)
  holdTimer = setTimeout(() => {
    $('callConfirm').classList.add('active')
    holdTimer = null
  }, 2000)
}
function cancelHold() { clearTimeout(holdTimer); holdTimer = null }

$('btn-call').addEventListener('click', () => $('callConfirm').classList.add('active'))
$('btn-call').addEventListener('pointerdown', startHold)
$('btn-call').addEventListener('pointerup', cancelHold)
$('btn-call').addEventListener('pointerleave', cancelHold)
$('btn-call-confirm').addEventListener('click', () => {
  $('callConfirm').classList.remove('active')
  setStatus('亲情通话为演示入口占位：未接通真实通话（防误触确认已生效）。')
})
$('btn-call-cancel').addEventListener('click', () => $('callConfirm').classList.remove('active'))

$('btn-health').addEventListener('click', () => showPanel('health'))
$('btn-health-refresh').addEventListener('click', loadHealth)
$('btn-voice').addEventListener('click', () => showPanel('voice'))
$('btn-ask').addEventListener('click', askVoice)
document.querySelectorAll('[data-back]').forEach(b => b.addEventListener('click', () => showPanel('home')))
$('apiBase').addEventListener('change', checkBackend)

const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
$('speechCap').textContent = SpeechRecognition
  ? '当前浏览器支持 Web Speech API 语音识别；不支持或拒绝麦克风时可直接点「查询并播报」文本兜底。'
  : '当前浏览器不支持 Web Speech API，请使用文本输入兜底查询。'
if (SpeechRecognition) {
  $('btn-mic').addEventListener('click', () => {
    const rec = new SpeechRecognition()
    rec.lang = 'zh-CN'
    rec.interimResults = false
    rec.maxAlternatives = 1
    rec.onresult = (event) => {
      $('voiceText').value = event.results[0][0].transcript
      askVoice()
    }
    rec.onerror = (event) => {
      $('speechCap').textContent = `语音识别不可用（${event.error}），请使用下方文本输入兜底。`
    }
    rec.start()
    setStatus('正在聆听，请说「帮我查一下上次量的血压」...')
  })
} else {
  $('btn-mic').disabled = true
}

function updateClock() {
  const d = new Date()
  $('clock').textContent = d.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}
updateClock()
setInterval(updateClock, 30000)
checkBackend()
