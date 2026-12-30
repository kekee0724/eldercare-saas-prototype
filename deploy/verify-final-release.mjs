#!/usr/bin/env node
/**
 * 安伴原生版 / 安伴家属 · uni-app跨端版（Anban Family）发布公网复测（脱敏证据，不记录令牌）。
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

// 大 APK 用 curl 下载到临时目录（带超时），避免 Node fetch 缓冲超时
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

lines.push('安伴双版本发布（安伴原生版 2.0.2 + 安伴家属 · uni-app跨端版 / Anban Family 1.0.0）公网复测证据（脱敏，2026-12-30）')
lines.push(`Base: ${BASE}`)
lines.push('')

lines.push('--- 1. 页面与接口 200 ---')
for (const p of [
  '/', '/app/', '/download/', '/robot/', '/iot/', '/admin/', '/api/system/health',
  '/favicon.ico', '/favicon.png', '/app/static/anban-icon.png',
  '/download/anban-icon.png', '/download/anban-family-icon.png', '/download/favicon.ico', '/shared/i18n.js',
  '/design/anban-icon-gemini-horizontal-eave.jpg', '/design/anban-icon-512.png',
  '/design/anban-icon-192.png', '/design/anban-icon-preview.html',
  '/design/anban-family-icon.svg', '/design/anban-family-icon-512.png', '/design/anban-family-icon-192.png'
]) {
  const r = await get(p)
  ok(r.status === 200, `GET ${p} → 200`, `${r.buf.length} bytes`)
}

lines.push('')
lines.push('--- 2. APK 直链、字节数、SHA-256 与页面标注三方一致 ---')
const APKS = [
  ['/download/eldercare-uniapp-1.0.0.apk', '.runtime/apks/eldercare-uniapp-1.0.0.apk', 'eldercare-uniapp-1.0.0.apk'],
  ['/download/anban-2.0.2.apk', '.runtime/apks/anban-2.0.2.apk', 'anban-2.0.2.apk'],
  ['/download/anban-2.0.1.apk', '.runtime/apks/anban-2.0.1.apk', 'anban-2.0.1.apk'],
  ['/download/anban-bp-simulator-1.0.0.apk', 'deploy/download/anban-bp-simulator-1.0.0.apk', 'anban-bp-simulator-1.0.0.apk']
]
const dl = await get('/download/')
const dlHtml = dl.buf.toString('utf8')
for (const [url, localPath, name] of APKS) {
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
lines.push('--- 3. 公网图标为横排屋檐字形版（与本地派生图哈希一致） ---')
const OLD_ICON_SHA = '28be192259654234edb6cba5c9c35a0ba110646681f144186b2b7877c785832c'
for (const [url, localPath] of [
  ['/download/anban-icon.png', 'deploy/download/anban-icon.png'],
  ['/favicon.png', 'deploy/www/site/favicon.png'],
  ['/app/static/anban-icon.png', 'frontend-uniapp/dist/build/h5/static/anban-icon.png'],
  ['/design/anban-icon-512.png', 'docs/design/anban-icon-512.png'],
  ['/design/anban-icon-gemini-horizontal-eave.jpg', 'docs/design/anban-icon-gemini-horizontal-eave.jpg'],
  ['/download/anban-family-icon.png', 'deploy/download/anban-family-icon.png'],
  ['/design/anban-family-icon-512.png', 'docs/design/anban-family-icon-512.png'],
  ['/design/anban-family-icon-192.png', 'docs/design/anban-family-icon-192.png']
]) {
  const r = await get(url)
  const h = sha(r.buf)
  ok(h === sha(local(localPath)), `${url} 与本地派生图一致`, h)
  ok(h !== OLD_ICON_SHA, `${url} 不是错版派生图`, h)
}
const nativeIcon = sha((await get('/download/anban-icon.png')).buf)
const familyIcon = sha((await get('/download/anban-family-icon.png')).buf)
ok(familyIcon !== nativeIcon, '安伴家属「安家」图标与安伴原生版「安伴」图标明确区分', `${familyIcon} != ${nativeIcon}`)

lines.push('')
lines.push('--- 4. 下载页与官网文案、双语与 debug 门控 ---')
for (const needle of [
  '安伴原生版', '安伴家属 · uni-app跨端版', 'Anban Family', '安家', '横排屋檐字形版',
  '2.0.2', '1.0.0', '1,315,540 字节', '/download/anban-family-icon.png',
  'c02bf85df24467e6ce3d9eae535d4615fd7ec3e94412e0191d676375b0862387',
  '33741fcbee28897303b52685c9a4a3d50e2650e47aabcdceeb6b298476602fd5'
]) {
  ok(dlHtml.includes(needle), `下载页包含 ${needle}`)
}
ok((dlHtml.match(/data-i18n-zh=/g) || []).length >= 30, '下载页中英双语 data-i18n 覆盖完整', `${(dlHtml.match(/data-i18n-zh=/g) || []).length} zh / ${(dlHtml.match(/data-i18n-en=/g) || []).length} en`)
ok((dlHtml.match(/data-debug-only/g) || []).length >= 10, '技术字段保持 debug 门控', `${(dlHtml.match(/data-debug-only/g) || []).length} 处`)
ok(!dlHtml.includes('127.0.0.1:') && !dlHtml.includes('localhost:'), '下载页不写死本机地址与端口')
const siteHtml = (await get('/')).buf.toString('utf8')
ok(siteHtml.includes('/design/anban-icon-gemini-horizontal-eave.jpg'), '官网链接指向横排屋檐字形原图')
ok(!siteHtml.includes('anban-icon-gemini-selected.jpg'), '官网不再引用错版原图')
const appHtml = (await get('/app/')).buf.toString('utf8')
ok(appHtml.includes('安伴 · 智慧养老服务'), 'H5 品牌标题一致')

lines.push('')
lines.push(`结论: PASS — ${passed} 项公网复测全部通过。`)
lines.push('说明: 不含令牌、Cookie 或任何真实个人信息。')
writeFileSync(resolve(REPO, 'docs/final-release-public-evidence.txt'), lines.join('\n') + '\n', 'utf8')
