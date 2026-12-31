/** 运行环境判定协议头生成（仅用于原生 App / uni-app 打包 App 与真接口验收脚本，不打印凭证值）。 */
export const NATIVE_SHELL_PROOF = 'eldercare-native-shell-proof-20261231'
export const BRIDGE_ANDROID_NATIVE = 'ElderCareAndroidNative'
export const BRIDGE_UNIAPP_SHELL = 'ElderCareUniAppShell'

export function appUpdateHeaders(bridge = BRIDGE_ANDROID_NATIVE) {
  return {
    'X-Client-Env': 'APP',
    'X-Client-Platform': 'android',
    'X-Native-Bridge': bridge,
    'X-Native-Proof': NATIVE_SHELL_PROOF,
  }
}
