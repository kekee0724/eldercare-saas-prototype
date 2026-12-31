#!/usr/bin/env node
/**
 * 运行环境判定真接口与端侧门禁：网页不弹 App 更新，仅原生 App 与 uni-app 打包 App 才弹。
 * 与版本比较修复合并验收：网页不弹、App 等于最新版不弹、App 低于最新版才弹、强制更新阈值。
 */
import { readFileSync, writeFileSync, readdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { BASE, CURRENT_APPS, get } from '../scripts/node/lib/check-core.mjs'
import { appUpdateHeaders, BRIDGE_ANDROID_NATIVE, BRIDGE_UNIAPP_SHELL } from '../scripts/node/lib/runtime-env.mjs'

const LINES = []
let pass = 0
let fail = 0
function ok(cond, label, detail = '') {
  if (cond) { pass++; LINES.push(`[PASS ${pass}] ${label}${detail ? ' | ' + detail : ''}`) }
  else { fail++; LINES.push(`[FAIL ${fail}] ${label}${detail ? ' | ' + detail : ''}`) }
}
async function version(path, headers = {}) {
  const r = await get(path, BASE, headers)
  if (r.status !== 200) return { status: r.status, data: null }
  return { status: r.status, data: JSON.parse(r.buf.toString('utf8'))?.data || null }
}
function read(rel) {
  try { return readFileSync(resolve(rel), 'utf8') } catch { return '' }
}

LINES.push('运行环境判定：网页不弹 App 更新、仅原生 App 弹 —— 公网真接口与端侧门禁证据（脱敏，2026-12-31）')
LINES.push(`Base: ${BASE}`)
LINES.push('说明：仅记录 runtimeEnv / updateEligible / hasUpdate / forceUpdate，不输出任何环境凭证值。')
LINES.push('')

const versions = JSON.parse(readFileSync(resolve('backend/src/main/resources/app-versions.json'), 'utf8'))
const latestByKey = {}
for (const v of versions) if (!latestByKey[v.appKey] || v.versionCode > latestByKey[v.appKey].versionCode) latestByKey[v.appKey] = v

// 1) 网页环境：含伪装 UA，一律不弹更新，但保留下载页展示所需的版本元数据
for (const [appKey, expected] of Object.entries(CURRENT_APPS)) {
  const path = `/api/app-versions/${appKey}/latest?currentVersion=0.0.1&currentVersionCode=1`
  const web = await version(path)
  ok(web.status === 200 && web.data?.runtimeEnv === 'WEB' && web.data?.updateEligible === false
    && web.data?.updatePromptAllowed === false && web.data?.hasUpdate === false && web.data?.forceUpdate === false,
    `${appKey} 浏览器网页（极低版本参数）不弹更新、不提示下载`,
    `runtimeEnv=${web.data?.runtimeEnv} hasUpdate=${web.data?.hasUpdate} forceUpdate=${web.data?.forceUpdate}`)
  ok(web.data?.latestVersion === expected && /^[0-9a-f]{64}$/.test(web.data?.sha256 || '')
    && Array.isArray(web.data?.history) && web.data.history.length > 0,
    `${appKey} 网页仍可展示版本公告元数据（下载页同源）`, `latest=${web.data?.latestVersion}`)

  const spoofed = await version(path, {
    'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 ElderCareUniApp/1.0.0 ElderCareAndroidNative',
  })
  ok(spoofed.data?.runtimeEnv === 'WEB' && spoofed.data?.hasUpdate === false && spoofed.data?.forceUpdate === false,
    `${appKey} 网页伪装 Android/原生壳 UA 仍不弹更新`)

  const envOnly = await version(path, { 'X-Client-Env': 'APP' })
  ok(envOnly.data?.runtimeEnv === 'WEB' && envOnly.data?.hasUpdate === false,
    `${appKey} 仅声明 APP 环境头、缺平台/桥接/凭证 → WEB 不弹`)

  const badBridge = await version(path, { ...appUpdateHeaders(), 'X-Native-Bridge': 'WebBrowser' })
  ok(badBridge.data?.runtimeEnv === 'WEB' && badBridge.data?.hasUpdate === false,
    `${appKey} 非法桥接标识 → WEB 不弹`)

  const badPlatform = await version(path, { ...appUpdateHeaders(), 'X-Client-Platform': 'web' })
  ok(badPlatform.data?.runtimeEnv === 'WEB' && badPlatform.data?.hasUpdate === false,
    `${appKey} 非法平台标识 → WEB 不弹`)

  const badProof = await version(path, { ...appUpdateHeaders(), 'X-Native-Proof': 'invalid' })
  ok(badProof.data?.runtimeEnv === 'WEB' && badProof.data?.hasUpdate === false,
    `${appKey} 原生壳凭证不匹配 → WEB 不弹`)
}

// 2) 原生 App 环境：等于最新版不弹、低于最新版才弹、低于最低支持版强制弹、高于最新版不弹
for (const [appKey, expected] of Object.entries(CURRENT_APPS)) {
  const meta = latestByKey[appKey]
  const base = `/api/app-versions/${appKey}/latest`
  const hdr = appUpdateHeaders(BRIDGE_ANDROID_NATIVE)

  const exact = await version(`${base}?currentVersionCode=${meta.versionCode}&currentVersion=${meta.versionName}`, hdr)
  ok(exact.data?.runtimeEnv === 'APP' && exact.data?.updateEligible === true
    && exact.data?.hasUpdate === false && exact.data?.forceUpdate === false,
    `${appKey} 原生 App 等于最新版（code ${meta.versionCode}）不弹更新`,
    `runtimeEnv=${exact.data?.runtimeEnv} hasUpdate=${exact.data?.hasUpdate}`)

  const lower = Math.max(meta.minSupportedVersionCode, meta.versionCode - 1)
  const lowerRes = await version(`${base}?currentVersionCode=${lower}`, hdr)
  ok(lowerRes.data?.hasUpdate === true && lowerRes.data?.forceUpdate === false,
    `${appKey} 原生 App 低于最新版但高于最低支持版：弹更新、不强制`,
    `current=${lower} hasUpdate=${lowerRes.data?.hasUpdate} forceUpdate=${lowerRes.data?.forceUpdate}`)

  if (meta.minSupportedVersionCode > 1) {
    const belowMin = await version(`${base}?currentVersionCode=${meta.minSupportedVersionCode - 1}`, hdr)
    ok(belowMin.data?.hasUpdate === true && belowMin.data?.forceUpdate === true,
      `${appKey} 原生 App 低于最低支持版触发强制更新`,
      `current=${meta.minSupportedVersionCode - 1} forceUpdate=${belowMin.data?.forceUpdate}`)
  }

  const higher = await version(`${base}?currentVersionCode=${meta.versionCode + 100}`, hdr)
  ok(higher.data?.hasUpdate === false && higher.data?.forceUpdate === false,
    `${appKey} 原生 App 高于最新版不弹更新`)
  ok(meta.versionName === expected, `${appKey} 清单最新版本与校验内核同源`, `${expected}`)
}

// 3) uni-app 打包 App（安伴服务）壳桥接环境
const uniHdr = appUpdateHeaders(BRIDGE_UNIAPP_SHELL)
const serviceMeta = latestByKey.service
const uniEqual = await version(`/api/app-versions/service/latest?currentVersionCode=${serviceMeta.versionCode}`, uniHdr)
ok(uniEqual.data?.runtimeEnv === 'APP' && uniEqual.data?.updateEligible === true && uniEqual.data?.hasUpdate === false,
  'uni-app 打包 App 等于最新版不弹更新')
const uniLower = await version('/api/app-versions/service/latest?currentVersionCode=1', uniHdr)
ok(uniLower.data?.hasUpdate === true && uniLower.data?.forceUpdate === false,
  'uni-app 打包 App 低于最新版才弹更新')

// 4) 与版本比较修复合并：versionCode 数值比较、跨大版本不误报，仅在 APP 环境生效
const anbanLatest = (await version('/api/app-versions/anban/latest', appUpdateHeaders())).data.latestVersion
const seg = anbanLatest.split('.')
for (const v of [1, 2].map(d => `${seg[0]}.${seg[1]}.${Number(seg[2]) + d}`)) {
  const r = await version(`/api/app-versions/anban/latest?currentVersion=${v}`, appUpdateHeaders())
  ok(r.data?.hasUpdate === false, `APP 环境跨大版本数值比较 currentVersion=${v} 不误报更新`)
}
const badCode = await version('/api/app-versions/anban/latest?currentVersionCode=0', appUpdateHeaders())
ok(badCode.status === 400, 'APP 环境非法 currentVersionCode=0 → 400')

// 5) 端侧与全站静态门禁：网页无弹窗路径、App 有壳注入与凭证头
const h5AssetsDir = resolve('frontend-uniapp/dist/build/h5/assets')
const h5Assets = readdirSync(h5AssetsDir).filter(f => f.endsWith('.js'))
  .map(f => readFileSync(resolve(h5AssetsDir, f), 'utf8')).join('\n')
const h5AppVue = read('frontend-uniapp/src/App.vue')
const h5IndexVue = read('frontend-uniapp/src/pages/index/index.vue')
const runtimeEnvTs = read('frontend-uniapp/src/api/runtime-env.ts')
const appVersionTs = read('frontend-uniapp/src/api/app-version.ts')
ok(h5AppVue.includes('if (!detectAppRuntime()) return') && h5IndexVue.includes('v-if="appUpdateRuntime"'),
  'H5/uni-app 启动与手动检查更新均受运行环境守卫')
ok(runtimeEnvTs.includes('uniPlatform === \'app\'') && runtimeEnvTs.includes('__ELDERCARE_NATIVE_APP__')
  && runtimeEnvTs.includes('eldercareNativeBridge') && runtimeEnvTs.includes('ElderCareUniApp/'),
  '端侧多重校验：uni-app 平台 + 原生壳注入标识 + 桥接对象 + UA 弱信号')
ok(appVersionTs.includes('data.updateEligible === true && detectAppRuntime()'),
  '端侧双保险：仅 updateEligible=true 且原生环境才允许弹窗')
ok(h5Assets.includes('__ELDERCARE_NATIVE_APP__') && h5Assets.includes('updateEligible'),
  'H5 构建产物包含运行环境判定与后端 updateEligible 校验')
ok(read('frontend-uniapp/android-shell/app/src/main/java/com/eldercare/uniapp/MainActivity.kt')
    .includes('window.__ELDERCARE_NATIVE_APP__=true')
  && read('frontend-uniapp/android-shell/app/src/main/java/com/eldercare/uniapp/MainActivity.kt')
    .includes('"eldercareNativeBridge"'),
  'uni-app Android 原生壳注入标识与桥接对象')
for (const [label, path] of [
  ['安伴', 'android-robot/app/src/main/java/com/eldercare/robot/data/AppUpdateManager.kt'],
  ['安伴健康', 'android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/AppUpdateManager.kt'],
  ['安伴管家', 'android-admin/app/src/main/java/com/eldercare/admin/MainActivity.kt'],
]) {
  const txt = read(path)
  ok(txt.includes('X-Client-Env') && txt.includes('X-Native-Bridge') && txt.includes('X-Native-Proof'),
    `${label} 原生更新请求携带多重环境头`)
}
ok(read('android-robot/app/src/main/java/com/eldercare/robot/viewmodel/UpdateViewModel.kt')
    .includes('info.updateEligible && info.hasUpdate')
  && read('android-bp-simulator/app/src/main/java/com/eldercare/bpsimulator/MainActivity.kt')
    .includes('info.updateEligible && info.hasUpdate')
  && read('android-admin/app/src/main/java/com/eldercare/admin/MainActivity.kt')
    .includes('!eligible || !hasUpdate'),
  '三原生 App 弹窗前均校验 updateEligible')
for (const [label, path] of [
  ['官网', 'deploy/www/site/index.html'],
  ['下载页', 'deploy/download/index.html'],
  ['管理后台', 'robot-simulator/app.js'],
  ['IoT 面板', 'iot-simulator/panel.html'],
]) {
  const txt = read(path)
  ok(!/uni\.showModal|AppUpdateManager|updateEligible\s*&&\s*info\.hasUpdate/.test(txt),
    `${label} 浏览器网页环境无 App 更新弹窗逻辑`)
}

LINES.push('')
LINES.push(`结论：${pass} PASS / ${fail} FAIL`)
writeFileSync(resolve('docs/runtime-env-evidence-20261231.txt'), LINES.join('\n') + '\n', 'utf8')
console.log(LINES.join('\n'))
process.exit(fail === 0 ? 0 : 1)
