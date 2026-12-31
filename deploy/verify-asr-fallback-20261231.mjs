#!/usr/bin/env node
/**
 * ASR 降级修复验收（只读；不访问凭证、不打印令牌）。
 * 覆盖：源码断言（录音前降级、不启动 MediaRecorder）、后端诚实文案、版本/打包/下载页同步、
 * 公网接口与直链、截图产物。结果写入 docs/asr-fallback-evidence-20261231.txt。
 * 用法：node deploy/verify-asr-fallback-20261231.mjs
 */
import { createHash } from 'node:crypto'
import { existsSync, readFileSync, statSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve(REPO, 'docs/asr-fallback-evidence-20261231.txt')
const EXPECT_MSG = '服务端语音转写未接入，可打字输入'
const EXPECT_APP_MSG = '这台手机没有系统语音识别，服务端转写也未接入，请在下方打字查询'
const EXPECT_VERSION = '2.0.12'
const EXPECT_CODE = 14
const APK = resolve(REPO, '.runtime/apks/anban-2.0.12.apk')

const lines = []
let pass = 0
let fail = 0
const check = (ok, name, detail = '') => {
  if (ok) pass += 1
  else fail += 1
  lines.push(`[${ok ? 'PASS' : 'FAIL'}] ${name}${detail ? ' | ' + detail : ''}`)
}
const read = rel => readFileSync(resolve(REPO, rel), 'utf8')
const sha256 = buf => createHash('sha256').update(buf).digest('hex')

lines.push('# ASR 降级修复验收证据（2026-12-31）', '')

// ---------- 1. 源码复核：降级提示必须在录音前出现 ----------
lines.push('--- 1. 安伴 VoiceScreen.kt 源码复核 ---', '')
const voice = read('android-robot/app/src/main/java/com/eldercare/robot/ui/VoiceScreen.kt')
const startVoice = voice.slice(voice.indexOf('startVoice = {'), voice.indexOf('// 录音波形与计时'))
check(startVoice.length > 100, '已定位 startVoice 点击入口')
check(!/startAudioCapture/.test(voice), '已移除录音上传分支 startAudioCapture（无死代码）')
check(!/MediaRecorder\s*\(/.test(startVoice), 'startVoice 不再创建 MediaRecorder，不存在录完才提示')
check(!/startVoiceCapture\s*\(/.test(startVoice), 'startVoice 自身不进入 RECORDING 状态')
check(/SpeechRecognizer\.isRecognitionAvailable\(context\)/.test(startVoice), '点按后先判断系统语音识别是否可用')
check(/startSystemSpeech\(\)/.test(startVoice), '系统识别可用时仍走 startSystemSpeech')
const elseBranch = startVoice.match(/else\s*\{\s*(?:\/\/[^\n]*\n\s*)*viewModel\.setAsrUnavailable\("([^"]+)"\)\s*\}/)
check(Boolean(elseBranch) && elseBranch[1] === EXPECT_APP_MSG, '无系统识别时直接 setAsrUnavailable（录音前降级）', elseBranch ? elseBranch[1] : '未匹配')
check(startVoice.indexOf('setAsrUnavailable') > startVoice.indexOf('isRecognitionAvailable'),
  '降级提示分支位于识别可用性判断之后、早于任何录音动作')
check(voice.includes('VoicePhase.ASR_UNAVAILABLE -> "语音识别不可用"'), '降级后状态文案为「语音识别不可用」（非「正在录音」）')
check(voice.includes('if (state.asrFallback != null && state.phase == VoiceViewModel.VoicePhase.ASR_UNAVAILABLE)'), '降级提示卡在 ASR_UNAVAILABLE 状态渲染')
check(voice.includes('if (fallbackActive) Modifier.border(2.dp, tokens.Warn'), '降级时文字输入区橙色高亮兜底')
check(!voice.includes('录音无法启动，请检查麦克风权限；当前设备不支持语音识别'), '旧「录音无法启动」兜底文案随录音分支一并移除')

// ---------- 2. 后端诚实文案与契约 ----------
lines.push('', '--- 2. 后端 VoiceController / NoopVoiceAsrService / 测试 ---', '')
const controller = read('backend/src/main/java/com/eldercare/controller/VoiceController.java')
const noop = read('backend/src/main/java/com/eldercare/service/NoopVoiceAsrService.java')
const itTest = read('backend/src/test/java/com/eldercare/ElderCareIntegrationTest.java')
check(controller.includes(`ASR_UNAVAILABLE_MESSAGE = "${EXPECT_MSG}"`), 'VoiceController 不可用文案已更新', EXPECT_MSG)
check(controller.includes('if (!voiceAsrService.isAvailable())') && controller.includes('new VoiceResponseData(false, null, ASR_UNAVAILABLE_MESSAGE)'),
  '未接入 ASR 时返回 asrAvailable=false、transcript=null、不伪造文本')
check(/return false;/.test(noop) && /return null;/.test(noop), 'NoopVoiceAsrService 保持不可用且不生成假转写')
check(noop.includes(EXPECT_MSG), 'NoopVoiceAsrService 注释与新文案一致')
check(itTest.includes(`.value("${EXPECT_MSG}")`) && itTest.includes('jsonPath("$.data.asrAvailable").value(false)'),
  '后端集成测试断言 asrAvailable=false 与新的诚实文案')

// ---------- 3. 版本、打包与下载页同步 ----------
lines.push('', '--- 3. 版本递增、APK 产物与下载页快照 ---', '')
const gradle = read('android-robot/app/build.gradle.kts')
check(new RegExp(`versionCode\\s*=\\s*${EXPECT_CODE}\\b`).test(gradle), `安伴 versionCode = ${EXPECT_CODE}`)
check(gradle.includes(`versionName = "${EXPECT_VERSION}"`), `安伴 versionName = ${EXPECT_VERSION}`)
check(existsSync(APK), '.runtime/apks/anban-2.0.12.apk 存在')
const apkBuf = existsSync(APK) ? readFileSync(APK) : Buffer.alloc(0)
const apkSha = sha256(apkBuf)
const apkSize = apkBuf.length
check(apkSize > 17_000_000, 'APK 体积正常', `${apkSize} 字节`)
const versions = JSON.parse(read('backend/src/main/resources/app-versions.json'))
const anbanLatest = versions.filter(v => v.appKey === 'anban')[0]
check(anbanLatest.versionName === EXPECT_VERSION && anbanLatest.versionCode === EXPECT_CODE, 'app-versions.json 最新 anban 为 2.0.12 / 14')
check(anbanLatest.sha256 === apkSha && anbanLatest.fileSize === apkSize, 'app-versions.json 的 SHA-256 与字节数和 APK 一致', `${apkSha} / ${apkSize}`)
check(anbanLatest.downloadUrl === '/download/anban-2.0.12.apk', 'app-versions.json downloadUrl 指向 2.0.12')
const html = read('deploy/download/index.html')
const anbanSection = html.slice(html.indexOf('id="anban"'), html.indexOf('id="health"'))
check(anbanSection.includes(`data-field="version">${EXPECT_VERSION}<`) || html.includes(`data-field="version">${EXPECT_VERSION}<`), '下载页快照版本为 2.0.12')
check(html.includes('href="/download/anban-2.0.12.apk"'), '下载页主按钮指向 /download/anban-2.0.12.apk')
check(html.includes(`SHA256: ${apkSha}`), '下载页快照 SHA-256 与 APK 一致')
check(html.includes('data-field="versionCode">14 (versionCode 14)<'), '下载页快照 versionCode 14')
check(html.includes('data-field="bytes">18,815,287 字节<'), '下载页快照精确字节 18,815,287')
check(html.includes("anban: '2.0.12'"), '下载页 CURRENT.anban = 2.0.12')
check(html.includes('href="/download/anban-2.0.11.apk" download>2.0.11</a>'), '下载页历史区保留 2.0.11 条目（原最新版降为历史）')
check(read('deploy/nginx.conf').includes('location = /download/anban-2.0.12.apk'), 'nginx 白名单已登记 2.0.12 直链')
check(read('deploy/sync-www.sh').includes('anban-2.0.12.apk'), 'sync-www.sh 定向同步清单已含 2.0.12')

// ---------- 4. 截图产物 ----------
lines.push('', '--- 4. 截图（Compose 令牌 1:1 渲染，非真机实拍）---', '')
const shotDir = resolve(REPO, 'docs/screenshots/asr-fallback-20261231')
const shotIdle = resolve(shotDir, '01-voice-idle.png')
const shotFallback = resolve(shotDir, '02-voice-asr-unavailable.png')
check(existsSync(shotIdle) && statSync(shotIdle).size > 30000, '01 点按前空闲态截图存在', existsSync(shotIdle) ? `${statSync(shotIdle).size} 字节` : '缺失')
check(existsSync(shotFallback) && statSync(shotFallback).size > 30000, '02 点按后降级态截图存在', existsSync(shotFallback) ? `${statSync(shotFallback).size} 字节` : '缺失')
if (existsSync(shotIdle) && existsSync(shotFallback)) {
  check(sha256(readFileSync(shotIdle)) !== sha256(readFileSync(shotFallback)), '空闲态与降级态截图内容不同（确有状态变化）')
}

// ---------- 5. 公网实测 ----------
lines.push('', '--- 5. 公网实测 ---', '')
const getJson = async url => {
  const r = await fetch(url, { signal: AbortSignal.timeout(20000) })
  return { status: r.status, json: await r.json() }
}
try {
  const { status, json } = await getJson(`${BASE}/api/app-versions/anban/latest?currentVersion=2.0.11`)
  const d = json.data || {}
  check(status === 200 && d.latestVersion === EXPECT_VERSION && d.versionCode === EXPECT_CODE, '公网 latest 接口返回 2.0.12 / 14', `${d.latestVersion} (${d.versionCode})`)
  check(d.sha256 === apkSha && d.fileSize === apkSize, '公网 latest 接口 SHA-256/字节与本地 APK 一致')
  check(d.downloadUrl === '/download/anban-2.0.12.apk', '公网 latest 接口 downloadUrl 指向 2.0.12')
} catch (e) {
  check(false, '公网 latest 接口可达', String(e.message || e))
}
try {
  const r = await fetch(`${BASE}/download/`, { signal: AbortSignal.timeout(20000) })
  const page = await r.text()
  check(r.status === 200 && page.includes('data-field="version">2.0.12<') && page.includes('/download/anban-2.0.12.apk') && page.includes(apkSha),
    '公网下载页展示 2.0.12 版本、直链与 SHA-256')
} catch (e) {
  check(false, '公网下载页可达', String(e.message || e))
}
try {
  const r = await fetch(`${BASE}/download/anban-2.0.12.apk`, { method: 'HEAD', signal: AbortSignal.timeout(20000) })
  const len = Number(r.headers.get('content-length') || 0)
  const type = r.headers.get('content-type') || ''
  check(r.status === 200 && len === apkSize && type.includes('android.package-archive'),
    '公网 2.0.12 APK 直链可下载且字节/类型一致', `HTTP ${r.status}, ${len} 字节, ${type}`)
} catch (e) {
  check(false, '公网 APK 直链可达', String(e.message || e))
}
try {
  const r = await fetch(`${BASE}/api/voice/asr`, {
    method: 'POST',
    headers: { 'Content-Type': 'multipart/form-data' },
    body: new FormData(),
    signal: AbortSignal.timeout(20000),
  })
  check(r.status === 401 || r.status === 403, '公网 /api/voice/asr 未登录被拒绝', `HTTP ${r.status}`)
} catch (e) {
  check(false, '公网 /api/voice/asr 未登录校验', String(e.message || e))
}
try {
  const loginRes = await fetch(`${BASE}/api/auth/demo-login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}', signal: AbortSignal.timeout(20000),
  })
  const login = await loginRes.json()
  const token = login?.data?.accessToken
  check(Boolean(token), '公网 demo-login 取得临时演示令牌（不落盘不打印）')
  if (token) {
    const fd = new FormData()
    fd.append('audio', new Blob([new Uint8Array([0, 1, 2])], { type: 'audio/mp4' }), 'demo.m4a')
    const r = await fetch(`${BASE}/api/voice/asr`, {
      method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: fd, signal: AbortSignal.timeout(20000),
    })
    const j = await r.json()
    const d = j.data || {}
    check(r.status === 200 && j.code === 0 && d.asrAvailable === false && d.transcript === null && d.message === EXPECT_MSG,
      '公网 /api/voice/asr 真调返回 asrAvailable=false、不伪造转写、新文案', JSON.stringify({ asrAvailable: d.asrAvailable, transcript: d.transcript, message: d.message }))
  }
} catch (e) {
  check(false, '公网 /api/voice/asr 真调', String(e.message || e))
}

lines.push('', `总计: ${pass} PASS / ${fail} FAIL`, '')
writeFileSync(OUT, lines.join('\n'))
console.log(lines.join('\n'))
process.exit(fail === 0 ? 0 : 1)
