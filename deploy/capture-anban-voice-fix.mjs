#!/usr/bin/env node
/**
 * 「安伴」Android 语音修复预览截图（3 张，按 Compose/Material3 视觉令牌渲染，非真机实拍）：
 *  12-android-recording-wave.png   录音波形 / 计时 / 取消与完成
 *  13-android-permission-fallback.png 麦克风权限拒绝 + 去系统设置 + 诚实兜底提示
 *  14-android-text-fallback.png    文字输入兜底 + AI 回答与 AI 生成说明
 * 用法：node deploy/capture-anban-voice-fix.mjs
 */
import { spawn } from 'node:child_process'
import { existsSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const OUT = resolve('docs/screenshots/ai-label-20261230')

const css = `
:root{--brand:#0F766E;--brand2:#14B8A6;--brand-dark:#0B5A54;--ink:#0F172A;--muted:#64748B;--bg:#F4F7F6;--card:#FFFFFF;--line:#DCE7E4;--soft:#E7F5F2;--warn:#B45309;--warn-soft:#FFF3E6}
*{box-sizing:border-box}
html,body{margin:0;padding:0;width:390px;height:844px;overflow:hidden;background:var(--bg);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;color:var(--ink)}
.statusbar{height:28px;background:var(--card);color:var(--ink);display:flex;justify-content:space-between;align-items:center;padding:0 16px;font-size:12px;font-weight:600}
.topbar{height:64px;background:var(--card);display:flex;align-items:center;justify-content:space-between;padding:0 8px;border-bottom:1px solid var(--line)}
.topbar .title{font-size:24px;font-weight:800;color:var(--brand-dark)}
.tb-btn{width:56px;height:56px;display:grid;place-items:center}
.body{padding:14px 16px;display:flex;flex-direction:column;gap:12px}
.lead{font-size:15px;line-height:1.45;color:var(--muted)}
.card{background:var(--card);border-radius:16px;padding:14px;box-shadow:0 1px 4px rgba(15,23,42,.04)}
.card.soft{background:var(--soft)}
.card.warn{background:var(--warn-soft);border:1px solid #FDE68A}
.note{font-size:13px;line-height:1.45;color:var(--brand-dark)}
.card-title{font-size:18px;font-weight:800;color:var(--brand-dark)}
.card-title.warn{color:var(--warn)}
.status{font-size:18px;font-weight:800;color:var(--brand2);text-align:center}
.rec{display:flex;flex-direction:column;align-items:center;gap:10px;width:100%}
.mic{width:96px;height:96px;border-radius:999px;background:var(--brand2);display:grid;place-items:center;color:#fff;box-shadow:0 10px 24px rgba(20,184,166,.28)}
.wave{height:72px;width:100%;display:flex;align-items:center;justify-content:space-between;gap:3px;padding:0 6px}
.wave i{display:block;flex:1;border-radius:999px;background:var(--brand2)}
.timer{font-size:20px;font-weight:800;color:var(--brand-dark)}
.row{display:flex;gap:12px;width:100%}
.row .btn{flex:1;min-width:0}
.btn{height:60px;border-radius:12px;display:flex;align-items:center;justify-content:center;gap:8px;font-size:20px;font-weight:800;color:#fff;background:var(--brand)}
.btn.out{background:#fff;color:var(--warn);border:2px solid var(--warn)}
.btn.dark{background:var(--brand-dark)}
.btn.warn{background:var(--warn)}
.field{min-height:86px;border:1.5px solid var(--line);border-radius:12px;padding:10px 12px;font-size:17px;color:var(--ink);background:#fff}
.field.focus{border:2px solid var(--warn);padding:9px 11px}
.field small{display:block;font-size:13px;color:var(--muted);margin-bottom:4px}
.hint{text-align:center;font-size:13px;color:var(--muted)}
.answer{font-size:17px;line-height:1.5;font-weight:700;margin:8px 0}
.ai-note{font-size:13px;color:var(--brand-dark);line-height:1.45}
.med{font-size:13px;color:var(--warn);margin-top:4px}
`

const head = (title) => `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>${title}</title><style>${css}</style></head><body>
<div class="statusbar"><span>17:20</span><span>▮▮▮  ᯤ  86%</span></div>
<div class="topbar"><div class="tb-btn"><svg width="30" height="30" viewBox="0 0 24 24" fill="#0F766E"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg></div><div class="title">AI 语音助手</div><div class="tb-btn"></div></div>`

const waveBars = [10, 16, 24, 34, 46, 58, 42, 28, 52, 66, 48, 30, 62, 70, 54, 36, 58, 44, 30, 50, 64, 40, 26, 18, 12, 8, 6, 4]

const screens = {
  '12-android-recording-wave.png': head('录音波形计时取消') + `<div class="body">
  <div class="lead">说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</div>
  <div class="card soft"><div class="note">AI 生成说明：回答由规则与关键词解析生成，数值来自真实演示健康档案，非医疗诊断</div></div>
  <div class="card">
    <div class="rec">
      <div class="status">正在录音</div>
      <div class="mic"><svg width="48" height="48" viewBox="0 0 24 24" fill="#fff"><path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/></svg></div>
      <div class="wave">${waveBars.map(h => `<i style="height:${h}%"></i>`).join('')}</div>
      <div class="timer">00:12 / 00:30</div>
      <div class="row">
        <div class="btn out">✕ 取消</div>
        <div class="btn">✓ 完成</div>
      </div>
      <div class="hint">正在录音，最长 30 秒；点「完成」上传转写或「取消」重来</div>
    </div>
  </div>
  <div class="field"><small>也可以直接输入查询内容</small>帮我查一下上次量的血压</div>
</div></body></html>`,

  '13-android-permission-fallback.png': head('权限与兜底提示') + `<div class="body">
  <div class="lead">说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</div>
  <div class="card soft"><div class="note">AI 生成说明：回答由规则与关键词解析生成，数值来自真实演示健康档案，非医疗诊断</div></div>
  <div class="card">
    <div class="status" style="color:var(--brand-dark)">麦克风权限未开启</div>
    <div class="rec" style="margin-top:10px">
      <div class="mic" style="background:var(--brand)"><svg width="48" height="48" viewBox="0 0 24 24" fill="#fff"><path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/></svg></div>
      <div class="wave">${waveBars.map(() => '<i style="height:7%"></i>').join('')}</div>
      <div class="btn" style="width:100%">🎤 点我说话</div>
    </div>
  </div>
  <div class="card warn">
    <div class="card-title warn">⚠ 麦克风权限未开启</div>
    <div class="answer" style="font-size:15px;font-weight:500;margin:6px 0">麦克风权限已被拒绝，录音无法启动。请点「去系统设置」开启麦克风权限，或直接用文字查询</div>
    <div class="btn warn" style="height:52px;font-size:18px">⚙ 去系统设置</div>
  </div>
  <div class="card warn">
    <div class="card-title warn">语音识别提示</div>
    <div class="answer" style="font-size:16px;margin:6px 0">当前设备不支持语音识别，可打字输入</div>
    <div class="hint" style="text-align:left">请在下方输入问题后点「查询并播报」，同样会得到 AI 回答与 AI 生成说明。</div>
  </div>
</div></body></html>`,

  '14-android-text-fallback.png': head('文字输入兜底') + `<div class="body">
  <div class="lead">说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</div>
  <div class="card soft"><div class="note">AI 生成说明：回答由规则与关键词解析生成，数值来自真实演示健康档案，非医疗诊断</div></div>
  <div class="card warn">
    <div class="card-title warn">语音识别提示</div>
    <div class="answer" style="font-size:16px;margin:6px 0">当前设备不支持语音识别，可打字输入</div>
    <div class="hint" style="text-align:left">请在下方输入问题后点「查询并播报」，同样会得到 AI 回答与 AI 生成说明。</div>
  </div>
  <div style="border:2px solid var(--warn);border-radius:16px;padding:8px;display:flex;flex-direction:column;gap:10px">
    <div class="field focus"><small>也可以直接输入查询内容</small>帮我查一下上次量的血压</div>
    <div class="btn dark" style="height:64px">➤ 查询并播报</div>
  </div>
  <div class="hint">查询已完成，并已为您读出结果</div>
  <div class="card soft">
    <div class="card-title">AI 回答</div>
    <div class="answer">最近一次血压为 138 比 86 毫米汞柱，测量时间 2026年12月30日 08:30。</div>
    <div class="ai-note">AI 生成说明：规则与关键词解析，数值来自真实演示档案，非医疗诊断</div>
    <div class="med">模拟测量·演示数据·非医疗诊断</div>
  </div>
</div></body></html>`,
}

for (const [name, html] of Object.entries(screens)) {
  const tmp = resolve('/tmp', 'anban-voice-' + name.replace('.png', '.html'))
  const png = resolve(OUT, name)
  writeFileSync(tmp, html)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
    `--user-data-dir=/tmp/eldercare-voice-shot-${name}-${Date.now()}`,
    '--window-size=390,844', `--screenshot=${png}`, 'file://' + tmp,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error('渲染失败 ' + name + ': ' + code)))
  })
  console.log('渲染完成（渲染图，非真机实拍）:', png)
}
