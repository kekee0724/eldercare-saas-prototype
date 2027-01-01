// 录屏抓帧：无头 Chrome + CDP 逐帧截图 → /tmp/asr-frames/f_%05d.jpg
import http from 'node:http'
import fs from 'node:fs'
const PORT = 9334
const get = (u) => new Promise((res, rej) => http.get(u, r => { let d = ''; r.on('data', c => d += c); r.on('end', () => res(d)) }).on('error', rej))
async function waitPage() {
  for (let i = 0; i < 100; i++) {
    try {
      const list = JSON.parse(await get(`http://127.0.0.1:${PORT}/json/list`))
      const page = list.find(t => t.type === 'page' && t.url.includes('asr-live'))
      if (page) return page
    } catch {}
    await new Promise(r => setTimeout(r, 150))
  }
  throw new Error('page not found')
}
const page = await waitPage()
const ws = new WebSocket(page.webSocketDebuggerUrl)
let id = 0; const pend = new Map()
ws.addEventListener('message', ev => { const m = JSON.parse(ev.data); if (m.id && pend.has(m.id)) { pend.get(m.id)(m); pend.delete(m.id) } })
await new Promise(r => ws.addEventListener('open', r))
const send = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })) })

fs.rmSync('/tmp/asr-frames', { recursive: true, force: true }); fs.mkdirSync('/tmp/asr-frames', { recursive: true })
let n = 0, doneAt = 0
const t0 = Date.now()
while (true) {
  const t = Date.now() - t0
  const r = await send('Page.captureScreenshot', { format: 'jpeg', quality: 90 })
  if (r.result?.data) { fs.writeFileSync(`/tmp/asr-frames/f_${String(++n).padStart(5, '0')}.jpg`, Buffer.from(r.result.data, 'base64')) }
  if (n % 4 === 0) {
    const ev = await send('Runtime.evaluate', { expression: 'JSON.stringify({done: !!window.__result, status: document.getElementById("status").textContent})', returnByValue: true })
    try {
      const v = JSON.parse(ev.result?.result?.value || '{}')
      if (v.done && !doneAt) { doneAt = Date.now(); fs.writeFileSync('/tmp/asr-result.json', ev.result.result.value) }
    } catch {}
  }
  if (doneAt && Date.now() - doneAt > 2600) break
  if (t > 45000) break
  await new Promise(r => setTimeout(r, 110))
}
console.log('frames', n, 'elapsedMs', Date.now() - t0)
ws.close()
