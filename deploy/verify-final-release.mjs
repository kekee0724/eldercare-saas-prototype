#!/usr/bin/env node
/**
 * 四 App 整批发布公网复测（脱敏证据，不记录令牌/验证码/Cookie）。
 * 用法：node deploy/verify-final-release.mjs
 */
import { readFileSync, writeFileSync, mkdtempSync, rmSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const BASE = 'https://eldercare.0520888.xyz'
const REPO = process.cwd()
const sha = buf => createHash('sha256').update(buf).digest('hex')
const lines = []
let passed = 0

function ok(cond, label, detail = '') {
  if (!cond) { console.error('FAIL:', label, detail); process.exitCode = 1; throw new Error(label) }
  passed++
  lines.push(`[PASS ${String(passed).padStart(2, '0')}] ${label}${detail ? ' | ' + detail : ''}`)
  console.log(`[PASS ${String(passed).padStart(2, '0')}] ${label}${detail ? ' | ' + detail : ''}`)
}

async function get(path) {
  const res = await fetch(BASE + path, { redirect: 'manual', signal: AbortSignal.timeout(30000) })
  return { status: res.status, headers: res.headers, buf: Buffer.from(await res.arrayBuffer()) }
}

const TMP = mkdtempSync(resolve(tmpdir(), 'eldercare-verify-'))
function curlGet(path, outName) {
  const out = resolve(TMP, outName)
  const hdr = resolve(TMP, outName + '.hdr')
  execFileSync('curl', ['-fsSL', '--connect-timeout', '30', '--max-time', '600', '--retry', '1', '-o', out, '-D', hdr, BASE + path], { stdio: 'pipe' })
  const headerText = readFileSync(hdr, 'utf8')
  const codes = [...headerText.matchAll(/HTTP\/\S+\s+(\d+)/g)].map(m => Number(m[1]))
  const status = codes.length ? codes[codes.length - 1] : 0
  const disposition = (headerText.match(/content-disposition:\s*([^\r\n]+)/i) || [])[1] || '-'
  return { status, buf: readFileSync(out), disposition }
}

const local = p => readFileSync(resolve(REPO, p))
const postJson = (path, body, token) => fetch(BASE + path, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
  body: JSON.stringify(body),
  signal: AbortSignal.timeout(30000),
})

lines.push('四 App 整批交付（安伴 2.0.4 / 安伴健康 1.1.0 / 安伴服务 1.0.2 / 安伴管家 1.0.0）公网复测证据（脱敏，2026-12-31）')
lines.push(`Base: ${BASE}`)
lines.push('')

lines.push('--- 1. 页面、静态资源与公开版本接口 200 ---')
for (const p of [
  '/', '/app/', '/admin/', '/iot/', '/robot/', '/download/', '/api/system/health',
  '/favicon.ico', '/favicon.png', '/app/static/anban-icon.png', '/shared/i18n.js',
  '/download/anban-icon.png', '/download/anban-health-icon.png',
  '/download/anban-service-icon.png', '/download/anban-guanjia-icon.png',
  '/design/anban-family-icon-gemini.jpg', '/design/anban-guanjia-icon-gemini.jpg',
  '/design/anban-health-icon-gemini.jpg'
]) {
  const r = await get(p)
  ok(r.status === 200, `GET ${p} → 200`, `${r.buf.length} bytes`)
}

