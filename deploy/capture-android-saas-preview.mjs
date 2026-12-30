#!/usr/bin/env node
/**
 * 按 Android Compose / Material3 视觉令牌 1:1 渲染多租户登录与 AI 语音助手预览稿并截 9 张图。
 * 数据来自公网真实接口；标注：按视觉令牌渲染（非模拟器实拍）。
 */
import { spawn } from 'node:child_process'
import { writeFileSync, mkdirSync, existsSync, cpSync } from 'node:fs'
import { resolve } from 'node:path'

const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve('docs/screenshots/android-saas-preview')
const MIRROR = resolve(process.env.HOME, 'workspace/eldercare/screenshots/android-saas-preview')
const HTML = resolve('docs/android-preview/saas-preview.html')
const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const DEMO_CODE = '246810'
mkdirSync(OUT, { recursive: true })
mkdirSync(MIRROR, { recursive: true })

const sleep = (ms) => new Promise(r => setTimeout(r, ms))
async function api(path, options = {}) {
  for (let attempt = 0; attempt < 4; attempt++) {
    const r = await fetch(BASE + path, {
      ...options,
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    })
    const json = await r.json()
    if (r.status === 429) { await sleep(2500); continue }
    return { status: r.status, json }
  }
  throw new Error('公网限流未恢复: ' + path)
}
const post = (p, body, token) => api(p, {
  method: 'POST', body: JSON.stringify(body),
  headers: token ? { Authorization: 'Bearer ' + token } : {}
})
const get = (p, token) => api(p, { headers: token ? { Authorization: 'Bearer ' + token } : {} })

const types = (await get('/api/public/tenant-types')).json.data.items
const orgs = (await get('/api/public/tenants')).json.data.items
const sms1 = (await post('/api/auth/sms-code', { tenantId: 'T-DEMO-001', phone: '13800000001' })).json.data
const login1 = (await post('/api/auth/phone-login', { tenantId: 'T-DEMO-001', phone: '13800000001', code: DEMO_CODE })).json.data
const token1 = login1.accessToken
const users1 = (await get('/api/users', token1)).json.data
const bp1 = (await get('/api/health/elder/1/latest-blood-pressure', token1)).json.data
const orders1 = (await get('/api/orders', token1)).json.data
const voice1 = (await post('/api/voice/query', { text: '帮我查一下上次量的血压', elderUserId: 1, mode: 'rule' }, token1)).json.data

const sms2 = (await post('/api/auth/sms-code', { tenantId: 'T-DEMO-002', phone: '13800000002' })).json.data
const login2 = (await post('/api/auth/phone-login', { tenantId: 'T-DEMO-002', phone: '13800000002', code: DEMO_CODE })).json.data
const token2 = login2.accessToken
const users2 = (await get('/api/users', token2)).json.data
const bp2 = (await get('/api/health/elder/101/latest-blood-pressure', token2)).json.data
const orders2 = (await get('/api/orders', token2)).json.data

const wechatStatus = (await get('/api/auth/wechat/status')).json.data
const sms3 = (await post('/api/auth/sms-code', { tenantId: 'T-DEMO-003', phone: '13800000003' })).json.data
const wechatPreview = (await post('/api/auth/wechat/demo-bind',
  { tenantId: 'T-DEMO-003', phone: '13800000003', code: DEMO_CODE })).json.data
const disabled = await post('/api/auth/sms-code', { tenantId: 'T-DEMO-DISABLED', phone: '13800000009' })

