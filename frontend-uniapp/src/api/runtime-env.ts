/** 原生 App / uni-app 打包 App 与浏览器网页的运行环境多重校验。 */
export const NATIVE_SHELL_PROOF = 'eldercare-native-shell-proof-20261231'
export const BRIDGE_ANDROID_NATIVE = 'ElderCareAndroidNative'
export const BRIDGE_UNIAPP_SHELL = 'ElderCareUniAppShell'

interface NativeWindow {
  __ELDERCARE_NATIVE_APP__?: boolean
  __ELDERCARE_NATIVE_BRIDGE__?: string
  eldercareNativeBridge?: Record<string, unknown>
}

function systemInfo(): any {
  try {
    return typeof uni !== 'undefined' ? uni.getSystemInfoSync() : null
  } catch {
    return null
  }
}

/**
 * 判定是否原生 App 环境：
 * 1) uni-app 运行平台为 app 且 plus.runtime 存在；
 * 2) 原生壳注入标识 + 桥接对象 + 原生壳 UA 弱信号同时成立。
 * 仅 UA 伪装（浏览器网页）一律判定为 WEB，不弹 App 更新、不提示下载新版。
 */
export function detectAppRuntime(): boolean {
  try {
    const sys = systemInfo()
    const plus = (globalThis as any).plus
    if (sys?.uniPlatform === 'app' && plus?.runtime) return true
    const w = globalThis as unknown as NativeWindow
    const ua = typeof navigator !== 'undefined' ? String(navigator.userAgent || '') : ''
    const injected = w.__ELDERCARE_NATIVE_APP__ === true
    const bridge = w.__ELDERCARE_NATIVE_BRIDGE__ === BRIDGE_UNIAPP_SHELL && !!w.eldercareNativeBridge
    const uaHint = ua.includes('ElderCareUniApp/')
    return injected && bridge && uaHint
  } catch {
    return false
  }
}

/** 仅原生 App / uni-app 打包 App 携带环境头；网页返回空对象，后端据此拒绝更新判定。 */
export function appUpdateHeaders(): Record<string, string> {
  if (!detectAppRuntime()) return {}
  const sys = systemInfo()
  const plus = (globalThis as any).plus
  const isPlusApp = sys?.uniPlatform === 'app' && !!plus?.runtime
  return {
    'X-Client-Env': 'APP',
    'X-Client-Platform': 'android',
    'X-Native-Bridge': isPlusApp ? BRIDGE_ANDROID_NATIVE : BRIDGE_UNIAPP_SHELL,
    'X-Native-Proof': NATIVE_SHELL_PROOF,
  }
}
