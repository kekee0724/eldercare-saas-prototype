import { rawRequest } from './http'

export interface AppVersion {
  appKey: string
  latestVersion: string
  versionCode: number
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

export const CURRENT_APP_VERSION = '1.0.2'
const APP_KEY = 'service'
const LATER_KEY = 'anban_service_update_later'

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

export async function fetchLatestVersion(currentVersion = CURRENT_APP_VERSION): Promise<AppVersion | null> {
  try {
    const res = await rawRequest<AppVersion>(`/app-versions/${APP_KEY}/latest?currentVersion=${currentVersion}`)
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