const esc = (s) => String(s ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))
const icon = (name, size = 28, color = 'currentColor') => {
  const paths = {
    back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
    chevron: '<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
    apartment: '<path d="M17 11V3h-6v3H7V3H1v18h22V3h-6v8h-6V6h2v5h6zm-4 4h2v2h-2v-2zm-4 0h2v2H9v-2zm8 4h2v2h-2v-2zm-8 0h2v2H9v-2zm4 0h2v2h-2v-2zm-8-4h2v2H5v-2z"/>',
    hospital: '<path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-2 10h-4v4h-2v-4H7v-2h4V7h2v4h4v2z"/>',
    home: '<path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>',
    chat: '<path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z"/>',
    info: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"/>',
    health: '<path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-2 10h-4v4h-2v-4H7v-2h4V7h2v4h4v2z"/>',
    call: '<path d="M6.62 10.79a15.053 15.053 0 006.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-10.17 0-18-7.83-18-18 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"/>',
    heart: '<path d="M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3z"/>',
    mic: '<path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/>',
    switch: '<path d="M17.65 6.35A7.958 7.958 0 0012 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0112 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/>',
    check: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>',
  }
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="${color}" aria-hidden="true">${paths[name] || ''}</svg>`
}

const anbanMark = (size = 30) =>
  `<svg width="${size}" height="${size}" viewBox="0 0 512 512" aria-hidden="true"><path d="M256 386 C256 386 118 298 118 204 C118 154 157 116 205 116 C231 116 248 130 256 146 C264 130 281 116 307 116 C355 116 394 154 394 204 C394 298 256 386 256 386 Z" fill="#FFFFFF"/><circle cx="211" cy="213" r="14" fill="#0D9488"/><circle cx="301" cy="213" r="14" fill="#0D9488"/><path d="M194 256 Q256 320 318 256" fill="none" stroke="#0D9488" stroke-width="19" stroke-linecap="round"/></svg>`

const typeIcon = (c) => c === 'COMMUNITY_STATION' ? 'apartment' : c === 'CARE_FACILITY' ? 'hospital' : 'home'
const roleLabel = (r) => ({ STAFF: '服务站工作人员', TENANT_ADMIN: '机构管理员', VIEWER: '只读演示角色' }[r] || '演示角色')
const topbar = (title, showBack = true) =>
  `<div class="topbar"><div class="tb-btn">${showBack ? icon('back', 30, '#0F766E') : ''}</div><div class="title">${esc(title)}</div><div class="tb-btn"></div></div>`
const steps = (n) => `<div class="steps">${[1, 2, 3].map(i =>
  `<div class="step ${i <= n ? 'on' : ''}">${i}</div>${i < 3 ? `<div class="step-line ${i < n ? 'on' : ''}"></div>` : ''}`).join('')}</div>`
const infoCard = (text, warn = false) => `<div class="card info ${warn ? 'warn' : ''}">${esc(text)}</div>`
const bigBtn = (text, warn = false) => `<div class="btn ${warn ? 'warn' : ''}">${esc(text)}</div>`
const outBtn = (text) => `<div class="btn out">${esc(text)}</div>`
const foot = (text = '演示数据全部虚构，不含真实个人信息。') => `<div class="foot">${esc(text)}</div>`
const body = (inner) => `<div class="body">${inner}</div>`

const screen = (key, inner) => `<div class="screen ${key === 'type' ? 'active' : ''}" data-key="${key}">${inner}</div>`

const orgItems = orgs.filter(o => o.tenantType === 'COMMUNITY_STATION')
const screens = {
  type: screen('type', topbar('选择服务类型', false) + body(
    steps(1) +
    `<div class="h-title">您在哪里接受服务？</div><div class="h-sub">请选择服务机构类型，下一步再选具体社区或机构。</div>` +
    infoCard('服务类型与机构列表来自公开只读接口，仅展示演示机构，不显示真实租户信息。') +
    types.map(t => `<div class="card type-item"><div class="ic">${icon(typeIcon(t.code), 32, '#0F766E')}</div><div class="txt"><div class="t">${esc(t.name)}</div><div class="d">${esc(t.description)}</div></div>${icon('chevron', 28, '#64748B')}</div>`).join('') +
    foot('演示机构数据全部虚构；真实机构开通需平台管理员审核。')
  )),
  org: screen('org', topbar('选择具体机构') + body(
    steps(2) +
    `<div class="h-title">选择社区养老站</div><div class="h-sub">下面是该类型的演示机构，请选择您所属机构或社区。</div>` +
    infoCard('机构状态与演示标记均来自真实接口；停用机构暂不能登录。') +
    orgItems.map(o => `<div class="card org-item ${o.status !== 'ACTIVE' ? 'disabled' : ''}"><div class="row"><div class="t">${esc(o.displayName)}</div><div class="badge ${o.status !== 'ACTIVE' ? 'off' : ''}">${o.status === 'ACTIVE' ? '可登录' : '已停用'}</div></div><div class="d">所属社区/院区：${esc(o.communityLabel)}</div><div class="d">${o.isDemo ? '演示机构 · 演示数据全部虚构' : '正式机构'}</div></div>`).join('') +
    foot('切换机构会清除本机缓存并要求重新登录。')
  )),
  phone: screen('phone', topbar('手机号登录') + body(
    steps(3) +
    `<div class="h-title">输入手机号</div><div class="h-sub">选择${esc(login1.tenantName)}后，用演示手机号获取验证码登录。</div>` +
    infoCard(`登录会绑定您所选的机构。演示验证码固定为 ${esc(sms1.demoCode)}，由发码接口返回，仅演示机构可用。`) +
    infoCard('生产环境需接入短信服务商下发真实验证码；当前仅演示机构可用固定演示码 ' + esc(sms1.demoCode) + '。', true) +
    `<div class="field"><div class="label">演示手机号</div><div class="value">${esc(sms1.maskedPhone?.replace('****', '0000') || '13800000001')}</div></div>` +
    bigBtn('获取验证码') +
    `<div class="btn out wechat">${icon('chat', 24, '#0B5A54')}<span>微信登录（演示绑定流程）</span></div>` +
    `<div class="muted small">微信登录尚未接通，入口仅演示绑定流程，不会冒充已登录。</div>` +
    foot('演示手机号与验证码均为虚构，仅用于功能展示。')
  )),
  code: screen('code', topbar('输入验证码') + body(
    steps(3) +
    `<div class="h-title">输入 6 位验证码</div><div class="h-sub">请输入发码接口返回的演示验证码，完成机构绑定登录。</div>` +
    infoCard(`机构：${esc(login1.tenantName)}（${esc(login1.tenantTypeName)}）· 所属片区：${esc(login1.communityLabel)}`) +
    infoCard(`演示验证码：${esc(sms1.demoCode)}（由发码接口返回；仅演示机构可用，生产短信服务商未接入，错码或超次会真实拒绝）`, true) +
    `<div class="field code-field"><div class="label">请输入验证码</div><div class="value code-value">${esc(DEMO_CODE)}</div></div>` +
    bigBtn(`登录并进入${esc(login1.tenantName)}`) +
    outBtn('重新获取验证码') +
    `<div class="muted small">此提示来自真实服务校验：登录结果、租户与角色均由真实后端返回。</div>` +
    foot('演示验证码仅用于本演示环境，生产需接入短信服务商。')
  )),
  wechat: screen('wechat', topbar('微信登录 · 演示绑定流程') + body(
    infoCard('微信登录尚未接通：这里仅演示绑定流程，不冒充已接通微信登录；需机构完成微信开放平台资质与审核后开放。', true) +
    `<div class="h-title">演示绑定流程</div>` +
    infoCard(`第一步：已选择机构 ${esc(login1.tenantName)}（${esc(login1.communityLabel)}）`) +
    infoCard(`第二步：用演示手机号与验证码确认本机构身份（演示码 ${esc(DEMO_CODE)}，仅演示机构可用）`) +
    infoCard('第三步：预览预留的微信绑定信息，不签发真实登录令牌、不获取真实微信身份') +
    infoCard('已确认：演示绑定未接通，不签发登录令牌，无真实微信授权。', true) +
    outBtn('返回手机号登录') +
    foot('未调用微信开放平台，未读取任何微信账号信息；与网页端、助老机器人共用同一机构与流程口径。')
  )),
  home: screen('home', `<div class="hero"><div class="hero-top"><div class="brand-mark">${anbanMark(30)}</div><div><h1>安伴</h1><div class="sub">智慧养老服务</div></div></div><div class="large-row"><span>大字模式</span><span class="sp"></span><small>已开启</small><span class="switch"><i></i></span></div></div>` + body(
    `<div class="card status-card">${icon('check', 28, '#0F766E')}<span>演示服务正常，可以正常使用</span></div>` +
    `<div class="card identity"><div class="lab">所属机构与身份</div><div class="org-name">${esc(login1.tenantName)}</div><div class="d">所属社区/院区：${esc(login1.communityLabel)}</div><div class="d">机构类型：${esc(login1.tenantTypeName)}</div><div class="d">当前角色：${roleLabel(login1.role)}</div><div class="from">以上信息来自真实登录返回 · 演示数据</div></div>` +
    `<div class="section-label">常用功能</div>` +
    `<div class="card entry"><div class="ic amber">${icon('call', 32, '#B45309')}</div><div class="txt"><div class="t">亲情通话</div><div class="d">点击后需再确认一次，防止误触</div></div>${icon('chevron', 28, '#64748B')}</div>` +
    `<div class="card entry"><div class="ic teal">${icon('heart', 32, '#0F766E')}</div><div class="txt"><div class="t">健康记录</div><div class="d">查看最近血压与健康记录</div></div>${icon('chevron', 28, '#64748B')}</div>` +
    `<div class="card entry"><div class="ic teal">${icon('mic', 32, '#0F766E')}</div><div class="txt"><div class="t">AI 语音助手</div><div class="d">AI 生成回答 · 查最近血压或健康摘要</div></div>${icon('chevron', 28, '#64748B')}</div>` +
    outBtn('切换机构（清缓存重登）') +
    `<div class="logout">退出登录</div>` +
    foot('模拟测量·演示数据·非医疗诊断 · 关键操作防误触')
  )),
  switch: screen('switch', topbar('切换租户 · 真实数据对比') + body(
    `<div class="h-title">切换后数据随之变化</div><div class="h-sub">切换机构会清空本机缓存并重新登录；下列数字来自两个演示机构的真实返回。</div>` +
    `<div class="card org-item"><div class="row"><div class="t">切换前：${esc(login1.tenantName)}</div><div class="badge">可登录</div></div><div class="d">机构类型：${esc(login1.tenantTypeName)}</div><div class="d">老人：${esc(users1.slice(0, 2).map(u => u.name).join('、'))} 等 ${users1.length} 人</div><div class="d">最近血压：${bp1.systolic} / ${bp1.diastolic} mmHg（模拟测量·演示数据·非医疗诊断）</div><div class="d">订单：${esc(orders1.slice(0, 2).map(o => o.orderNo).join('、'))} 等 ${orders1.length} 笔</div></div>` +
    `<div class="switch-mid">↓ 清缓存 · 重新选机构登录 ↓</div>` +
    `<div class="card org-item"><div class="row"><div class="t">切换后：${esc(login2.tenantName)}</div><div class="badge">可登录</div></div><div class="d">机构类型：${esc(login2.tenantTypeName)}</div><div class="d">老人：${esc(users2.slice(0, 2).map(u => u.name).join('、'))} 等 ${users2.length} 人</div><div class="d">最近血压：${bp2.systolic} / ${bp2.diastolic} mmHg（模拟测量·演示数据·非医疗诊断）</div><div class="d">订单：${esc(orders2.slice(0, 2).map(o => o.orderNo).join('、'))} 等 ${orders2.length} 笔</div></div>` +
    infoCard(`不同机构的老人名单、血压和订单互不相通；第三演示机构 ${esc(sms3.displayName)} 暂无健康记录时会显示空状态，不会显示其他机构的数据。`) +
    `<div class="muted small">此提示来自真实服务校验；不编造隔离数据。</div>` +
    foot()
  )),
  disabled: screen('disabled', topbar('服务站暂停服务') + body(
    `<div class="card warn-big"><div class="warn-ico">${icon('info', 56, '#B45309')}</div><div class="warn-title">${esc(disabled.json.message)}</div><div class="d">机构：和顺社区照护站</div><div class="muted">已停止的机构不能查看记录。您可以重新选择其他正在服务的机构。</div></div>` +
    infoCard('此提示来自真实服务校验，未显示任何技术细节。') +
    bigBtn('重新选择机构') +
    foot('提示文案面向老人展示，不含地址、端口或技术栈信息。')
  )),
  voice: screen('voice', topbar('AI 语音助手') + body(
    `<div class="muted small">说出「帮我查一下上次量的血压」或「健康摘要」，也可以直接打字查询</div>` +
    infoCard('AI 生成说明：回答由规则与关键词解析生成，数值来自真实演示健康档案，非医疗诊断') +
    `<div class="mic-circle">${icon('mic', 52, '#fff')}</div>` +
    bigBtn('点我说话') +
    `<div class="field"><div class="label">也可以直接输入查询内容</div><div class="value">帮我查一下上次量的血压</div></div>` +
    `<div class="btn ai-dark">查询并播报</div>` +
    `<div class="card ai-result"><div class="ai-title">AI 回答</div><div class="ai-answer">${esc(voice1.answer)}</div>` +
    `<div class="ai-note">${esc(voice1.disclaimer || 'AI 生成说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据')}</div>` +
    `<div class="ai-medical">模拟测量·演示数据·非医疗诊断</div></div>` +
    foot('演示数据全部虚构，不含真实个人信息。')
  )),
}

const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=412,initial-scale=1"><title>Android SaaS 多租户登录预览</title>
<style>
:root{--brand:#0F766E;--brand2:#14B8A6;--brand-dark:#0B5A54;--ink:#0F172A;--muted:#64748B;--bg:#F4F7F6;--card:#FFFFFF;--line:#DCE7E4;--soft:#E7F5F2;--warn:#B45309;--warn-soft:#FFF3E6}
*{box-sizing:border-box}html,body{margin:0;padding:0;overflow:hidden;width:412px;height:915px;background:#e2e8f0;font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;color:var(--ink)}
.phone{width:412px;height:915px;margin:0 auto;background:var(--bg);overflow:hidden;position:relative;box-shadow:0 18px 48px rgba(15,23,42,.18)}
.statusbar{height:28px;background:var(--brand);color:#fff;display:flex;justify-content:space-between;align-items:center;padding:0 16px;font-size:12px;font-weight:600}
.screen{display:none}.screen.active{display:block}
.topbar{height:64px;background:var(--card);display:flex;align-items:center;justify-content:space-between;padding:0 8px;border-bottom:1px solid var(--line)}
.topbar .title{font-size:24px;font-weight:800;color:var(--brand-dark)}.tb-btn{width:56px;height:56px;display:grid;place-items:center}
.body{padding:20px;display:flex;flex-direction:column;gap:14px}
.card{background:var(--card);border:1px solid var(--line);border-radius:16px;box-shadow:0 2px 14px rgba(15,23,42,.05)}
.info{padding:14px 16px;font-size:18px;line-height:1.45;font-weight:600;color:var(--brand-dark);background:var(--soft);border:none}
.info.warn{background:var(--warn-soft);color:var(--warn)}
.steps{display:flex;align-items:center;gap:6px}
.step{width:32px;height:32px;border-radius:999px;background:var(--line);color:#fff;display:grid;place-items:center;font-size:17px;font-weight:800;flex:none}
.step.on{background:var(--brand)}
.step-line{height:4px;flex:1;background:var(--line);border-radius:2px}.step-line.on{background:var(--brand2)}
.h-title{font-size:27px;font-weight:800;line-height:1.25;margin-top:2px}
.h-sub{font-size:18px;color:var(--muted);line-height:1.45;margin-top:-6px}
.type-item{display:flex;align-items:center;gap:14px;padding:18px;min-height:100px}
.type-item .ic{width:56px;height:56px;border-radius:16px;background:var(--soft);display:grid;place-items:center;flex:none}
.type-item .txt{flex:1}.type-item .t{font-size:24px;font-weight:800}.type-item .d{font-size:16px;color:var(--muted);margin-top:4px;line-height:1.35}
.org-item{padding:18px}.org-item.disabled{background:var(--warn-soft);border-color:var(--warn)}
.org-item .row{display:flex;align-items:center;justify-content:space-between;gap:10px}
.org-item .t{font-size:22px;font-weight:800;line-height:1.3}
.badge{font-size:16px;font-weight:800;color:var(--brand);flex:none}.badge.off{color:var(--warn)}
.org-item .d{font-size:18px;margin-top:8px;line-height:1.4}.org-item .d.muted{font-size:16px;color:var(--muted);margin-top:4px}
.field{border:1.5px solid var(--line);border-radius:16px;background:#fff;padding:14px 16px;min-height:74px}
.field .label{font-size:16px;color:var(--muted)}.field .value{font-size:22px;font-weight:700;margin-top:4px}
.code-field{min-height:86px}.code-value{font-size:30px;font-weight:800;letter-spacing:8px;color:var(--brand-dark)}
.btn{background:var(--brand);color:#fff;border-radius:12px;min-height:62px;display:flex;align-items:center;justify-content:center;gap:10px;font-size:22px;font-weight:800;padding:0 16px}
.btn.warn{background:var(--warn)}.btn.out{background:#fff;border:1.5px solid var(--line);color:var(--brand-dark);font-size:20px}
.btn.wechat{min-height:58px}
.foot{text-align:center;color:var(--muted);font-size:15px;padding:6px 0 8px}
.muted{color:var(--muted)}.small{font-size:16px;line-height:1.45;text-align:center}
.logout{text-align:center;font-size:19px;color:var(--muted);padding:8px}
.hero{background:linear-gradient(135deg,#0F766E,#0D9488 60%,#14B8A6);color:#fff;padding:22px 20px}
.hero-top{display:flex;align-items:center;gap:12px}.brand-mark{width:48px;height:48px;border-radius:999px;background:rgba(255,255,255,.18);display:grid;place-items:center;flex:none}
.hero h1{font-size:27px;line-height:1.2;margin:0;font-weight:800}.hero .sub{font-size:15px;opacity:.9;margin-top:2px}
.large-row{margin-top:16px;background:rgba(255,255,255,.14);border-radius:999px;padding:8px 16px;display:flex;align-items:center;gap:8px;font-size:18px;font-weight:700}
.large-row .sp{flex:1}.large-row small{font-size:15px;font-weight:500;opacity:.9}
.switch{width:44px;height:24px;border-radius:12px;background:#fff;position:relative;flex:none}.switch i{position:absolute;right:3px;top:3px;width:18px;height:18px;border-radius:999px;background:var(--brand)}
.status-card{display:flex;align-items:center;gap:12px;padding:16px;background:var(--soft);border:none;font-size:20px;font-weight:600}
.identity{padding:18px;border-left:4px solid var(--brand2)}.identity .lab{font-size:20px;font-weight:800;color:var(--brand-dark);margin-bottom:8px}
.identity .org-name{font-size:26px;font-weight:800;margin-bottom:6px}.identity .d{font-size:18px;line-height:1.6}
.identity .from{font-size:16px;color:var(--brand);font-weight:700;margin-top:8px}
.section-label{font-size:22px;font-weight:700}.section-label::before{content:"";display:inline-block;width:4px;height:22px;border-radius:2px;background:var(--brand2);margin-right:10px;vertical-align:-3px}
.entry{display:flex;align-items:center;gap:16px;padding:18px;min-height:106px}
.entry .ic{width:54px;height:54px;border-radius:16px;display:grid;place-items:center;flex:none}
.entry .ic.amber{background:var(--warn-soft)}.entry .ic.teal{background:var(--soft)}
.entry .txt{flex:1}.entry .t{font-size:25px;font-weight:800}.entry .d{font-size:18px;color:var(--muted);margin-top:4px}
.switch-mid{text-align:center;font-size:17px;font-weight:800;color:var(--brand);padding:2px}
.warn-big{padding:24px;text-align:center;background:var(--warn-soft);border-color:var(--warn)}
.warn-ico{margin-bottom:12px}.warn-title{font-size:27px;font-weight:800;line-height:1.4;color:var(--warn);margin-bottom:12px}.warn-big .d{font-size:20px;margin-bottom:6px}
.mic-circle{width:104px;height:104px;border-radius:999px;background:var(--brand);display:grid;place-items:center;margin:4px auto}
.btn.ai-dark{background:var(--brand-dark)}
.ai-result{padding:18px;background:var(--soft);border-left:6px solid #2563EB}.ai-title{font-size:21px;font-weight:800;color:#1D4ED8;margin-bottom:8px}
.ai-answer{font-size:20px;font-weight:600;line-height:1.5}.ai-note{margin-top:10px;padding:8px 10px;background:#EFF6FF;color:#1E40AF;border-radius:8px;font-size:16px;line-height:1.45;font-weight:600}
.ai-medical{margin-top:8px;font-size:16px;color:var(--warn);font-weight:600}
</style></head><body>
<div class="phone"><div class="statusbar"><span>17:20</span><span>▮▮▮  ᯤ  86%</span></div>
${Object.values(screens).join('\n')}
</div><script>
const s = new URLSearchParams(location.search).get('screen') || 'type';
document.querySelectorAll('.screen').forEach(el => el.classList.toggle('active', el.dataset.key === s));
</script></body></html>`

writeFileSync(HTML, html, 'utf8')
console.log('预览稿已生成:', HTML)
console.log('真实接口数据摘要（脱敏）：', JSON.stringify({
  types: types.length, orgs: orgs.length, tenantA: login1.tenantId, tenantB: login2.tenantId,
  disabledStatus: disabled.status, wechatConnected: wechatStatus.connected,
}))

const shots = [
  ['01-tenant-type', 'type'],
  ['02-tenant-org', 'org'],
  ['03-phone-login', 'phone'],
  ['04-sms-code', 'code'],
  ['05-wechat-demo', 'wechat'],
  ['06-home-tenant', 'home'],
  ['07-switch-isolation', 'switch'],
  ['08-disabled-notice', 'disabled'],
  ['09-ai-voice', 'voice'],
]
for (const [file, key] of shots) {
  const png = resolve(OUT, `${file}.png`)
  const args = [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
    '--hide-scrollbars', '--force-device-scale-factor=1', '--virtual-time-budget=1500',
    `--user-data-dir=/tmp/eldercare-saas-preview-${key}-${Date.now()}`,
    '--window-size=412,915', `--screenshot=${png}`,
    `file://${HTML}?screen=${key}`,
  ]
  await new Promise((done, fail) => {
    const p = spawn(CHROME, args, { stdio: 'ignore' })
    p.on('exit', code => code === 0 && existsSync(png) ? done() : fail(new Error(`截图失败 ${key}: ${code}`)))
  })
  cpSync(png, resolve(MIRROR, `${file}.png`))
  console.log('截图:', png)
}
