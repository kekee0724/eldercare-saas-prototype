#!/usr/bin/env node
/**
 * 共享校验内核（Node）。
 * 供 deploy/verify-final-release.mjs（发布总闸）与 scripts/node/*.mjs（辅助工具）共同复用，
 * 避免重复实现 HTTP、SHA-256、断言与演示登录逻辑。
 * 脱敏原则：绝不打印令牌、验证码、Cookie 或任何凭证。
 */
import { readFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { resolve } from 'node:path'

export const BASE = process.env.ELDERCARE_BASE || 'https://eldercare.0520888.xyz'
export const REPO = process.cwd()
export const CURRENT_APPS = { anban: '2.0.14', health: '1.1.6', service: '1.0.8', admin: '1.0.7' }
export const APK_FILES = [
  ['/download/anban-2.0.14.apk', '.runtime/apks/anban-2.0.14.apk', 'anban-2.0.14.apk'],
  ['/download/anban-2.0.13.apk', '.runtime/apks/anban-2.0.13.apk', 'anban-2.0.13.apk'],
  ['/download/anban-2.0.12.apk', '.runtime/apks/anban-2.0.12.apk', 'anban-2.0.12.apk'],
  ['/download/anban-2.0.11.apk', '.runtime/apks/anban-2.0.11.apk', 'anban-2.0.11.apk'],
  ['/download/anban-health-1.1.6.apk', '.runtime/apks/anban-health-1.1.6.apk', 'anban-health-1.1.6.apk'],
  ['/download/anban-service-1.0.8.apk', '.runtime/apks/anban-service-1.0.8.apk', 'anban-service-1.0.8.apk'],
  ['/download/anban-guanjia-1.0.7.apk', '.runtime/apks/anban-guanjia-1.0.7.apk', 'anban-guanjia-1.0.7.apk'],
  ['/download/anban-2.0.10.apk', '.runtime/apks/anban-2.0.10.apk', 'anban-2.0.10.apk'],
  ['/download/anban-health-1.1.5.apk', '.runtime/apks/anban-health-1.1.5.apk', 'anban-health-1.1.5.apk'],
  ['/download/anban-guanjia-1.0.6.apk', '.runtime/apks/anban-guanjia-1.0.6.apk', 'anban-guanjia-1.0.6.apk'],
  ['/download/anban-2.0.9.apk', '.runtime/apks/anban-2.0.9.apk', 'anban-2.0.9.apk'],
  ['/download/anban-health-1.1.4.apk', '.runtime/apks/anban-health-1.1.4.apk', 'anban-health-1.1.4.apk'],
  ['/download/anban-service-1.0.7.apk', '.runtime/apks/anban-service-1.0.7.apk', 'anban-service-1.0.7.apk'],
  ['/download/anban-guanjia-1.0.5.apk', '.runtime/apks/anban-guanjia-1.0.5.apk', 'anban-guanjia-1.0.5.apk'],
  ['/download/anban-guanjia-1.0.4.apk', '.runtime/apks/anban-guanjia-1.0.4.apk', 'anban-guanjia-1.0.4.apk'],
  ['/download/anban-2.0.8.apk', '.runtime/apks/anban-2.0.8.apk', 'anban-2.0.8.apk'],
  ['/download/anban-health-1.1.3.apk', '.runtime/apks/anban-health-1.1.3.apk', 'anban-health-1.1.3.apk'],
  ['/download/anban-service-1.0.6.apk', '.runtime/apks/anban-service-1.0.6.apk', 'anban-service-1.0.6.apk'],
  ['/download/anban-guanjia-1.0.3.apk', '.runtime/apks/anban-guanjia-1.0.3.apk', 'anban-guanjia-1.0.3.apk'],
  ['/download/anban-2.0.7.apk', '.runtime/apks/anban-2.0.7.apk', 'anban-2.0.7.apk'],
  ['/download/anban-health-1.1.2.apk', '.runtime/apks/anban-health-1.1.2.apk', 'anban-health-1.1.2.apk'],
  ['/download/anban-service-1.0.5.apk', '.runtime/apks/anban-service-1.0.5.apk', 'anban-service-1.0.5.apk'],
  ['/download/anban-guanjia-1.0.2.apk', '.runtime/apks/anban-guanjia-1.0.2.apk', 'anban-guanjia-1.0.2.apk'],
  ['/download/anban-2.0.6.apk', '.runtime/apks/anban-2.0.6.apk', 'anban-2.0.6.apk'],
  ['/download/anban-health-1.1.1.apk', '.runtime/apks/anban-health-1.1.1.apk', 'anban-health-1.1.1.apk'],
  ['/download/anban-guanjia-1.0.1.apk', '.runtime/apks/anban-guanjia-1.0.1.apk', 'anban-guanjia-1.0.1.apk'],
  ['/download/anban-2.0.5.apk', '.runtime/apks/anban-2.0.5.apk', 'anban-2.0.5.apk'],
  ['/download/anban-service-1.0.3.apk', '.runtime/apks/anban-service-1.0.3.apk', 'anban-service-1.0.3.apk'],
  ['/download/anban-2.0.4.apk', '.runtime/apks/anban-2.0.4.apk', 'anban-2.0.4.apk'],
  ['/download/anban-health-1.1.0.apk', '.runtime/apks/anban-health-1.1.0.apk', 'anban-health-1.1.0.apk'],
  ['/download/anban-guanjia-1.0.0.apk', '.runtime/apks/anban-guanjia-1.0.0.apk', 'anban-guanjia-1.0.0.apk'],
  ['/download/anban-2.0.3.apk', '.runtime/apks/anban-2.0.3.apk', 'anban-2.0.3.apk'],
  ['/download/anban-2.0.2.apk', '.runtime/apks/anban-2.0.2.apk', 'anban-2.0.2.apk'],
  ['/download/anban-2.0.1.apk', '.runtime/apks/anban-2.0.1.apk', 'anban-2.0.1.apk'],
  ['/download/anban-bp-simulator-1.0.0.apk', 'deploy/download/anban-bp-simulator-1.0.0.apk', 'anban-bp-simulator-1.0.0.apk'],
  ['/download/eldercare-uniapp-1.0.1.apk', '.runtime/apks/eldercare-uniapp-1.0.1.apk', 'eldercare-uniapp-1.0.1.apk'],
  ['/download/eldercare-uniapp-1.0.0.apk', '.runtime/apks/eldercare-uniapp-1.0.0.apk', 'eldercare-uniapp-1.0.0.apk']
]

export const sha = buf => createHash('sha256').update(buf).digest('hex')
export const local = p => readFileSync(resolve(REPO, p))

export function createChecker() {
  const lines = []
  let passed = 0
  function ok(cond, label, detail = '') {
    if (!cond) {
      console.error('FAIL:', label, detail)
      process.exitCode = 1
      throw new Error(label)
    }
    passed++
    const line = `[PASS ${String(passed).padStart(2, '0')}] ${label}${detail ? ' | ' + detail : ''}`
    lines.push(line)
    console.log(line)
  }
  return { ok, lines, get passed() { return passed } }
}

export async function get(path, base = BASE, headers = {}) {
  let lastErr
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const res = await fetch(base + path, { redirect: 'manual', headers, signal: AbortSignal.timeout(30000) })
      return { status: res.status, headers: res.headers, buf: Buffer.from(await res.arrayBuffer()) }
    } catch (err) {
      lastErr = err
      if (attempt < 2) await new Promise(r => setTimeout(r, 400 * (attempt + 1)))
    }
  }
  throw lastErr
}

