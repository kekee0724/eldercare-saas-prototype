#!/usr/bin/env node
/**
 * 「安伴」定版字形图标多端渲染脚本（Gemini 横排屋檐字形版）。
 * 输入：docs/design/anban-icon-gemini-horizontal-eave.jpg（原图，SHA-256 79e39db50e277a5244b83e96a8d7c48a3abf27e3fafb3223df7dc79313ac7a40）
 * 用法：node deploy/render-anban-icon.mjs
 * 输出：
 *   docs/design/anban-icon-512.png / anban-icon-192.png / anban-icon-favicon.ico
 *   docs/screenshots/ai-label-20261230/08-anban-icon-preview.png（定版图标预览）
 *   docs/screenshots/ai-label-20261230/15-anban-selected-icon.png（定版图标主视觉）
 *   android-robot/app/src/main/res/mipmap-*dpi/ic_launcher.png（传统各密度）
 *   android-robot/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml（自适应图标）
 *   android-robot/app/src/main/res/drawable/ic_launcher_background.xml / ic_launcher_foreground.xml
 *   android-robot/app/src/main/res/drawable-nodpi/anban_icon_foreground.png
 *   frontend-uniapp/src/static/anban-icon.png
 *   deploy/www/site/favicon.ico / favicon.png
 *   deploy/download/anban-icon.png / favicon.ico
 * 所有输出均来自选定原图缩放，不重绘字形；预览图属渲染图，非真机实拍。
 */
import { spawn } from 'node:child_process'
import { existsSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const REPO = process.cwd()
const DESIGN = resolve(REPO, 'docs/design')
const SHOTS = resolve(REPO, 'docs/screenshots/ai-label-20261230')
const SRC = resolve(DESIGN, 'anban-icon-gemini-horizontal-eave.jpg')
const PREVIEW = resolve(DESIGN, 'anban-icon-preview.html')

const run = (cmd, args) => new Promise((done, fail) => {
  const p = spawn(cmd, args, { stdio: 'inherit' })
  p.on('exit', code => code === 0 ? done() : fail(new Error(`${cmd} 失败: ${code}`)))
})

const py = `
from PIL import Image
import os
src = ${JSON.stringify(SRC)}
design = ${JSON.stringify(DESIGN)}
repo = ${JSON.stringify(REPO)}
shots = ${JSON.stringify(SHOTS)}
orig = Image.open(src).convert('RGB')
assert orig.size == (1024, 1024), orig.size
bg = orig.getpixel((512, 512))

def save(img, path, size):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(path)
    print('生成:', path, size)

save(orig, design + '/anban-icon-512.png', 512)
save(orig, design + '/anban-icon-192.png', 192)
save(orig, repo + '/frontend-uniapp/src/static/anban-icon.png', 192)
save(orig, repo + '/deploy/www/site/favicon.png', 192)
save(orig, repo + '/deploy/download/anban-icon.png', 192)
save(orig, repo + '/android-robot/app/src/main/res/drawable-nodpi/anban_brand_mark.png', 192)

# ICO：多尺寸集合
ico_sizes = [16, 32, 48, 64, 128]
ico = [orig.resize((s, s), Image.LANCZOS) for s in ico_sizes]
ico[0].save(design + '/anban-icon-favicon.ico', format='ICO', sizes=[(s, s) for s in ico_sizes])
ico[0].save(repo + '/deploy/www/site/favicon.ico', format='ICO', sizes=[(s, s) for s in ico_sizes])
ico[0].save(repo + '/deploy/download/favicon.ico', format='ICO', sizes=[(s, s) for s in ico_sizes])
print('生成: favicon.ico x3', ico_sizes)

# Android 传统 mipmap 各密度（原生版与 uni-app 跨端壳工程同步）
for folder, size in [
    ('mipmap-mdpi', 48), ('mipmap-hdpi', 72), ('mipmap-xhdpi', 96),
    ('mipmap-xxhdpi', 144), ('mipmap-xxxhdpi', 192),
]:
    save(orig, repo + '/android-robot/app/src/main/res/' + folder + '/ic_launcher.png', size)
    save(orig, repo + '/frontend-uniapp/android-shell/app/src/main/res/' + folder + '/ic_launcher.png', size)

# Android 8+ 自适应图标前景：432x432 画布，中央 288x288 落在 72dp 安全区；
# 原图四角白色圆角底替换为青绿，避免被系统圆形裁切时露出白角。
rgba = orig.convert('RGBA')
px = rgba.load()
for y in range(1024):
    for x in range(1024):
        r, g, b, a = px[x, y]
        if r > 235 and g > 235 and b > 235:
            px[x, y] = (bg[0], bg[1], bg[2], 255)
fg_canvas = Image.new('RGBA', (432, 432), (0, 0, 0, 0))
fg_canvas.paste(rgba.resize((288, 288), Image.LANCZOS), (72, 72))
fg_path = repo + '/android-robot/app/src/main/res/drawable-nodpi/anban_icon_foreground.png'
os.makedirs(os.path.dirname(fg_path), exist_ok=True)
fg_canvas.save(fg_path)
shell_fg = repo + '/frontend-uniapp/android-shell/app/src/main/res/drawable/anban_icon_foreground.png'
fg_canvas.save(shell_fg)
print('生成:', fg_path, fg_canvas.size, 'bg=', bg)
print('生成:', shell_fg, fg_canvas.size, 'bg=', bg)
`
await run('python3', ['-c', py])

// 预览页渲染图（实拍原理：Chrome headless 渲染 HTML，标注为渲染图）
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
await shot('file://' + PREVIEW, resolve(SHOTS, '08-anban-icon-preview.png'), 1200, 900, 'preview')
await shot('file://' + PREVIEW, resolve(SHOTS, '15-anban-selected-icon.png'), 1200, 900, 'selected')
