#!/usr/bin/env node
/**
 * Node 辅助工具：公网健康 / APK SHA-256 / 四 App 版本接口精简校验。
 * 复用 scripts/node/lib/check-core.mjs（与 deploy/verify-final-release.mjs 同源），不重复实现 HTTP 与哈希逻辑。
 * 用法：node scripts/node/check-release.mjs [输出证据路径]
 * 脱敏：不打印令牌、验证码、Cookie 或任何凭证。
 */
import { writeFileSync, mkdtempSync, rmSync } from 'node:fs'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'
import {
  BASE, CURRENT_APPS, APK_FILES,
  sha, local, get, curlGet, createChecker,
} from './lib/check-core.mjs'
import { appUpdateHeaders } from './lib/runtime-env.mjs'

const OUTPUT = process.argv[2] || 'docs/evidence/scripts-tooling-20261231/node-check-release.txt'
const checker = createChecker()
const { ok, lines } = checker
const TMP = mkdtempSync(resolve(tmpdir(), 'eldercare-node-check-'))
const versionsJson = JSON.parse(local('backend/src/main/resources/app-versions.json').toString('utf8'))

lines.push('Node 辅助校验工具运行证据（脱敏，2026-12-31）')
lines.push(`Base: ${BASE}`)
lines.push('定位: 辅助校验工具，复用主系统真实公网接口；不代替 deploy/verify-final-release.mjs 全量发布闸。')
lines.push('')

lines.push('--- 1. 公网健康 ---')
const health = await get('/api/system/health')
const healthJ = JSON.parse(health.buf.toString('utf8'))
ok(health.status === 200 && healthJ?.data?.status === 'UP' && healthJ?.data?.mysql === 'UP' && healthJ?.data?.redis === 'UP',
  'GET /api/system/health → UP', `mysql=${healthJ?.data?.mysql} redis=${healthJ?.data?.redis}`)

lines.push('')
lines.push('--- 2. 四 App 版本接口 latest / history ---')
for (const appKey of Object.keys(CURRENT_APPS)) {
  const ver = CURRENT_APPS[appKey]
  const r = await get(`/api/app-versions/${appKey}/latest?currentVersion=${ver}`, BASE, appUpdateHeaders())
  const j = JSON.parse(r.buf.toString('utf8'))
  const d = j?.data || {}
  const expected = versionsJson.find(v => v.appKey === appKey && v.versionName === ver)
  ok(r.status === 200 && d.latestVersion === ver && d.hasUpdate === false
    && d.sha256 === expected?.sha256 && d.fileSize === expected?.fileSize,
    `${appKey} latest ${ver} 与 app-versions.json 一致`, `sha256=${d.sha256}`)
  const h = await get(`/api/app-versions/${appKey}/history`)
  const hj = JSON.parse(h.buf.toString('utf8'))
  ok(h.status === 200 && Array.isArray(hj?.data) && hj.data.length >= 1,
    `${appKey} history 真实可读`, `${hj.data?.length} 条`)
}
const seg = await get('/api/app-versions/service/latest?currentVersion=1.9.0')
ok(seg.status === 200 && JSON.parse(seg.buf.toString('utf8'))?.data?.hasUpdate === false,
  '分段数值比较：1.0.2 不误判为高于 1.9.0')
ok((await get('/api/app-versions/unknown-app/latest')).status === 404, '未知 appKey → 404')
ok((await get('/api/app-versions/anban/latest?currentVersion=abc')).status === 400, '非法版本号 → 400')

lines.push('')
lines.push('--- 3. 当前四 APK 直链字节数与 SHA-256 ---')
const dlHtml = (await get('/download/')).buf.toString('utf8')
for (const [url, localPath, name] of APK_FILES.slice(0, 4)) {
  const r = curlGet(url, name, TMP)
  const src = local(localPath)
  const hash = sha(r.buf)
  ok(r.status === 200 && r.buf.length === src.length && hash === sha(src) && dlHtml.includes(hash),
    `${name} 远端 / 本地 / 下载页三方一致`, `${r.buf.length} bytes sha256=${hash}`)
}
rmSync(TMP, { recursive: true, force: true })

lines.push('')
lines.push(`结论: PASS — ${checker.passed} 项精简校验全部通过（不含令牌/验证码/Cookie）。`)
const text = lines.join('\n') + '\n'
writeFileSync(resolve(OUTPUT), text, 'utf8')
console.log(`证据已写入: ${OUTPUT}`)