export function postJson(path, body, token, base = BASE) {
  return fetch(base + path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(30000),
  })
}

export function fetchJson(path, token, base = BASE) {
  return fetch(base + path, {
    headers: token ? { Authorization: 'Bearer ' + token } : {},
    signal: AbortSignal.timeout(30000),
  })
}

/** 大文件下载校验：用 curl 落临时文件，避免把整包读进内存；由调用方负责清理 tmpDir。 */
export function curlGet(path, outName, tmpDir, base = BASE) {
  const out = resolve(tmpDir, outName)
  const hdr = resolve(tmpDir, outName + '.hdr')
  execFileSync('curl', ['-fsSL', '--connect-timeout', '30', '--max-time', '600', '--retry', '1', '-o', out, '-D', hdr, base + path], { stdio: 'pipe' })
  const headerText = readFileSync(hdr, 'utf8')
  const codes = [...headerText.matchAll(/HTTP\/\S+\s+(\d+)/g)].map(m => Number(m[1]))
  const status = codes.length ? codes[codes.length - 1] : 0
  const disposition = (headerText.match(/content-disposition:\s*([^\r\n]+)/i) || [])[1] || '-'
  return { status, buf: readFileSync(out), disposition }
}

/** 统一登录顺序真接口助手：手机号发码 → 验证码验证 → 带凭证查询机构，不打印令牌/验证码。 */
export async function verifiedPhoneBinding(phone, lat, lng, base = BASE) {
  const send = async () => {
    const r = await postJson('/api/auth/sms-code', { phone }, null, base)
    const j = await r.json()
    return { status: r.status, code: j?.data?.demoCode }
  }
  let sms = await send()
  if (sms.status === 429) {
    await new Promise(r => setTimeout(r, 1500))
    sms = await send()
  }
  if (sms.status !== 200 || !sms.code) throw new Error('手机号发码失败: ' + sms.status)
  const geo = lat != null && lng != null ? `?lat=${lat}&lng=${lng}` : ''
  const vRes = await postJson('/api/auth/phone-verify' + geo, { phone, code: sms.code }, null, base)
  const vJ = await vRes.json()
  const token = vJ?.data?.phoneVerifyToken
  if (vRes.status !== 200 || !token) throw new Error('手机号验证失败: ' + vRes.status)
  const q = `?phone=${encodeURIComponent(phone)}${lat != null && lng != null ? `&lat=${lat}&lng=${lng}` : ''}`
  const r = await fetch(base + '/api/public/phone-binding' + q, {
    headers: { 'X-Phone-Verify-Token': token }, signal: AbortSignal.timeout(30000)
  })
  const j = await r.json()
  if (r.status !== 200 || j?.code !== 0) throw new Error('已验证机构查询失败: ' + r.status)
  return { verifyToken: token, data: j.data }
}

/** 演示身份：仅用于辅助校验读取真实接口，令牌仅存内存、不打印。
 *  使用设备演示身份而非验证码登录，避免辅助工具频繁重跑触发主系统 60 秒 3 次发码限流；
 *  手机号预绑定与发码链路由 deploy/verify-final-release.mjs 全量覆盖。 */
export async function demoLogin() {
  const staffRes = await postJson('/api/auth/demo-login', {})
  const staffJ = await staffRes.json()
  if (staffRes.status !== 200 || !staffJ?.data?.accessToken) throw new Error('设备上报演示身份获取失败')
  return { token: staffJ.data.accessToken, staffToken: staffJ.data.accessToken }
}
