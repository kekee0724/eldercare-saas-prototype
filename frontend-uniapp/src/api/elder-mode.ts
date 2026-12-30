import { reactive } from 'vue'

const STORAGE_KEY = 'eldercare:elderMode'

export const elderMode = reactive({ enabled: false })

export function initElderMode() {
  try {
    elderMode.enabled = uni.getStorageSync(STORAGE_KEY) === true
  } catch (e) {
    elderMode.enabled = false
  }
  applyElderRootClass()
}

export function toggleElderMode() {
  elderMode.enabled = !elderMode.enabled
  try {
    uni.setStorageSync(STORAGE_KEY, elderMode.enabled)
  } catch (e) {
    // 忽略存储异常
  }
  applyElderRootClass()
  uni.showToast({ icon: 'none', title: elderMode.enabled ? '已开启大字适老模式' : '已关闭大字适老模式' })
}

function applyElderRootClass() {
  // #ifdef H5
  if (typeof document !== 'undefined' && document.documentElement) {
    document.documentElement.classList.toggle('elder-mode', elderMode.enabled)
  }
  // #endif
}
