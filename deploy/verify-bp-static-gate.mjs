#!/usr/bin/env node
/**
 * 第 5) 条本地静态门禁：官网/下载页源码、双语属性、静态引用、JS 语法、APK 与 Nginx 一致性
 * 用法：node deploy/verify-bp-static-gate.mjs
 * 输出：docs/bp-static-gate-evidence.txt
 */
import { readFileSync, writeFileSync, existsSync, statSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import os from 'node:os'
import path from 'node:path'

const lines = []
const log = (s) => { lines.push(s); console.log(s) }
let passed = 0
const assert = (cond, name, detail = '') => {
  if (!cond) throw new Error('FAIL: ' + name + (detail ? ' | ' + detail : ''))
  passed++
  log(`[PASS ${String(passed).padStart(2, '0')}] ${name}${detail ? ' | ' + detail : ''}`)
}
const sha = (f) => createHash('sha256').update(readFileSync(f)).digest('hex')
const home = os.homedir()

log('=== 第 5) 条本地静态验证门禁（脱敏） ===')
log('time=' + new Date().toISOString())

const siteHtml = readFileSync('deploy/www/site/index.html', 'utf8')
const siteCss = readFileSync('deploy/www/site/site.css', 'utf8')
const siteJs = readFileSync('deploy/www/site/site.js', 'utf8')
const dlHtml = readFileSync('deploy/download/index.html', 'utf8')
const nginxRepo = readFileSync('deploy/nginx.conf', 'utf8')
const nginxLive = readFileSync(path.join(home, '.eldercare-demo/nginx.conf'), 'utf8')

log('\n--- 1. 源文件与语法 ---')
for (const f of [
  'deploy/www/site/index.html', 'deploy/www/site/site.css', 'deploy/www/site/site.js',
  'deploy/www/shared/i18n.js', 'deploy/download/index.html', 'deploy/nginx.conf',
  'deploy/download/anban-bp-simulator-1.0.0.apk', 'android-bp-simulator/app/build/outputs/apk/debug/app-debug.apk'
]) {
  assert(existsSync(f) && statSync(f).size > 0, `文件存在且非空: ${f}`, `${statSync(f).size} bytes`)
}
for (const f of ['deploy/www/site/site.js', 'deploy/www/shared/i18n.js']) {
  execFileSync(process.execPath, ['--check', f])
  assert(true, `JS 语法通过: ${f}`)
}
for (const [name, html] of [['官网', siteHtml], ['下载页', dlHtml]]) {
  const blocks = [...html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)].map(m => m[1]).filter(s => s.trim())
  for (const b of blocks) { new Function(b) }
  assert(true, `${name}内联脚本语法通过`, `${blocks.length} 段`)
}

log('\n--- 2. 中英双语属性完整性（本轮新增元素） ---')
const checkBilingual = (name, html, anchor, endTag) => {
  const idx = html.indexOf(anchor)
  assert(idx >= 0, `${name}包含新增区块锚点 ${anchor}`)
  const end = html.indexOf(endTag, idx)
  const fragment = html.slice(idx, end > idx ? end + endTag.length : idx + 6500)
  const items = [...fragment.matchAll(/<[a-z][^>]*\sdata-i18n(?=\s|>)([^>]*)>/g)]
  const missing = items.filter(m => !/data-i18n-zh="/.test(m[1]) || !/data-i18n-en="/.test(m[1]))
  assert(items.length > 0 && missing.length === 0, `${name}新增区块 data-i18n 双语齐备`, `${items.length} 个元素`)
}
checkBilingual('官网', siteHtml, 'class="card bp-demo-entry"', '</article>')
checkBilingual('下载页', dlHtml, 'id="bp-simulator"', '</section>')

log('\n--- 3. 静态资源引用与新增入口一致性 ---')
const refs = [...dlHtml.matchAll(/(?:href|src)="(\/[^"#?]+)"/g)].map(m => m[1])
const localRefs = [...new Set(refs.filter(p => !p.includes('/api/')))]
for (const p of localRefs) {
  const rel = p.startsWith('/download/') ? 'deploy/download/' + p.slice('/download/'.length)
    : p.startsWith('/shared/') ? 'deploy/www/shared/' + p.slice('/shared/'.length)
    : p.startsWith('/shots/') ? 'deploy/www/site/shots/' + p.slice('/shots/'.length)
    : p.startsWith('/design/') ? 'deploy/www/site/design/' + p.slice('/design/'.length)
    : null
  if (rel) {
    // 安伴 2.0.1 APK 不入仓，仅核对运行态部署副本（红线：本轮不替换发布）
    const liveRel = p === '/download/anban-2.0.1.apk' ? path.join(home, '.eldercare-demo/www/download/anban-2.0.1.apk') : null
    const target = existsSync(rel) ? rel : liveRel
    assert(!!target && existsSync(target), `下载页静态引用存在: ${p}`, target || rel)
    if (liveRel && target === liveRel) {
      assert(sha(liveRel) === 'cc89c21cafbd1065c48e786ef37986b10068a04e02beb6c8eaadb8a4d8c7c923', '运行态安伴 2.0.1 APK 哈希未变（红线）')
    }
  }
}
assert(siteHtml.includes('https://eldercare.0520888.xyz/download/#bp-simulator') && dlHtml.includes('id="bp-simulator"'), '官网入口链接与下载页锚点一致')
assert(siteCss.includes('.bp-demo-entry') && dlHtml.includes('.sim-card'), '新增区块样式存在')
assert(nginxRepo === nginxLive, '仓库 Nginx 配置与运行态完全一致')

log('\n--- 4. APK 与图标哈希一致性（红线） ---')
const bpSrc = 'android-bp-simulator/app/build/outputs/apk/debug/app-debug.apk'
const bpDl = 'deploy/download/anban-bp-simulator-1.0.0.apk'
assert(sha(bpSrc) === sha(bpDl), '血压计源 APK 与下载页副本 SHA 一致', sha(bpDl))
assert(sha('deploy/download/anban-icon.png') === '0ebd8747deea121fdad5a4ab08887bb27a9de4408b941c3bc7c3af6d042704e9', '安伴机器人图标未替换为深绿横排屋檐定版（红线）')

log(`\n结论: PASS — ${passed} 项本地静态验证全部通过。`)
log('说明: H5 产物本轮未改动；后端源码自 2db75eb 以来零改动，避免重跑集成测试写演示库。')
log('证据: 不含令牌与隐私数据。')
lines.push('')
writeFileSync('docs/bp-static-gate-evidence.txt', lines.join('\n') + '\n', 'utf8')