const versionsJson = JSON.parse(readFileSync(resolve(REPO, 'backend/src/main/resources/app-versions.json'), 'utf8'))
const CURRENT = { anban: '2.0.4', health: '1.1.0', service: '1.0.2', admin: '1.0.0' }
const EXPECTED_HISTORY_COUNT = { anban: 4, health: 2, service: 3, admin: 1 }
const latestMap = {}
for (const appKey of Object.keys(CURRENT)) {
  const lr = await get(`/api/app-versions/${appKey}/latest?currentVersion=${CURRENT[appKey]}`)
  const lj = JSON.parse(lr.buf.toString('utf8'))
  ok(lr.status === 200 && lj?.code === 0, `GET /api/app-versions/${appKey}/latest → 200`)
  const d = lj?.data || {}
  for (const field of ['appKey', 'latestVersion', 'versionCode', 'releaseDate', 'forceUpdate',
    'minSupportedVersion', 'downloadUrl', 'sha256', 'fileSize', 'changelog', 'history', 'hasUpdate']) {
    ok(field in d, `${appKey} latest 含字段 ${field}`)
  }
  ok(d.latestVersion === CURRENT[appKey] && d.hasUpdate === false,
    `${appKey} 当前版本 ${CURRENT[appKey]} 无更新`, `latestVersion=${d.latestVersion}`)
  ok(Array.isArray(d.history) && d.history.length === EXPECTED_HISTORY_COUNT[appKey],
    `${appKey} 历史版本数真实不编造`, `${d.history?.length} 条`)
  const hr = await get(`/api/app-versions/${appKey}/history`)
  const hj = JSON.parse(hr.buf.toString('utf8'))
  ok(hr.status === 200 && hj?.code === 0 && hj.data?.length === EXPECTED_HISTORY_COUNT[appKey],
    `GET /api/app-versions/${appKey}/history → 200`, `${hj.data?.length} 条`)
  const expected = versionsJson.find(v => v.appKey === appKey && v.versionName === CURRENT[appKey])
  ok(d.sha256 === expected.sha256 && d.fileSize === expected.fileSize && d.downloadUrl === expected.downloadUrl,
    `${appKey} 版本接口与 app-versions.json 一致`, `${d.sha256}`)
  latestMap[appKey] = d
}

lines.push('')
lines.push('--- 2. 旧别名兼容、分段比较、未知与非法版本 ---')
const alias = await get('/api/app-versions/anban-family/latest?currentVersion=1.0.1')
const aliasJ = JSON.parse(alias.buf.toString('utf8'))
ok(alias.status === 200 && aliasJ?.data?.appKey === 'service' && aliasJ?.data?.hasUpdate === true,
  '旧别名 anban-family 映射到 service 且 1.0.1 → 1.0.2 有更新')
const seg = await get('/api/app-versions/service/latest?currentVersion=1.9.0')
const segJ = JSON.parse(seg.buf.toString('utf8'))
ok(seg.status === 200 && segJ?.data?.hasUpdate === false, '分段数值比较：1.0.2 不误判为高于 1.9.0')
const unknown = await get('/api/app-versions/unknown-app/latest')
ok(unknown.status === 404, '未知 appKey → 404')
const badVer = await get('/api/app-versions/anban/latest?currentVersion=abc')
ok(badVer.status === 400, '非法版本号 abc → 400')

lines.push('')
lines.push('--- 3. 四 APK 直链、字节数、SHA-256 与下载页三方一致 ---')
const APKS = [
  ['/download/anban-2.0.4.apk', '.runtime/apks/anban-2.0.4.apk', 'anban-2.0.4.apk'],
  ['/download/anban-health-1.1.0.apk', '.runtime/apks/anban-health-1.1.0.apk', 'anban-health-1.1.0.apk'],
  ['/download/anban-service-1.0.2.apk', '.runtime/apks/anban-service-1.0.2.apk', 'anban-service-1.0.2.apk'],
  ['/download/anban-guanjia-1.0.0.apk', '.runtime/apks/anban-guanjia-1.0.0.apk', 'anban-guanjia-1.0.0.apk'],
  ['/download/anban-2.0.3.apk', '.runtime/apks/anban-2.0.3.apk', 'anban-2.0.3.apk'],
  ['/download/anban-2.0.2.apk', '.runtime/apks/anban-2.0.2.apk', 'anban-2.0.2.apk'],
  ['/download/anban-2.0.1.apk', '.runtime/apks/anban-2.0.1.apk', 'anban-2.0.1.apk'],
  ['/download/anban-bp-simulator-1.0.0.apk', 'deploy/download/anban-bp-simulator-1.0.0.apk', 'anban-bp-simulator-1.0.0.apk'],
  ['/download/eldercare-uniapp-1.0.1.apk', '.runtime/apks/eldercare-uniapp-1.0.1.apk', 'eldercare-uniapp-1.0.1.apk'],
  ['/download/eldercare-uniapp-1.0.0.apk', '.runtime/apks/eldercare-uniapp-1.0.0.apk', 'eldercare-uniapp-1.0.0.apk']
]
const dl = await get('/download/')
const dlHtml = dl.buf.toString('utf8')
for (const [url, localPath, name] of (process.env.QUICK === '1' ? APKS.slice(0, 4) : APKS)) {
  const r = curlGet(url, name)
  const src = local(localPath)
  const hash = sha(r.buf)
  ok(r.status === 200, `GET ${url} → 200`, `content-disposition=${r.disposition}`)
  ok(r.buf.length === src.length, `${name} 远端字节数与源文件一致`, `${r.buf.length} bytes`)
  ok(hash === sha(src), `${name} 远端 SHA-256 与源文件一致`, hash)
  ok(dlHtml.includes(hash), `${name} SHA-256 与下载页标注一致`, hash)
}
rmSync(TMP, { recursive: true, force: true })

