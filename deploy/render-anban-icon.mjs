#!/usr/bin/env node
/**
 * 「安伴」图标渲染脚本：把 docs/design/anban-icon.svg 渲染为 PNG 与预览图。
 * 用法：node deploy/render-anban-icon.mjs
 * 输出：
 *   docs/design/anban-icon-512.png                    （512 基准 PNG）
 *   docs/design/anban-icon-192.png                    （Web/Apple 常用尺寸）
 *   docs/screenshots/ai-label-20261230/08-anban-icon-preview.png（图标预览页渲染图）
 *   android-robot/app/src/main/res/mipmap-*dpi/ic_launcher.png   （Android 各密度）
 * 说明：Chrome headless 渲染，属于渲染图而非真机实拍；图标待小乐确认后才发布下载页。
 */
import { spawn } from 'node:child_process'
import { existsSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const REPO = process.cwd()
const DESIGN = resolve(REPO, 'docs/design')
const SHOTS = resolve(REPO, 'docs/screenshots/ai-label-20261230')
const SVG = resolve(DESIGN, 'anban-icon.svg')

const shot = async (url, png, width, height, tag) => {
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=2500',
    `--user-data-dir=/tmp/eldercare-icon-${tag}-${Date.now()}`,
    `--window-size=${width},${height}`, `--screenshot=${png}`, url,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`渲染失败 ${tag}: ${code}`)))
  })
  console.log('渲染完成:', png)
}

// 1) 精确 512×512 图标 PNG（用 HTML 包装消除滚动条与边距）
const wrap = resolve('/tmp/anban-icon-wrap.html')
writeFileSync(wrap, `<!doctype html><html><head><style>html,body{margin:0;padding:0;width:512px;height:512px;overflow:hidden;background:transparent}img{width:512px;height:512px;display:block}</style></head><body><img src="file://${SVG}"></body></html>`)
await shot('file://' + wrap, resolve(DESIGN, 'anban-icon-512.png'), 512, 512, '512')

// 2) 预览页渲染图
await shot('file://' + resolve(DESIGN, 'anban-icon-preview.html'),
  resolve(SHOTS, '08-anban-icon-preview.png'), 1200, 860, 'preview')

// 3) 缩放输出 Android 各密度 PNG 与 192 PNG
const py = `
from PIL import Image
src = Image.open(${JSON.stringify(resolve(DESIGN, 'anban-icon-512.png'))}).convert('RGBA')
targets = {
  ${JSON.stringify(resolve(DESIGN, 'anban-icon-192.png'))}: 192,
  ${JSON.stringify(resolve(REPO, 'android-robot/app/src/main/res/mipmap-mdpi/ic_launcher.png'))}: 48,
  ${JSON.stringify(resolve(REPO, 'android-robot/app/src/main/res/mipmap-hdpi/ic_launcher.png'))}: 72,
  ${JSON.stringify(resolve(REPO, 'android-robot/app/src/main/res/mipmap-xhdpi/ic_launcher.png'))}: 96,
  ${JSON.stringify(resolve(REPO, 'android-robot/app/src/main/res/mipmap-xxhdpi/ic_launcher.png'))}: 144,
  ${JSON.stringify(resolve(REPO, 'android-robot/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png'))}: 192,
}
import os
for p, size in targets.items():
    os.makedirs(os.path.dirname(p), exist_ok=True)
    src.resize((size, size), Image.LANCZOS).save(p)
    print('缩放完成:', p, size)
`
await new Promise((done, fail) => {
  const p = spawn('python3', ['-c', py], { stdio: 'inherit' })
  p.on('exit', code => code === 0 ? done() : fail(new Error('PNG 缩放失败')))
})
