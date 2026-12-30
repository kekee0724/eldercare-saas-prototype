#!/usr/bin/env node
/**
 * 模拟血压计新 App 图标预览稿（沿用安伴风格字形，三方案交小乐过目，未定版）。
 * 输出 docs/bp-simulator-icon-preview.html 与 docs/screenshots/bp-simulator/03-icon-preview.png（渲染 · 待确认）。
 */
import { spawn } from 'node:child_process'
import { writeFileSync, mkdirSync, existsSync, cpSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const OUT = resolve('docs/screenshots/bp-simulator')
const MIRROR = resolve(process.env.HOME, 'workspace/eldercare/screenshots/bp-simulator')
const HTML = resolve('docs/bp-simulator-icon-preview.html')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
mkdirSync(OUT, { recursive: true })
mkdirSync(MIRROR, { recursive: true })

const iconUri = 'data:image/png;base64,' + readFileSync(resolve('docs/design/anban-icon-512.png')).toString('base64')

const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<title>安伴血压计 · 图标预览（待确认）</title>
<style>
:root{--teal:#0F766E;--teal2:#14A288;--ink:#0F172A;--muted:#64748B;--line:#E2E8F0;--gold:#E3B341}
*{box-sizing:border-box}
body{margin:0;padding:28px 40px;background:#F4F7F6;color:var(--ink);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif}
header{display:flex;align-items:center;justify-content:space-between;border-bottom:1px solid var(--line);padding-bottom:16px;margin-bottom:22px}
h1{font-size:25px;margin:0 0 6px}.sub{color:var(--muted);font-size:14px}
.tag{background:#D97706;color:#fff;border-radius:999px;padding:7px 15px;font-size:13px;font-weight:800}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:20px}
.card{background:#fff;border-radius:16px;padding:20px;border:1px solid var(--line);text-align:center}
.card.recommend{border:2px solid var(--teal);box-shadow:0 6px 20px rgba(15,118,110,.10)}
.card h2{font-size:17px;margin:0 0 4px;color:var(--teal)}
.pill{display:inline-block;font-size:11px;font-weight:800;color:var(--teal);background:#E6F4F1;border-radius:999px;padding:3px 9px;margin-bottom:14px}
.icon-box{width:210px;height:210px;margin:0 auto 16px;border-radius:46px;position:relative;overflow:hidden;box-shadow:0 14px 32px rgba(20,162,136,.22);background:#14A288}
.icon-box img{width:100%;height:100%;display:block;object-fit:cover}
.band{position:absolute;left:0;right:0;bottom:0;height:46px;background:rgba(8,51,68,.92);color:#fff;font-size:18px;font-weight:800;display:flex;align-items:center;justify-content:center;gap:6px;letter-spacing:1px}
.badge{position:absolute;right:10px;bottom:10px;width:56px;height:56px;border-radius:999px;background:#083344;border:3px solid var(--gold);display:flex;align-items:center;justify-content:center;box-shadow:0 4px 10px rgba(0,0,0,.25)}
.badge svg{width:34px;height:34px}
.desc{font-size:13px;color:var(--muted);line-height:1.65;text-align:left}
.desc b{color:var(--ink)}
.preview-label{margin-top:18px;background:#FFF7E6;border:1px solid #FCD34D;border-radius:12px;padding:13px 16px;font-size:13px;color:#8A5A00;line-height:1.6}
.sizes{display:flex;align-items:flex-end;justify-content:center;gap:14px;margin-top:16px}
.sizes figure{margin:0;text-align:center}.sizes img{display:block;border-radius:20%;box-shadow:0 3px 10px rgba(15,23,42,.10)}
.sizes figcaption{font-size:11px;color:var(--muted);margin-top:5px}
</style></head><body>
<header><div><h1>安伴模拟血压计 · 图标预览（待确认）</h1>
<div class="sub">沿用安伴字形风格（青绿底 + 白色「安伴」竖排字形 + 金色小圆点）· 仅出预览，不擅自定版、不替换安伴 2.0.1 下载页</div></div>
<span class="tag">预览 · 待小乐确认</span></header>
<div class="grid">
  <div class="card recommend"><h2>方案 A · 字形 + 血压计识别条</h2><span class="pill">推荐</span>
    <div class="icon-box"><img src="${iconUri}" alt="安伴字形"><div class="band">模拟血压计</div></div>
    <div class="desc"><b>沿用安伴定版字形原标</b>，底部加深青识别条标注「模拟血压计」，与安伴机器人 App 同族但一眼区分用途。</div>
    <div class="sizes"><figure><img src="${iconUri}" width="48" height="48"><figcaption>48</figcaption></figure><figure><img src="${iconUri}" width="72" height="72"><figcaption>72</figcaption></figure><figure><img src="${iconUri}" width="96" height="96"><figcaption>96</figcaption></figure></div>
  </div>
  <div class="card"><h2>方案 B · 安伴字形原标</h2><span class="pill">当前工程预览实现</span>
    <div class="icon-box"><img src="${iconUri}" alt="安伴字形"></div>
    <div class="desc"><b>直接沿用安伴字形图标</b>，仅靠应用名「安伴模拟血压计」区分；品牌一致性最高，辨识度依赖名称。</div>
    <div class="sizes"><figure><img src="${iconUri}" width="48" height="48"><figcaption>48</figcaption></figure><figure><img src="${iconUri}" width="72" height="72"><figcaption>72</figcaption></figure><figure><img src="${iconUri}" width="96" height="96"><figcaption>96</figcaption></figure></div>
  </div>
  <div class="card"><h2>方案 C · 字形 + 血压徽章</h2><span class="pill">备选</span>
    <div class="icon-box"><img src="${iconUri}" alt="安伴字形"><div class="badge"><svg viewBox="0 0 36 36" fill="none"><rect x="5" y="6" width="26" height="24" rx="5" fill="#E6FFFA"/><path d="M9 17h4l2-4 3 9 2-5h7" stroke="#0F766E" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg></div></div>
    <div class="desc"><b>安伴字形 + 右下角血压波形金色徽章</b>，强调监测属性，小尺寸下徽章细节略密集。</div>
    <div class="sizes"><figure><img src="${iconUri}" width="48" height="48"><figcaption>48</figcaption></figure><figure><img src="${iconUri}" width="72" height="72"><figcaption>72</figcaption></figure><figure><img src="${iconUri}" width="96" height="96"><figcaption>96</figcaption></figure></div>
  </div>
</div>
<div class="preview-label"><b>待确认事项：</b>请小乐从 A / B / C 三方案中选定，或指定修改方向。当前工程 <code>android-bp-simulator/</code> 使用的是方案 B 的预览版图标；确认前不宣称定版、不改安伴 2.0.1 下载页与官网 favicon。本图为按视觉规范渲染的预览稿（非真机实拍）。</div>
</body></html>`
writeFileSync(HTML, html, 'utf8')
console.log('图标预览稿已生成:', HTML)

const png = resolve(OUT, '03-icon-preview.png')
const args = [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
  `--user-data-dir=/tmp/eldercare-bp-icon-preview-${Date.now()}`,
  '--window-size=1180,760', `--screenshot=${png}`, `file://${HTML}`,
]
await new Promise((done, fail) => {
  const p = spawn(CHROME, args, { stdio: 'ignore' })
  p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`图标预览截图失败: ${code}`)))
})
cpSync(png, resolve(MIRROR, '03-icon-preview.png'))
console.log('截图:', png)