lines.push('')
lines.push('--- 4. 下载页四卡、双语、旧名清零（仅历史曾用名）与图标区分 ---')
for (const needle of [
  'data-app="anban"', 'data-app="health"', 'data-app="service"', 'data-app="admin"',
  '安伴健康', '安伴服务', 'Anban Service', '安伴管家', 'Anban Manager',
  '1.0.2', '2.0.4', '1.1.0',
  '/download/anban-health-icon.png', '/download/anban-service-icon.png', '/download/anban-guanjia-icon.png',
  '/api/app-versions/', 'data-history="anban"', 'data-history="health"', 'data-history="service"', 'data-history="admin"'
]) {
  ok(dlHtml.includes(needle), `下载页包含 ${needle}`)
}
for (const appKey of Object.keys(CURRENT)) {
  ok(dlHtml.includes(latestMap[appKey].sha256), `下载页与 ${appKey} 版本接口 SHA 同源`)
}
const outsideHist = dlHtml.replace(/<details class="hist">[\s\S]*?<\/details>/g, '')
ok(!outsideHist.includes('安伴家属') && !outsideHist.includes('Anban Family'),
  '下载页主内容区旧名「安伴家属 / Anban Family」清零')
ok((dlHtml.match(/安伴家属 \/ Anban Family/g) || []).length === 4,
  '旧名仅保留在历史版本曾用名说明中（中文 i18n 属性+文本各 2 条）', `${(dlHtml.match(/安伴家属 \/ Anban Family/g) || []).length} 处`)
ok((dlHtml.match(/data-i18n-zh=/g) || []).length >= 30,
  '下载页中英双语覆盖完整', `${(dlHtml.match(/data-i18n-zh=/g) || []).length} zh / ${(dlHtml.match(/data-i18n-en=/g) || []).length} en`)
ok((dlHtml.match(/data-debug-only/g) || []).length >= 10, '技术字段保持 debug 门控')
ok(!dlHtml.includes('127.0.0.1:') && !dlHtml.includes('localhost:'), '下载页不写死本机地址与端口')

