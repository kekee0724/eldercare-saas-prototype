#!/usr/bin/env node
/**
 * ASR 降级修复预览截图（按 Compose/Material3 视觉令牌 1:1 渲染，非真机实拍）：
 *  01-voice-idle.png              点「点我说话」之前：准备就绪，点按开始 · 最长 30 秒
 *  02-voice-asr-unavailable.png   无系统语音识别的手机点按后：直接进入「语音识别不可用」，
 *                                 提示在录音前出现，不出现 00:00 计时 / 取消 / 完成等录音中控件
 * 文案从 android-robot/.../VoiceScreen.kt 源码读取，避免预览与实现漂移。
 * 用法：node deploy/capture-asr-fallback-20261231.mjs
 */
import { spawn } from 'node:child_process'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const OUT = resolve(REPO, 'docs/screenshots/asr-fallback-20261231')
const SRC = readFileSync(resolve(REPO, 'android-robot/app/src/main/java/com/eldercare/robot/ui/VoiceScreen.kt'), 'utf8')

// 从源码提取 startVoice 降级分支文案：setAsrUnavailable("...") 且含「系统语音识别」
const startVoiceBlock = SRC.slice(SRC.indexOf('startVoice = {'), SRC.indexOf('// 录音波形与计时'))
const asrMsg = [...startVoiceBlock.matchAll(/setAsrUnavailable\("([^"]+)"\)/g)]
  .map(m => m[1])
  .find(s => s.includes('系统语音识别'))
if (!asrMsg) throw new Error('未从 VoiceScreen.kt 的 startVoice 分支解析到降级文案')
if (/startAudioCapture\s*\(/.test(startVoiceBlock)) throw new Error('startVoice 仍会启动录音，降级提示不在录音前')

const W = 412, H = 915
const css = `
:root{--brand:#0F766E;--brand2:#14B8A6;--brand-dark:#0B5A54;--ink:#0F172A;--muted:#64748B;--bg:#F4F7F6;--card:#FFFFFF;--line:#DCE7E4;--soft:#E7F5F2;--warn:#B45309;--warn-soft:#FFF3E6}
*{box-sizing:border-box}
html,body{margin:0;padding:0;width:${W}px;height:${H}px;overflow:hidden;background:var(--bg);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;color:var(--ink)}
.statusbar{height:28px;background:var(--card);color:var(--ink);display:flex;justify-content:space-between;align-items:center;padding:0 16px;font-size:12px;font-weight:600}
.topbar{height:64px;background:var(--card);display:flex;align-items:center;justify-content:space-between;padding:0 4px}
.topbar .title{font-size:20px;font-weight:700;color:var(--brand-dark);text-align:center;flex:1}
.tb-btn{width:56px;height:56px;display:grid;place-items:center}
.body{padding:16px;display:flex;flex-direction:column;gap:14px}
.lead{font-size:15px;line-height:1.45;color:var(--muted);margin:0}
.card{background:var(--card);border-radius:16px;padding:14px}
.card.soft{background:var(--soft)}
.card.warn{background:var(--warn-soft)}
.note{font-size:13px;line-height:1.45;color:var(--brand-dark)}
.rec{display:flex;flex-direction:column;align-items:center;gap:10px;width:100%}
.status{font-size:18px;font-weight:800;color:var(--brand-dark);text-align:center}
.mic{width:96px;height:96px;border-radius:999px;background:var(--brand);display:grid;place-items:center;color:#fff}
.wave{height:72px;width:100%;display:flex;align-items:center;justify-content:space-between;gap:4px;padding:0 4px}
.wave i{display:block;flex:1;border-radius:999px;background:var(--brand);height:7%}
.timer{font-size:17px;font-weight:700;color:var(--brand-dark)}
.btn{height:64px;border-radius:12px;display:flex;align-items:center;justify-content:center;gap:8px;font-size:22px;font-weight:800;color:#fff;background:var(--brand)}
.btn.dark{background:var(--brand-dark);font-size:23px}
.card-title{font-size:18px;font-weight:700;color:var(--warn);margin:0}
.fb-msg{font-size:17px;line-height:1.5;font-weight:600;color:var(--ink);margin:6px 0}
.fb-note{font-size:13px;line-height:1.45;color:var(--muted);margin:0}
.fallback-wrap{border:2px solid var(--warn);border-radius:16px;padding:8px;display:flex;flex-direction:column;gap:10px}
.field{min-height:88px;border:1.5px solid var(--line);border-radius:12px;padding:10px 12px;font-size:17px;color:var(--ink);background:#fff}
.field small{display:block;font-size:14px;color:var(--muted);margin-bottom:4px}
.hint{text-align:center;font-size:13px;color:var(--muted)}
.ai-title{font-size:18px;font-weight:700;color:var(--brand-dark);margin:0}
.ai-body{font-size:17px;line-height:1.5;color:var(--muted);margin:8px 0 4px}
.ai-note{font-size:13px;line-height:1.45;color:var(--brand-dark);margin:4px 0}
.med{font-size:13px;color:var(--warn)}
`

const micIcon = (size = 48) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="#fff"><path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/></svg>`
const backIcon = `<svg width="30" height="30" viewBox="0 0 24 24" fill="#0F766E"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg>`
const sendIcon = `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/></svg>`

const head = (title) => `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>${title}</title><style>${css}</style></head><body>
<div class="statusbar"><span>17:20</span><span>▮▮▮  ᯤ  86%</span></div>
<div class="topbar"><div class="tb-btn">${backIcon}</div><div class="title">AI 语音助手 · 查演示长辈</div><div class="tb-btn"></div></div>`

const waveBars = Array.from({ length: 28 }, () => '<i></i>').join('')
const recCard = (status) => `
  <div class="card">
    <div class="rec">
      <div class="status">${status}</div>
      <div class="mic">${micIcon(48)}</div>
      <div class="wave">${waveBars}</div>
      <div class="timer">点按开始 · 最长 30 秒</div>
      <div class="btn" style="width:100%">${micIcon(26)} 点我说话</div>
    </div>
  </div>`

const inputBlock = (highlight) => `
  <div class="${highlight ? 'fallback-wrap' : ''}">
    <div class="field"><small>也可以直接输入查询内容</small>帮我查一下上次量的血压</div>
    <div class="btn dark" style="width:100%">${sendIcon} 查询并播报</div>
  </div>`

const tail = (hint) => `
  <div class="hint">${hint}</div>
  <div class="card soft">
    <p class="ai-title">演示长辈的 AI 回答</p>
    <p class="ai-body">AI 回答会显示在这里，并为您读出声音</p>
    <p class="ai-note">AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自演示长辈的真实演示档案，非医疗诊断，不可用时降级规则引擎</p>
    <p class="med">非医疗诊断</p>
  </div>
</div></body></html>`

const lead = `<p class="lead">这里查的是演示长辈的健康数据：说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</p>`
const aiNote = `<div class="card soft"><div class="note">AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自演示长辈的真实演示健康档案，非医疗诊断，不可用时降级规则引擎</div></div>`

const screens = {
  '01-voice-idle.png': head('语音助手-点按前') + `<div class="body">
    ${lead}${aiNote}${recCard('准备就绪')}${inputBlock(false)}${tail('点下方按钮说话，或在输入框里打字查询')}`,

  '02-voice-asr-unavailable.png': head('语音助手-ASR降级提示在录音前') + `<div class="body">
    ${lead}${aiNote}${recCard('语音识别不可用')}
    <div class="card warn">
      <p class="card-title">语音识别提示</p>
      <p class="fb-msg">${asrMsg}</p>
      <p class="fb-note">请在下方输入问题后点「查询并播报」，同样会得到 AI 回答与 AI 生成说明。</p>
    </div>
    ${inputBlock(true)}${tail(asrMsg)}`,
}

mkdirSync(OUT, { recursive: true })
for (const [name, html] of Object.entries(screens)) {
  const tmp = resolve('/tmp', 'asr-fallback-' + name.replace('.png', '.html'))
  const png = resolve(OUT, name)
  writeFileSync(tmp, html)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1200',
    `--user-data-dir=/tmp/eldercare-asr-shot-${name}-${Date.now()}`,
    `--window-size=${W},${H}`, `--screenshot=${png}`, 'file://' + tmp,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error('渲染失败 ' + name + ': ' + code)))
  })
  console.log('渲染完成（Compose 令牌 1:1 渲染，非真机实拍）:', png)
}
console.log('降级文案（取自 VoiceScreen.kt）:', asrMsg)
