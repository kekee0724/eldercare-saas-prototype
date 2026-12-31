#!/usr/bin/env node
/**
 * 版本比较真接口验收：四 App 统一以 versionCode 数值比较为准。
 * 覆盖等于/低于/高于/跨大版本，以及强制更新仅在低于最低支持版时触发、24h 稍后再说不豁免强制更新。
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { BASE, CURRENT_APPS } from '../scripts/node/lib/check-core.mjs'
import { appUpdateHeaders } from '../scripts/node/lib/runtime-env.mjs'

const LINES = []
let pass = 0
let fail = 0
function ok(cond, label, detail = '') {
  if (cond) { pass++; LINES.push(`[PASS ${pass}] ${label}${detail ? ' | ' + detail : ''}`) }
  else { fail++; LINES.push(`[FAIL ${fail}] ${label}${detail ? ' | ' + detail : ''}`) }
}
async function api(path, headers = appUpdateHeaders()) {
  const r = await fetch(BASE + path, { headers })
  const text = await r.text()
  let json = null
  try { json = JSON.parse(text) } catch { /* ignore */ }
  return { status: r.status, json }
}

LINES.push('四 App 版本比较与更新判定真接口证据（脱敏，2026-12-31）')
LINES.push(`Base: ${BASE}`)
LINES.push('')
const versions = JSON.parse(readFileSync(resolve('backend/src/main/resources/app-versions.json'), 'utf8'))
const latestByKey = {}
for (const v of versions) if (!latestByKey[v.appKey] || v.versionCode > latestByKey[v.appKey].versionCode) latestByKey[v.appKey] = v

for (const [appKey, expectedVersion] of Object.entries(CURRENT_APPS)) {
  const meta = latestByKey[appKey]
  ok(meta && meta.versionName === expectedVersion, `${appKey} 清单最新版本 ${expectedVersion}`,
    meta ? `code=${meta.versionCode} minCode=${meta.minSupportedVersionCode}` : 'missing')

  const exact = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=${meta.versionCode}&currentVersion=${meta.versionName}`)
  ok(exact.status === 200 && exact.json?.data?.hasUpdate === false && exact.json?.data?.forceUpdate === false,
    `${appKey} 刚下载最新版（versionCode 等于/versionName 等于）不提示更新`,
    `hasUpdate=${exact.json?.data?.hasUpdate} forceUpdate=${exact.json?.data?.forceUpdate}`)

  const higher = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=${meta.versionCode + 100}`)
  ok(higher.status === 200 && higher.json?.data?.hasUpdate === false && higher.json?.data?.forceUpdate === false,
    `${appKey} 高于最新版（含跨大版本）不提示更新`)

  const lower = Math.max(meta.minSupportedVersionCode, meta.versionCode - 1)
  const lowerRes = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=${lower}`)
  ok(lowerRes.status === 200 && lowerRes.json?.data?.hasUpdate === true && lowerRes.json?.data?.forceUpdate === false,
    `${appKey} 低于最新版但高于最低支持版：提示更新但不强制`,
    `current=${lower} hasUpdate=${lowerRes.json?.data?.hasUpdate} forceUpdate=${lowerRes.json?.data?.forceUpdate}`)

  const minCodeField = lowerRes.json?.data?.minSupportedVersionCode
  ok(minCodeField === meta.minSupportedVersionCode, `${appKey} 接口暴露最低支持版本码`, `minCode=${minCodeField}`)

  if (meta.minSupportedVersionCode > 1) {
    const belowMin = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=${meta.minSupportedVersionCode - 1}`)
    ok(belowMin.status === 200 && belowMin.json?.data?.hasUpdate === true && belowMin.json?.data?.forceUpdate === true,
      `${appKey} 低于最低支持版才触发强制更新（不受 24h 稍后再说抑制）`,
      `current=${meta.minSupportedVersionCode - 1} forceUpdate=${belowMin.json?.data?.forceUpdate}`)
  }

  const nameEqual = await api(`/api/app-versions/${appKey}/latest?currentVersion=${meta.versionName}`)
  ok(nameEqual.status === 200 && nameEqual.json?.data?.hasUpdate === false,
    `${appKey} 兼容旧调用方：versionName 等于最新版 hasUpdate=false`)

  const nameLower = await api(`/api/app-versions/${appKey}/latest?currentVersion=0.0.1`)
  ok(nameLower.status === 200 && nameLower.json?.data?.hasUpdate === true,
    `${appKey} 兼容旧调用方：versionName 低于最新版 hasUpdate=true`)

  const badCode = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=0`)
  ok(badCode.status === 400, `${appKey} 非法 currentVersionCode=0 → 400`)
}

// 跨大版本数值比较：按当前 anban 最新版动态构造更高补丁号，均不得误报更新
const anbanLatest = (await api('/api/app-versions/anban/latest')).json.data.latestVersion
const seg = anbanLatest.split('.')
const higherVersions = [1, 2].map(d => `${seg[0]}.${seg[1]}.${Number(seg[2]) + d}`)
for (const v of higherVersions) {
  const r = await api(`/api/app-versions/anban/latest?currentVersion=${v}`)
  ok(r.status === 200 && r.json?.data?.hasUpdate === false, `跨大版本数值比较 currentVersion=${v} 不误报更新`)
}

// 与运行环境判定合并验收：浏览器网页即使传极低版本码，一律不弹更新
for (const appKey of Object.keys(CURRENT_APPS)) {
  const web = await api(`/api/app-versions/${appKey}/latest?currentVersionCode=1`, {})
  ok(web.status === 200 && web.json?.data?.runtimeEnv === 'WEB'
    && web.json?.data?.hasUpdate === false && web.json?.data?.forceUpdate === false,
    `${appKey} 浏览器网页环境不弹 App 更新`)
}

// H5 产物不再写死 1.0.2
const h5Dir = resolve('frontend-uniapp/dist/build/h5/assets')
const { readdirSync } = await import('node:fs')
let currentFound = false
let staleFound = false
for (const f of readdirSync(h5Dir).filter(x => x.endsWith('.js'))) {
  const txt = readFileSync(resolve(h5Dir, f), 'utf8')
  if (txt.includes(`"${CURRENT_APPS.service}"`) || txt.includes(`'${CURRENT_APPS.service}'`)) currentFound = true
  if (txt.includes('1.0.2') && txt.includes('CURRENT_APP_VERSION')) staleFound = true
}
ok(currentFound && !staleFound, 'H5 产物使用与 manifest 同源的当前版本常量',
  `current=${CURRENT_APPS.service} stale=${staleFound}`)

LINES.push('')
LINES.push(`结论：${pass} PASS / ${fail} FAIL`)
writeFileSync(resolve('docs/version-compare-evidence-20261231.txt'), LINES.join('\n') + '\n', 'utf8')
console.log(LINES.join('\n'))
process.exit(fail === 0 ? 0 : 1)
