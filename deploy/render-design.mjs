#!/usr/bin/env node
/**
 * 设计预览图渲染脚本：把 docs/design/ 下的可编辑源渲染为 PNG 预览图。
 * 用法：node deploy/render-design.mjs
 * 输出：docs/design/architecture.png、docs/design/prototype-overview.png
 * 说明：architecture.svg 按 architecture.mmd 结构绘制；若本机已安装 mmdc，
 *       可先执行 npx @mermaid-js/mermaid-cli -i docs/design/architecture.mmd -o docs/design/architecture.svg 再运行本脚本。
 */
import { spawn } from 'node:child_process'
import { existsSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const DESIGN = resolve('docs/design')

const targets = [
  ['architecture.svg', 'architecture.png', 1240, 820],
  ['prototype-overview.html', 'prototype-overview.png', 1240, 600],
]

for (const [src, out, width, height] of targets) {
  const png = resolve(DESIGN, out)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=2500',
    `--user-data-dir=/tmp/eldercare-design-${src}-${Date.now()}`,
    `--window-size=${width},${height}`, `--screenshot=${png}`,
    `file://${resolve(DESIGN, src)}`,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`渲染失败 ${src}: ${code}`)))
  })
  console.log('渲染完成:', png)
}
