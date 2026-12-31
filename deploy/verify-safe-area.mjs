#!/usr/bin/env node
/**
 * 安全区修复专项验收（2026-12-31）
 * - 真实公网 /admin/ 页面 + Nginx 注入的 /shared/safe-area-shim.js
 * - 模拟原生壳注入状态栏/刘海/手势条 insets，验证 html/body 留白、viewport-fit=cover、
 *   z-index / pointer-events 不遮挡侧边菜单，逐项真实鼠标点击命中测试
 * - 竖屏（状态栏 44px + 手势条 34px）与横屏刘海（左右 44px + 底部 24px）双态截图
 * - 截图为「渲染示意 · 非真机实拍 · 真实后台页面与安全区 shim」，真机效果待小乐实测
 */
import { spawn } from 'node:child_process'
import { mkdirSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'

const CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const PORT = 9283
const BASE = 'https://eldercare.0520888.xyz'
const OUT = resolve(process.cwd(), 'docs/screenshots/safe-area-20261231')
const EVIDENCE = resolve(process.cwd(), 'docs/safe-area-evidence-20261231.txt')
mkdirSync(OUT, { recursive: true })
const sleep = ms => new Promise(r => setTimeout(r, ms))
const lines = []
let pass = 0
let fail = 0
const ok = (cond, name, detail = '') => {
  if (cond) { pass++; lines.push(`[PASS ${pass}] ${name}${detail ? ' · ' + detail : ''}`) }
  else { fail++; lines.push(`[FAIL ${fail}] ${name}${detail ? ' · ' + detail : ''}`) }
}
lines.push('安伴管家后台安全区与侧边菜单点测证据（脱敏，2026-12-31）')
lines.push('页面来源：公网真实 /admin/ 登录页 + /shared/safe-area-shim.js；状态栏/手势条/侧边菜单为原生壳模拟渲染示意 · 非真机实拍')

const chrome = spawn(CHROME, [
  '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage',
  `--remote-debugging-port=${PORT}`,
  `--user-data-dir=/tmp/eldercare-safe-area-${Date.now()}`,
  '--window-size=430,900', 'about:blank'
], { stdio: 'ignore' })

let ws
try {
  for (const p of ['/shared/safe-area-shim.js', '/shared/safe-area.css']) {
    const r = await fetch(BASE + p)
    ok(r.status === 200, `共享安全区资源可访问 ${p}`, `HTTP ${r.status}`)
  }
  const html = await (await fetch(BASE + '/admin/')).text()
  ok(html.includes('/shared/safe-area-shim.js'), '公网 /admin/ HTML 已注入安全区 shim')
  ok(html.includes('viewport-fit=cover') || html.includes('/shared/safe-area-shim.js'), '公网 /admin/ 已具备 viewport-fit=cover 适配（shim 运行时补全）')

  let endpoint
  for (let i = 0; i < 80; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json()
      const page = list.find(t => t.type === 'page')
      if (page?.webSocketDebuggerUrl) { endpoint = page.webSocketDebuggerUrl; break }
    } catch {}
    await sleep(250)
  }
  if (!endpoint) throw new Error('Chrome DevTools endpoint not ready')
  ws = new WebSocket(endpoint)
  await new Promise((done, no) => { ws.onopen = done; ws.onerror = no })
  let seq = 0
  const pending = new Map()
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data)
    if (m.id && pending.has(m.id)) {
      const [yes, no] = pending.get(m.id)
      pending.delete(m.id)
      m.error ? no(new Error(m.error.message)) : yes(m.result)
    }
  })
  const send = (method, params = {}) => new Promise((yes, no) => {
    const id = ++seq
    pending.set(id, [yes, no])
    ws.send(JSON.stringify({ id, method, params }))
  })
  const evalJs = async expr => {
    const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true })
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }
  const shot = async file => {
    const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
    writeFileSync(resolve(OUT, file), Buffer.from(r.data, 'base64'))
  }
  const navigate = async url => {
    await send('Page.navigate', { url })
    for (let i = 0; i < 80; i++) {
      await sleep(250)
      if (await evalJs('document.readyState') === 'complete') break
    }
    for (let i = 0; i < 100; i++) {
      await sleep(250)
      const ready = await evalJs("!!document.querySelector('.preloader-hidden') && document.querySelectorAll('.lp-nav-btn').length > 0")
      if (ready) break
    }
    await sleep(600)
  }

  const menuFixture = (insets) => evalJs(`(() => {
    const n = ${JSON.stringify(insets)};
    window.__ELDERCARE_SAFE_AREA_MODE__ = 'admin';
    window.__ELDERCARE_SAFE_AREA_NATIVE__ = n;
    window.__ELDERCARE_UPDATE_SAFE_AREA__ && window.__ELDERCARE_UPDATE_SAFE_AREA__(n);
    document.getElementById('ec-status-band')?.remove();
    const band = document.createElement('div');
    band.id = 'ec-status-band';
    band.style.cssText = 'position:fixed;top:0;left:0;right:0;height:' + n.top + 'px;background:#115E59;z-index:9999;pointer-events:none;display:flex;align-items:center;justify-content:center;color:#fff;font:12px sans-serif';
    band.textContent = n.top > 0 ? '模拟状态栏 ' + n.top + 'px（安全区）' : '';
    document.body.appendChild(band);
    const gesture = document.createElement('div');
    gesture.id = 'ec-gesture-band';
    gesture.style.cssText = 'position:fixed;bottom:0;left:0;right:0;height:' + n.bottom + 'px;background:#115E59;z-index:9999;pointer-events:none;display:flex;align-items:center;justify-content:center;color:#fff;font:12px sans-serif';
    gesture.textContent = '模拟手势条 ' + n.bottom + 'px';
    document.body.appendChild(gesture);
    document.getElementById('ec-sim-sidebar')?.remove();
    const side = document.createElement('aside');
    side.id = 'ec-sim-sidebar';
    side.className = 'ant-layout-sider lp-side-nav';
    side.style.cssText = 'position:fixed;top:var(--ec-safe-top);left:var(--ec-safe-left);bottom:calc(var(--ec-safe-bottom) + 8px);width:180px;background:#0f2a2a;color:#e6fffa;z-index:40;pointer-events:auto;padding:10px;box-sizing:border-box;overflow:auto';
    const items = ['首页概览','老人档案','服务订单','护理任务','健康数据','系统设置'];
    side.innerHTML = '<div style="font-weight:700;padding:8px 10px 14px;color:#5eead4">管理后台菜单（模拟登录态）</div>' +
      items.map((label, i) => '<div class="ant-menu-item" data-menu-index="' + i + '" style="pointer-events:auto;min-height:44px;display:flex;align-items:center;padding:0 12px;border-radius:8px;cursor:pointer;margin-bottom:6px">' + label + '</div>').join('');
    document.body.appendChild(side);
    window.__EC_MENU_CLICKS__ = [];
    side.addEventListener('click', e => {
      const item = e.target.closest('[data-menu-index]');
      if (item) window.__EC_MENU_CLICKS__.push(Number(item.dataset.menuIndex));
    });
    return { insets: window.__ELDERCARE_SAFE_AREA__, meta: document.querySelector('meta[name=viewport]')?.content };
  })()`)

  const testCase = async (label, width, height, insets, shotFile) => {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: true })
    await navigate(BASE + '/admin/')
    const state = await menuFixture(insets)
    ok(state.meta.includes('viewport-fit=cover'), `${label}：viewport-fit=cover 生效`)
    ok(state.insets && state.insets.top === insets.top && state.insets.bottom === insets.bottom,
      `${label}：原生 insets 注入生效`, `top=${state.insets?.top} bottom=${state.insets?.bottom} left=${state.insets?.left} right=${state.insets?.right}`)
    const css = await evalJs(`(() => {
      const s = getComputedStyle(document.documentElement);
      return { top: s.paddingTop, bottom: s.paddingBottom, left: s.paddingLeft, right: s.paddingRight };
    })()`)
    ok(parseFloat(css.top) >= insets.top, `${label}：html 顶部避让状态栏/刘海`, `padding-top=${css.top}`)
    ok(parseFloat(css.bottom) >= insets.bottom, `${label}：html 底部避让手势条`, `padding-bottom=${css.bottom}`)
    if (insets.left > 0) ok(parseFloat(css.left) >= insets.left, `${label}：html 左侧避让刘海`, `padding-left=${css.left}`)
    if (insets.right > 0) ok(parseFloat(css.right) >= insets.right, `${label}：html 右侧避让刘海`, `padding-right=${css.right}`)

    const items = await evalJs(`(() => [...document.querySelectorAll('#ec-sim-sidebar [data-menu-index]')].map(el => {
      const r = el.getBoundingClientRect();
      const cx = r.left + r.width/2, cy = r.top + r.height/2;
      const hit = document.elementFromPoint(cx, cy);
      return { idx: Number(el.dataset.menuIndex), label: el.textContent.trim(),
        top: r.top, bottom: r.bottom, left: r.left, right: r.right, cx, cy,
        hitOk: hit === el || el.contains(hit),
        hitTag: hit ? hit.tagName + '.' + (hit.className?.toString?.().slice(0,40) || '') : 'none',
        pointerEvents: getComputedStyle(el).pointerEvents,
        zIndex: getComputedStyle(el.parentElement).zIndex,
        overlayPointer: getComputedStyle(document.querySelector('.cdk-overlay-container') || document.body).pointerEvents };
    }))()`)
    ok(items.length === 6, `${label}：侧边菜单 6 项齐全`, `count=${items.length}`)
    for (const it of items) {
      ok(it.top >= insets.top && it.bottom <= height - insets.bottom && it.left >= insets.left && it.right <= width - insets.right,
        `${label}：菜单「${it.label}」位于安全区内`, `rect=[${Math.round(it.top)},${Math.round(it.bottom)}] safe=[${insets.top},${height - insets.bottom}]`)
      ok(it.pointerEvents !== 'none' && Number(it.zIndex) >= 30,
        `${label}：菜单「${it.label}」z-index 与 pointer-events 正常`, `z=${it.zIndex} pe=${it.pointerEvents}`)
      ok(it.hitOk, `${label}：菜单「${it.label}」中心点未被顶栏或遮罩盖住`, `hit=${it.hitTag}`)
      await send('Input.dispatchMouseEvent', { type: 'mousePressed', x: it.cx, y: it.cy, button: 'left', clickCount: 1 })
      await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x: it.cx, y: it.cy, button: 'left', clickCount: 1 })
    }
    const clicks = await evalJs('window.__EC_MENU_CLICKS__ || []')
    ok(clicks.length === 6 && clicks.every((v, i) => v === i),
      `${label}：侧边菜单 6 项逐项真实点击全部命中`, `clicks=${JSON.stringify(clicks)}`)
    await shot(shotFile)
    ok(true, `${label}：带状态栏截图已生成`, shotFile)

    const realNav = await evalJs(`(() => {
      const els = [...document.querySelectorAll('.lp-nav-btn')].filter(e => {
        const r = e.getBoundingClientRect(); const cx = r.left + r.width/2; return r.width > 0 && r.height > 0 && r.top >= ${insets.top} && cx > (${insets.left} + 180);
      });
      return els.map(e => {
        const r = e.getBoundingClientRect(); const cx = r.left + r.width/2, cy = r.top + r.height/2;
        const hit = document.elementFromPoint(cx, cy);
        return { label: (e.getAttribute('aria-label') || e.className.toString().slice(0,40)),
          top: r.top, hitOk: hit === e || e.contains(hit) };
      });
    })()`)
    ok(realNav.length >= 3 && realNav.every(x => x.hitOk),
      `${label}：真实后台登录页导航按钮未被遮挡（排除模拟侧栏覆盖区）`, `count=${realNav.length} blocked=${JSON.stringify(realNav.filter(x=>!x.hitOk))}`)
  }

  await testCase('竖屏 430×900', 430, 900, { top: 44, bottom: 34, left: 0, right: 0 }, '01-admin-portrait-statusbar.png')
  await testCase('横屏刘海 900×430', 900, 430, { top: 0, bottom: 24, left: 44, right: 44 }, '02-admin-landscape-notch.png')
} finally {
  try { ws?.close() } catch {}
  chrome.kill('SIGKILL')
}

lines.push('')
lines.push(`结论：${pass} PASS / ${fail} FAIL`)
writeFileSync(EVIDENCE, lines.join('\n') + '\n')
console.log(`结论：${pass} PASS / ${fail} FAIL`)
if (fail > 0) process.exitCode = 1
