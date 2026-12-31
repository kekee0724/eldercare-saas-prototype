/**
 * 自动日夜模式（2026-12-31）：默认跟随系统，可手动浅色/深色/跟随系统并记住。
 * - 浏览器网页：prefers-color-scheme + data-ec-theme 同步
 * - uni-app App：uni.getSystemInfoSync().theme + onThemeChange + setNavigationBarColor
 * - 原生壳注入的 window.__ELDERCARE_THEME__ 优先（与状态栏颜色同源）
 */
export type ThemeMode = 'system' | 'light' | 'dark'
const STORAGE_KEY = 'eldercare_theme_mode'

function browserDark(): boolean {
  try {
    return typeof window !== 'undefined' && typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-color-scheme: dark)').matches
  } catch { return false }
}

function systemDark(): boolean {
  try {
    const injected = (globalThis as unknown as { __ELDERCARE_THEME__?: string }).__ELDERCARE_THEME__
    if (injected === 'dark' || injected === 'light') return injected === 'dark'
    const info = uni.getSystemInfoSync() as unknown as { theme?: string }
    if (info?.theme === 'dark' || info?.theme === 'light') return info.theme === 'dark'
  } catch { /* 非 App 环境忽略 */ }
  return browserDark()
}

export function getThemeMode(): ThemeMode {
  try {
    const v = uni.getStorageSync(STORAGE_KEY)
    if (v === 'light' || v === 'dark' || v === 'system') return v
  } catch { /* 忽略存储不可用 */ }
  return 'system'
}

export function isDarkTheme(): boolean {
  const mode = getThemeMode()
  if (mode === 'light') return false
  if (mode === 'dark') return true
  return systemDark()
}

export function applyTheme(): boolean {
  const dark = isDarkTheme()
  try {
    if (typeof document !== 'undefined') {
      document.documentElement.setAttribute('data-ec-theme', dark ? 'dark' : 'light')
      const meta = document.querySelector('meta[name="theme-color"]')
      if (meta) meta.setAttribute('content', dark ? '#0B2E2C' : '#0F766E')
    }
  } catch { /* 忽略 */ }
  try {
    uni.setNavigationBarColor({ frontColor: dark ? '#FFFFFF' : '#000000', backgroundColor: dark ? '#0B2E2C' : '#0F766E' })
    uni.setTabBarStyle && uni.setTabBarStyle({ backgroundColor: dark ? '#172A28' : '#FFFFFF', color: dark ? '#A9C6C1' : '#5A706E' })
  } catch { /* 非 App 环境忽略 */ }
  return dark
}

export function setThemeMode(mode: ThemeMode): boolean {
  try { uni.setStorageSync(STORAGE_KEY, mode) } catch { /* 忽略 */ }
  return applyTheme()
}

export function initTheme(): void {
  applyTheme()
  try {
    // #ifdef APP-PLUS
    uni.onThemeChange?.(() => applyTheme())
    // #endif
    // #ifdef H5
    if (typeof window !== 'undefined' && window.matchMedia) {
      window.matchMedia('(prefers-color-scheme: dark)').addEventListener?.('change', () => {
        if (getThemeMode() === 'system') applyTheme()
      })
    }
    // #endif
  } catch { /* 忽略 */ }
}
