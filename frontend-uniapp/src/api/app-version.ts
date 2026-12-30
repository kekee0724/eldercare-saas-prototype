import { rawRequest } from './http'

export interface AppVersion {
  appKey: string
  latestVersion: string
  versionCode: number
  minSupportedVersionCode: number
  releaseDate: string
  forceUpdate: boolean
  minSupportedVersion: string
  downloadUrl: string
  sha256: string
  fileSize: number
  changelog: string
  hasUpdate?: boolean
  history?: AppVersion[]
}

export const CURRENT_APP_VERSION = '1.0.6'
export const CURRENT_APP_VERSION_CODE = 7
const APP_KEY = 'service'
const LATER_KEY = 'anban_service_update_later'

/** 原生壳优先读取真实安装版本码，H5 使用与 manifest 同源的当前版本常量。 */
function installedVersion(): { version: string; code: number } {
  const plus = (globalThis as any).plus
  if (plus?.runtime?.version) {
    return {
      version: String(plus.runtime.version),
      code: Number(plus.runtime.versionCode || CURRENT_APP_VERSION_CODE),
    }
  }
  return { version: CURRENT_APP_VERSION, code: CURRENT_APP_VERSION_CODE }
}

export function shouldPromptUpdate(): boolean {
  try {
    const last = Number(uni.getStorageSync(LATER_KEY) || 0)
    return Date.now() - last >= 24 * 60 * 60 * 1000
  } catch {
    return true
  }
}

export function rememberUpdateLater(): void {
  try { uni.setStorageSync(LATER_KEY, Date.now()) } catch { /* 忽略存储不可用 */ }
}

export async function fetchLatestVersion(currentVersion?: string, currentVersionCode?: number): Promise<AppVersion | null> {
  const installed = installedVersion()
  const ver = currentVersion ?? installed.version
  const code = currentVersionCode ?? installed.code
  try {
    const res = await rawRequest<AppVersion>(
      `/app-versions/${APP_KEY}/latest?currentVersion=${ver}&currentVersionCode=${code}`)
    return res.statusCode === 200 && res.body.code === 0 ? res.body.data : null
  } catch {
    return null // 离线静默
  }
}

export async function fetchVersionHistory(): Promise<AppVersion[]> {
  try {
    const res = await rawRequest<AppVersion[]>(`/app-versions/${APP_KEY}/history`)
    return res.statusCode === 200 && res.body.code === 0 ? res.body.data : []
  } catch {
    return []
  }
}
