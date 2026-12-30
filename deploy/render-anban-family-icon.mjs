#!/usr/bin/env node
/**
 * 「安伴家属 / Anban Family」定版图标多端渲染脚本（原创「安家」横排屋檐字形版）。
 * 输入：docs/design/anban-family-icon.svg（本地矢量原创绘制，沿用品牌青绿底 #1FA88C 与白色屋檐弧线风格）
 * 用法：node deploy/render-anban-family-icon.mjs
 * 输出：
 *   docs/design/anban-family-icon-1024.png（1024 原图）
 *   docs/design/anban-family-icon-512.png / anban-family-icon-192.png
 *   deploy/download/anban-family-icon.png（下载页展示图）
 *   frontend-uniapp/android-shell/app/src/main/res/mipmap-*dpi/ic_launcher.png（各密度）
 *   frontend-uniapp/android-shell/app/src/main/res/drawable/anban_family_foreground.png（自适应前景）
 *   frontend-uniapp/android-shell/app/src/main/res/drawable/ic_launcher_foreground.xml（引用更新）
 *   docs/screenshots/ai-label-20261230/19-anban-family-icon.png（图标预览对照，属渲染图）
 * 说明：仅影响 uni-app 跨端版「安伴家属」，不触碰安伴原生版「安伴」图标。
 */
import { spawn } from 'node:child_process'
import { existsSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const REPO = process.cwd()
const DESIGN = resolve(REPO, 'docs/design')
const SHOTS = resolve(REPO, 'docs/screenshots/ai-label-20261230')
const SVG = resolve(DESIGN, 'anban-family-icon.svg')
const PNG1024 = resolve(DESIGN, 'anban-family-icon-1024.png')

const run = (cmd, args) => new Promise((done, fail) => {
  const p = spawn(cmd, args, { stdio: 'inherit' })
  p.on('exit', code => code === 0 ? done() : fail(new Error(`${cmd} 失败: ${code}`)))
})

await run(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
  `--user-data-dir=/tmp/eldercare-family-icon-${Date.now()}`,
  '--window-size=1024,1024', `--screenshot=${PNG1024}`, 'file://' + SVG,
])
if (!existsSync(PNG1024)) throw new Error('SVG 渲染失败: ' + PNG1024)

const py = `
from PIL import Image, ImageDraw
import os
src = ${JSON.stringify(PNG1024)}
design = ${JSON.stringify(DESIGN)}
repo = ${JSON.stringify(REPO)}
shots = ${JSON.stringify(SHOTS)}
orig = Image.open(src).convert('RGB')
assert orig.size == (1024, 1024), orig.size
bg = orig.getpixel((512, 512))
assert bg == (31, 168, 140), bg

def save(img, path, size):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(path)
    print('生成:', path, size)

save(orig, design + '/anban-family-icon-512.png', 512)
save(orig, design + '/anban-family-icon-192.png', 192)
save(orig, repo + '/deploy/download/anban-family-icon.png', 192)

shell = repo + '/frontend-uniapp/android-shell/app/src/main/res'
for folder, size in [
    ('mipmap-mdpi', 48), ('mipmap-hdpi', 72), ('mipmap-xhdpi', 96),
    ('mipmap-xxhdpi', 144), ('mipmap-xxxhdpi', 192),
]:
    save(orig, shell + '/' + folder + '/ic_launcher.png', size)

# Android 8+ 自适应前景：432×432 画布，中央 288×288 落在 72dp 安全区；
# 原图四角白底替换为青绿，避免系统圆形裁切时露出白角。
rgba = orig.convert('RGBA')
px = rgba.load()
for y in range(1024):
    for x in range(1024):
        r, g, b, a = px[x, y]
        if r > 235 and g > 235 and b > 235:
            px[x, y] = (bg[0], bg[1], bg[2], 255)
fg = Image.new('RGBA', (432, 432), (0, 0, 0, 0))
fg.paste(rgba.resize((288, 288), Image.LANCZOS), (72, 72))
fg_path = shell + '/drawable/anban_family_foreground.png'
fg.save(fg_path)
print('生成:', fg_path, fg.size, 'bg=', bg)

# 图标预览对照（渲染图，非真机实拍）
native = Image.open(design + '/anban-icon-512.png').convert('RGB')
canvas = Image.new('RGB', (1000, 560), '#f4f7f6')
d = ImageDraw.Draw(canvas)
d.text((40, 22), 'Anban Family (An Jia) & Anban Native (An Ban) icons - rendered', fill='#0f172a')
canvas.paste(orig.resize((280, 280), Image.LANCZOS), (50, 70))
d.text((50, 366), 'Anban Family / Anban Family', fill='#0f766e')
d.text((50, 386), 'teal + white eave + horizontal An Jia', fill='#64748b')
canvas.paste(native.resize((280, 280), Image.LANCZOS), (360, 70))
d.text((360, 366), 'Anban Native / Anban', fill='#0f766e')
d.text((360, 386), 'teal + white eave + horizontal An Ban', fill='#64748b')
for i, s in enumerate([48, 72, 96, 144, 192]):
    ic = orig.resize((s, s), Image.LANCZOS)
    canvas.paste(ic, (700 + (i % 2) * 140, 80 + (i // 2) * 110))
d.text((700, 430), 'Android mipmap densities', fill='#64748b')
d.text((40, 510), 'Rendered from local SVG original & Compose/visual tokens, not a device capture.', fill='#64748b')
canvas.save(shots + '/19-anban-family-icon.png')
print('生成预览截图:', shots + '/19-anban-family-icon.png')
`
await run('python3', ['-c', py])

writeFileSync(
  resolve(REPO, 'frontend-uniapp/android-shell/app/src/main/res/drawable/ic_launcher_foreground.xml'),
  '<?xml version="1.0" encoding="utf-8"?>\n' +
  '<bitmap xmlns:android="http://schemas.android.com/apk/res/android"\n' +
  '    android:src="@drawable/anban_family_foreground"\n' +
  '    android:gravity="center" />\n',
  'utf8'
)
console.log('更新 ic_launcher_foreground.xml → @drawable/anban_family_foreground')
