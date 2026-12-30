#!/usr/bin/env node
/**
 * 第 6) 条截图目录静态验收：数量、PNG 尺寸、实拍/渲染标注、副本哈希、镜像同步与可编辑预览稿。
 * 纯本地只读校验，不访问公网、不写演示库、不记录令牌。
 */
import { readFileSync, writeFileSync, existsSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { resolve } from 'node:path'

const DIR = resolve('docs/screenshots/bp-simulator-20261230')
const OLD = resolve('docs/screenshots/bp-simulator')
const MIRROR = resolve(process.env.HOME, 'workspace/eldercare/screenshots/bp-simulator-20261230')
const lines = []
const sha = (p) => createHash('sha256').update(readFileSync(p)).digest('hex')
const pngSize = (p) => {
  const b = readFileSync(p)
  if (b.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a') throw new Error(`非 PNG: ${p}`)
  return { w: b.readUInt32BE(16), h: b.readUInt32BE(20) }
}
let passed = 0
const assert = (cond, name, detail = '') => {
  lines.push(`${cond ? 'PASS' : 'FAIL'} | ${name}${detail ? ' | ' + detail : ''}`)
  if (!cond) throw new Error(name)
  passed++
}

const expected = [
  { file: '01-main-sliders-presets.png', w: 500, h: 1800, kind: '渲染', old: '01-main-lcd.png' },
  { file: '02-inflating-countdown.png', w: 500, h: 1320, kind: '渲染' },
  { file: '03-deflating-countdown.png', w: 500, h: 1320, kind: '渲染' },
  { file: '04-report-success-result.png', w: 500, h: 1800, kind: '渲染 + 真接口联调', old: '02-result-ai.png' },
  { file: '05-download-bp-card.png', w: 430, h: 1200, kind: '公网实拍', old: '04-download-bp-card.png' },
  { file: '06-site-demo-entry.png', w: 1440, h: 900, kind: '公网实拍', old: '05-site-demo-entry.png' },
  { file: '07-icon-preview.png', w: 1180, h: 760, kind: '渲染 · Gemini 定版横排屋檐安伴图标 · 非实拍', old: '03-icon-preview.png' },
]

const readme = readFileSync(resolve(DIR, 'README.md'), 'utf8')
assert(readme.includes('实拍 / 渲染') && readme.includes('不冒充模拟器或真机实拍'), '清单包含实拍/渲染总声明')
assert(readme.includes('adb not found') && readme.includes('无 Android 模拟器'), '清单诚实标注无模拟器环境')
assert(readme.includes('Gemini 定版横排屋檐安伴图标') && readme.includes('旧 Grok 竖排图标与哈希引用已清零'), '清单标注定版图标与旧图标清零')
assert(readme.includes('非医疗诊断依据'), '清单标注医疗边界')

for (const item of expected) {
  const p = resolve(DIR, item.file)
  assert(existsSync(p), `截图存在 ${item.file}`)
  const size = pngSize(p)
  assert(size.w === item.w && size.h === item.h, `尺寸匹配 ${item.file}`, `${size.w}×${size.h}`)
  assert(readme.includes(`\`${item.file}\``) && readme.includes(item.kind), `清单标注 ${item.file}`, item.kind)
  const row = readme.split('\n').find(l => l.includes(`\`${item.file}\``)) || ''
  assert(row.includes('渲染') || row.includes('公网实拍'), `逐行实拍/渲染标注 ${item.file}`)
  if (item.old) {
    assert(sha(p) === sha(resolve(OLD, item.old)), `与既有截图副本哈希一致 ${item.file}`, sha(p).slice(0, 16))
  }
  assert(existsSync(resolve(MIRROR, item.file)) && sha(resolve(MIRROR, item.file)) === sha(p), `镜像同步 ${item.file}`)
}
assert(existsSync(resolve(MIRROR, 'README.md')) && sha(resolve(MIRROR, 'README.md')) === sha(resolve(DIR, 'README.md')), '清单镜像同步')

for (const doc of ['docs/bp-simulator-preview.html', 'docs/bp-simulator-countdown-preview.html', 'docs/bp-simulator-icon-preview.html']) {
  assert(existsSync(resolve(doc)), `可编辑预览稿存在 ${doc}`)
}
for (const js of ['deploy/capture-bp-simulator-preview.mjs', 'deploy/capture-bp-countdown-preview.mjs', 'deploy/capture-bp-download-card.mjs', 'deploy/render-bp-simulator-icon-preview.mjs']) {
  assert(existsSync(resolve(js)), `生成脚本存在 ${js}`)
}

const out = [
  `模拟血压计截图目录静态验收 · ${new Date().toISOString()}`,
  `目录: docs/screenshots/bp-simulator-20261230/ | PNG: ${expected.length} 张 + 清单 README.md`,
  `标注: 5 张渲染（含 1 张渲染+真接口联调、1 张图标对照）+ 2 张公网实拍；无模拟器/真机实拍；已统一 Gemini 定版横排屋檐安伴图标`,
  ...lines,
  `结论: PASS — ${passed} 项截图资产与标注断言全部通过；纯本地只读校验，不含令牌与个人敏感信息。`,
].join('\n') + '\n'
const evidence = resolve('docs/bp-screenshots-evidence.txt')
writeFileSync(evidence, out, 'utf8')
console.log(out.trim())