const siteHtml = (await get('/')).buf.toString('utf8')
const appHtml = (await get('/app/')).buf.toString('utf8')
ok(!siteHtml.includes('安伴家属') && !siteHtml.includes('Anban Family'), '官网首页旧名清零')
ok(siteHtml.includes('安伴服务') && siteHtml.includes('安伴健康') && siteHtml.includes('安伴管家'), '官网四 App 文案同步')
ok(siteHtml.includes('身份归属：安伴终端默认以老人本人身份进入') && siteHtml.includes('梁志远'), '官网老人本人身份归属文案保留')
const h5Bundle = (appHtml.match(/\/app\/assets\/index-[^"']+\.js/) || [])[0]
ok(!!h5Bundle, 'H5 构建产物包含主脚本')
if (h5Bundle) {
  const js = (await get(h5Bundle)).buf.toString('utf8')
  ok(js.includes('安伴服务') && js.includes('Anban Service'), 'H5 构建产物同步安伴服务名称')
  ok(js.includes('梁秀兰的健康记录'), 'H5 健康记录标题带老人名')
  ok(js.includes('检查更新') && js.includes('版本记录'), 'H5 手动检查更新与版本记录入口已构建')
}

const ICONS = [
  ['/download/anban-icon.png', 'deploy/download/anban-icon.png'],
  ['/download/anban-health-icon.png', 'deploy/download/anban-health-icon.png'],
  ['/download/anban-service-icon.png', 'deploy/download/anban-service-icon.png'],
  ['/download/anban-guanjia-icon.png', 'deploy/download/anban-guanjia-icon.png'],
  ['/favicon.png', 'deploy/www/site/favicon.png'],
  ['/app/static/anban-icon.png', 'frontend-uniapp/dist/build/h5/static/anban-icon.png']
]
const iconShas = {}
for (const [url, localPath] of ICONS) {
  const r = await get(url)
  const h = sha(r.buf)
  iconShas[url] = h
  ok(h === sha(local(localPath)), `${url} 与本地派生图一致`, h)
}
const appIconHashes = [
  iconShas['/download/anban-icon.png'], iconShas['/download/anban-health-icon.png'],
  iconShas['/download/anban-service-icon.png'], iconShas['/download/anban-guanjia-icon.png']
]
ok(new Set(appIconHashes).size === 4, '四 App 图标哈希互不相同', appIconHashes.map(h => h.slice(0, 8)).join(' / '))

lines.push('')
lines.push('--- 5. 手机号预绑定登录链路与过期恢复（不打印令牌/验证码） ---')
const AUTH_PHONE = '13800000001'
const bind = await get('/api/public/phone-binding?phone=' + AUTH_PHONE)
const bindJ = JSON.parse(bind.buf.toString('utf8'))
ok(bind.status === 200 && bindJ?.data?.elderName === '梁秀兰' && bindJ?.data?.tenantId === 'T-DEMO-001',
  'GET /api/public/phone-binding 返回预绑定老人梁秀兰与机构 T-DEMO-001')
const unbound = await get('/api/public/phone-binding?phone=13999999999')
ok(unbound.status === 200 && !unbound.buf.toString('utf8').includes('accessToken'),
  '未绑定手机号返回人话提示且不返回凭证')
const sms = await postJson('/api/auth/sms-code', { tenantId: bindJ.data.tenantId, phone: AUTH_PHONE })
const smsJ = await sms.json()
ok(sms.status === 200 && typeof smsJ?.data?.demoCode === 'string' && smsJ.data.demoCode.length === 6,
  'POST /api/auth/sms-code 真演示发码接口可用（验证码不打印）')
const elderLogin = await postJson('/api/auth/elder-login', { phone: AUTH_PHONE, code: smsJ.data.demoCode })
const eJ = await elderLogin.json()
const e = eJ?.data || {}
ok(elderLogin.status === 200 && e.role === 'ELDER' && e.identity === 'ELDER_SELF'
  && e.elderUserId === 1 && e.elderName === '梁秀兰' && e.familyName === '梁志远',
  'POST /api/auth/elder-login 不传 tenantId 自动带入机构并绑定梁秀兰', `elder=${e.elderName} family=${e.familyName}`)
const refresh = await postJson('/api/auth/refresh', { refreshToken: e.refreshToken })
const rJ = await refresh.json()
ok(refresh.status === 200 && rJ?.data?.accessToken && rJ?.data?.refreshToken !== e.refreshToken,
  'POST /api/auth/refresh 轮换令牌成功（令牌值不打印）')
const staleRefresh = await postJson('/api/auth/refresh', { refreshToken: e.refreshToken })
ok(staleRefresh.status === 401 || staleRefresh.status === 400, '旧 refreshToken 作废，触发客户端自动重登')
const token = rJ.data.accessToken
const staffLogin = await postJson('/api/auth/demo-login', {})
const staffJ = await staffLogin.json()
ok(staffLogin.status === 200 && staffJ?.data?.accessToken, 'POST /api/auth/demo-login 获取设备上报演示身份（令牌不打印）')
const staffToken = staffJ.data.accessToken
const elderWrite = await postJson('/api/iot/readings', {
  deviceId: 'DEMO-MULTI-001', elderUserId: 1, recordType: 'HEART_RATE', heartRate: 70, protocol: 'HTTP'
}, token)
ok(elderWrite.status === 403, '长辈本人身份越权上报被拒绝（只读本人健康与语音助手）')

lines.push('')
lines.push('--- 6. 多指标上报、最新缓存/历史/语音同值与异常告警（不打印令牌） ---')
const bpBase = await fetch(BASE + '/api/health/elder/1/latest?recordType=BLOOD_PRESSURE', {
  headers: { Authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(30000),
})
const bpJ = await bpBase.json()
ok(bpBase.status === 200 && bpJ?.data?.systolic === 138 && bpJ?.data?.diastolic === 86,
  '血压基线 138/86 未被多指标上报覆盖')
const normalCases = [
  { recordType: 'BLOOD_GLUCOSE', glucoseValue: 6.2, glucoseContext: 'FASTING', expect: '6.2', question: '帮我查一下最近一次血糖' },
  { recordType: 'BLOOD_OXYGEN', spo2: 97, expect: '97', question: '帮我查一下血氧' },
  { recordType: 'BODY_TEMPERATURE', temperature: 36.6, expect: '36.6', question: '帮我查一下体温' },
  { recordType: 'HEART_RATE', heartRate: 72, expect: '72', question: '帮我查一下心率' }
]
for (const c of normalCases) {
  const reading = {
    deviceId: 'DEMO-MULTI-001', elderUserId: 1, recordType: c.recordType, protocol: 'HTTP',
    glucoseValue: c.glucoseValue, glucoseContext: c.glucoseContext, spo2: c.spo2,
    temperature: c.temperature, heartRate: c.heartRate
  }
  const rep = await postJson('/api/iot/readings', reading, staffToken)
  const repJ = await rep.json()
  ok(rep.status === 200 && repJ?.code === 0, `POST /api/iot/readings 上报 ${c.recordType} → 200`)
  const latest = await fetch(BASE + `/api/health/elder/1/latest?recordType=${c.recordType}`, {
    headers: { Authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(30000),
  })
  const latestJ = await latest.json()
  const field = c.recordType === 'BLOOD_GLUCOSE' ? 'glucoseValue'
    : c.recordType === 'BLOOD_OXYGEN' ? 'spo2'
      : c.recordType === 'BODY_TEMPERATURE' ? 'temperature' : 'heartRate'
  ok(latest.status === 200 && String(latestJ?.data?.[field]) === c.expect,
    `${c.recordType} 最新缓存读到 ${c.expect}`)
  const hist = await fetch(BASE + `/api/health/records?elderUserId=1&recordType=${c.recordType}`, {
    headers: { Authorization: 'Bearer ' + token }, signal: AbortSignal.timeout(30000),
  })
  const histJ = await hist.json()
  ok(hist.status === 200 && Array.isArray(histJ?.data) && histJ.data.length >= 1,
    `${c.recordType} 历史接口可读到入库记录`)
  const voice = await postJson('/api/voice/query', { text: c.question, elderUserId: 1, mode: 'rule' }, token)
  const voiceJ = await voice.json()
  ok(voice.status === 200 && String(voiceJ?.data?.answer).includes(c.expect)
    && String(voiceJ?.data?.disclaimer).includes('数值来自数据库'),
    `AI 语音查 ${c.recordType} 与数据库同值，且声明数值来自数据库`, `${c.expect}`)
}
const abnormal = await postJson('/api/iot/readings', {
  deviceId: 'DEMO-MULTI-001', elderUserId: 1, recordType: 'BLOOD_OXYGEN', spo2: 91, protocol: 'HTTP'
}, staffToken)
const abJ = await abnormal.json()
ok(abnormal.status === 200 && abJ?.code === 0, '血氧异常值 91% 上报 → 200')
const notes = await fetch(BASE + '/api/notifications?familyUserId=2', {
  headers: { Authorization: 'Bearer ' + staffToken }, signal: AbortSignal.timeout(30000),
})
const notesJ = await notes.json()
ok(notes.status === 200 && JSON.stringify(notesJ?.data || []).includes('血氧'),
  '异常上报触发家属站内通知记录')

lines.push('')
lines.push(`结论: PASS — ${passed} 项公网复测全部通过。`)
lines.push('说明: 不含令牌、Cookie、验证码或任何真实个人信息。')
writeFileSync(resolve(REPO, 'docs/final-release-public-evidence.txt'), lines.join('\n') + '\n', 'utf8')
