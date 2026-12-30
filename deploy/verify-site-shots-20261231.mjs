#!/usr/bin/env node
/** 全站截图对齐、哈希查重、旧版残留与新图标同步专项验收（公网真接口）。 */
import { createHash } from 'node:crypto'
import { readFileSync, writeFileSync, existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { BASE, CURRENT_APPS } from '../scripts/node/lib/check-core.mjs'

const LINES = []
let pass = 0, fail = 0
const ok = (cond, label, detail = '') => {
  if (cond) { pass++; LINES.push(`[PASS ${pass}] ${label}${detail ? ' | ' + detail : ''}`) }
  else { fail++; LINES.push(`[FAIL ${fail}] ${label}${detail ? ' | ' + detail : ''}`) }
}
const sha = buf => createHash('sha256').update(buf).digest('hex')
const read = p => readFileSync(resolve(p))
const get = async url => {
  const r = await fetch(BASE + url)
  return { status: r.status, buf: Buffer.from(await r.arrayBuffer()) }
}

LINES.push('全站截图对齐、哈希查重与新图标同步专项证据（脱敏，2026-12-31）')
LINES.push(`Base: ${BASE}`)
LINES.push('')
const html = (await get('/')).buf.toString('utf8')
const galleryIds = [...html.matchAll(/data-shot="([^"]+)"/g)].map(m => m[1])
const aiIds = ['ai-voice-bp', 'ai-health-summary']
const ids = [...new Set([...galleryIds, ...aiIds])]
ok(ids.length === 14 && galleryIds.length === 14, '官网画廊 12 组 + AI 场景 2 组截图引用齐全',
  `total=${ids.length} gallery=${galleryIds.length} ai=${aiIds.length}`)
ok(galleryIds.includes('15-h5-phone-verify') && galleryIds.includes('16-h5-org-choice'),
  '官网展示统一登录顺序两步实拍截图（先手机号验证再选机构）')

const hashes = new Map()
let dupCount = 0
for (const id of ids) {
  for (const lang of ['zh', 'en']) {
    const local = `docs/screenshots/i18n/${id}-${lang}.png`
    if (!existsSync(resolve(local))) { ok(false, `本地重截文件存在 ${id}-${lang}`); continue }
    const buf = read(local)
    const h = sha(buf)
    if (hashes.has(h)) dupCount++
    else hashes.set(h, `${id}-${lang}`)
    const remote = await get(`/shots/${id}-${lang}.png`)
    ok(remote.status === 200 && sha(remote.buf) === h, `公网与本地一致 /shots/${id}-${lang}.png`, h.slice(0, 12))
  }
}
ok(dupCount === 0, '官网所引中英截图 SHA-256 全部唯一（无重复图）', `dup=${dupCount}`)

// 全部 i18n 目录查重（含画廊未直接引用的留档图）
const { readdirSync } = await import('node:fs')
const all = readdirSync(resolve('docs/screenshots/i18n')).filter(f => f.endsWith('.png'))
const allMap = new Map()
let allDup = 0
for (const f of all) {
  const h = sha(read('docs/screenshots/i18n/' + f))
  if (allMap.has(h)) allDup++
  else allMap.set(h, f)
}
ok(allDup === 0, `docs/screenshots/i18n 全目录 ${all.length} 张图哈希查重无重复`, `dup=${allDup}`)

// 官网图注如实标注实拍/渲染
for (const id of galleryIds) {
  const re = new RegExp(`data-shot="${id}"[\\s\\S]{0,600}?<figcaption[^>]*>([^<]+)`)
  const m = html.match(re)
  const cap = m?.[1] || ''
  ok(cap.includes('公网实拍') || cap.includes('渲染示意'), `官网图注如实标注 ${id}`, cap.slice(0, 60))
}

// 当前版本号与旧版本口径核对
const dl = (await get('/download/')).buf.toString('utf8')
for (const [key, ver] of Object.entries(CURRENT_APPS)) {
  ok(dl.includes(ver), `下载页当前版本 ${key}=${ver}`)
}
ok(!/当前版本 1\.0\.2/.test(html) && !/当前版本 1\.0\.2/.test(dl), '官网与下载页无旧「当前版本 1.0.2」口径')

// 安伴服务加深对比图标同步
const newIcon = read('deploy/download/anban-service-icon.png')
const oldIcon = read('docs/design/anban-family-icon-192.png')
ok(sha(newIcon) !== sha(oldIcon), '安伴服务图标已更新为加深对比版（与旧版哈希不同）', sha(newIcon).slice(0, 12))
const remoteIcon = await get('/download/anban-service-icon.png')
ok(remoteIcon.status === 200 && sha(remoteIcon.buf) === sha(newIcon), '公网下载页安伴服务图标与本地一致')
const h5Icon = await get('/app/static/anban-service-icon.png')
ok(h5Icon.status === 200 && sha(h5Icon.buf) === sha(read('frontend-uniapp/dist/build/h5/static/anban-service-icon.png')),
  '公网 H5/App 内加深对安伴服务图标与本地一致')
ok(existsSync(resolve('docs/screenshots/service-icon-contrast-20261231/new-vs-old-icon.png')),
  '新旧图标对照图存在', 'docs/screenshots/service-icon-contrast-20261231/new-vs-old-icon.png')
ok(existsSync(resolve('docs/version-compare-evidence-20261231.txt')),
  '版本比较真接口证据存在', 'docs/version-compare-evidence-20261231.txt')
ok(existsSync(resolve('docs/site-screenshot-audit-20261231.txt')),
  '截图重截对照清单证据存在', 'docs/site-screenshot-audit-20261231.txt')

LINES.push('')
LINES.push(`结论：${pass} PASS / ${fail} FAIL`)
writeFileSync(resolve('docs/site-shots-evidence-20261231.txt'), LINES.join('\n') + '\n', 'utf8')
console.log(LINES.join('\n'))
process.exit(fail === 0 ? 0 : 1)
