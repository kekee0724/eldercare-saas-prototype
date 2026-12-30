#!/usr/bin/env node
/**
 * 第 4) 条：模拟血压计独立下载卡 + 官网入口公网硬验收（脱敏证据，不记录令牌）
 * 用法：node deploy/verify-bp-download-live.mjs
 * 输出：docs/bp-download-public-evidence.txt
 */
import { writeFileSync, readFileSync } from 'node:fs'
import { createHash } from 'node:crypto'

const BASE = 'https://eldercare.0520888.xyz'
const BP_APK = '/download/anban-bp-simulator-1.0.0.apk'
const ANBAN_APK = '/download/anban-2.0.1.apk'
const EXPECTED_ANBAN_SHA = 'cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923'
const lines = []
const log = (s) => { lines.push(s); console.log(s) }
let passed = 0
const assert = (cond, name, detail = '') => {
  if (!cond) throw new Error('FAIL: ' + name + (detail ? ' | ' + detail : ''))
  passed++
  log(`[PASS ${String(passed).padStart(2, '0')}] ${name}${detail ? ' | ' + detail : ''}`)
}
const sha = (buf) => createHash('sha256').update(buf).digest('hex')
const sleep = (ms) => new Promise(r => setTimeout(r, ms))

async function get(path) {
  for (let i = 0; i < 3; i++) {
    try {
      const r = await fetch(BASE + path, { headers: { 'User-Agent': 'curl/8.0' } })
      const buf = Buffer.from(await r.arrayBuffer())
      return { status: r.status, buf, text: buf.toString('utf8'), headers: r.headers }
    } catch (e) {
      if (i === 2) throw e
      await sleep(800)
    }
  }
}

log('=== 模拟血压计独立下载卡 + 官网入口 公网硬验收（脱敏证据） ===')
log('time=' + new Date().toISOString() + ' base=' + BASE)

log('\n--- 1. 全站入口 200 ---')
for (const p of ['/', '/app/', '/robot/', '/download/', '/iot/', '/admin/', '/api/system/health']) {
  const r = await get(p)
  assert(r.status === 200, `GET ${p} -> 200`, `${r.buf.length} bytes`)
}

log('\n--- 2. 下载页独立卡内容断言 ---')
const dl = await get('/download/')
const dlText = dl.text
assert(dl.status === 200, 'GET /download/ -> 200')
assert(dlText.includes('id="bp-simulator"'), '新增独立卡锚点 id="bp-simulator"')
assert(dlText.includes('新增独立包') && dlText.includes('模拟血压计 · 安伴模拟血压计'), '独立卡标题与新增独立包标识')
assert(dlText.includes('1.0.0 (versionCode 1)') && dlText.includes('16.59 MB') && dlText.includes('17,399,836'), '版本与大小标注')
assert(dlText.includes('com.eldercare.bpsimulator'), '独立包名标注')
assert(dlText.includes('e152d4ba449158b33882aeac47ea477e3a077f8c3f3b6ffda323ace7a81de172'), 'SHA-256 标注')
assert(dlText.includes(`href="${BP_APK}"`), '模拟血压计 APK 直链存在')
assert(dlText.includes('安装与使用说明') && dlText.includes('与安伴机器人 App 的关系'), '安装说明与关系说明齐备')
assert(dlText.includes('模拟血压计上报 → 系统（MQTT/HTTP 入库与告警）→ 安伴机器人 App'), '关系链路：血压计上报→系统→安伴语音查')
assert(dlText.includes('预览版待确认、未定版'), '图标待确认红线口径保留')
assert(dlText.includes('本轮不替换安伴机器人 App 的 APK 与图标'), '安伴机器人 App 不替换说明')
assert(dlText.includes(`href="${ANBAN_APK}"`) && dlText.includes('2.0.1') && dlText.includes(EXPECTED_ANBAN_SHA), '安伴机器人 2.0.1 主卡与 SHA 原样保留')

log('\n--- 3. 官网演示入口链接断言 ---')
const site = await get('/')
assert(site.status === 200, 'GET / -> 200')
assert(site.text.includes('id="demo"') && site.text.includes('https://eldercare.0520888.xyz/download/#bp-simulator'), '官网 #demo 含模拟血压计下载卡直达链接')
assert(site.text.includes('模拟血压计 App（新增独立包）') && site.text.includes('下载模拟血压计 APK'), '官网演示入口新增独立卡片与按钮')

log('\n--- 4. APK 下载 200、Content-Disposition 与 SHA 比对 ---')
const source = readFileSync('deploy/download/anban-bp-simulator-1.0.0.apk')
const sourceSha = sha(source)
const bp = await get(BP_APK)
assert(bp.status === 200, `GET ${BP_APK} -> 200`, `${bp.buf.length} bytes`)
assert(bp.buf.length === source.length, '下载字节数与源 APK 一致', `${bp.buf.length} == ${source.length}`)
assert(sha(bp.buf) === sourceSha, '下载 SHA-256 与源 APK 一致', sourceSha)
assert((bp.headers.get('content-disposition') || '').includes('anban-bp-simulator-1.0.0.apk'), 'Content-Disposition 文件名正确', bp.headers.get('content-disposition') || '')
assert((bp.headers.get('content-type') || '').includes('application/vnd.android.package-archive'), 'Content-Type 为 APK 类型', bp.headers.get('content-type') || '')

const anban = await get(ANBAN_APK)
assert(anban.status === 200, `GET ${ANBAN_APK} -> 200`, `${anban.buf.length} bytes`)
assert(sha(anban.buf) === EXPECTED_ANBAN_SHA, '安伴机器人 2.0.1 APK SHA-256 未变（红线）', EXPECTED_ANBAN_SHA)
assert((anban.headers.get('content-disposition') || '').includes('anban-2.0.1.apk'), '安伴机器人 Content-Disposition 文件名保持', anban.headers.get('content-disposition') || '')

const unknown = await get('/download/unknown.apk')
assert(unknown.status === 404, '未登记 APK 直链不可下载', `HTTP ${unknown.status}`)

log('\n--- 5. 静态图标红线核对 ---')
const icon = await get('/download/anban-icon.png')
assert(icon.status === 200 && sha(icon.buf) === sha(readFileSync('deploy/download/anban-icon.png')), '安伴机器人下载页图标未替换', sha(icon.buf))

log(`\n结论: PASS — ${passed} 项下载卡与官网入口公网硬验收全部通过。`)
log('口径: 血压计为新增独立卡；安伴机器人 2.0.1 APK 与图标均未在本次发布中替换；血压计图标预览版仍待确认、未定版。')
log('证据: 不含令牌与隐私数据；仅记录公开入口、公开 APK 与哈希。')

writeFileSync('docs/bp-download-public-evidence.txt', lines.join('\n') + '\n', 'utf8')
