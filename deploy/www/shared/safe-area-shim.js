/*
 * 安伴管家 / 网页端统一安全区适配 shim（2026-12-31）
 * - viewport-fit=cover + env(safe-area-inset-*)
 * - 原生壳注入的 __ELDERCARE_SAFE_AREA_NATIVE__ 与 CSS env 取较大值，兼容刘海/竖横屏/手势条
 * - 后台页 html/body 顶底留白，固定顶栏/侧边菜单避开状态栏，cdk-overlay/mask 不拦截菜单点击
 * - 只做布局与命中区域修正，不读取 Cookie/凭证存储，不输出任何令牌
 */
(function () {
  if (typeof window === 'undefined' || typeof document === 'undefined') return
  if (window.__ELDERCARE_SAFE_AREA_READY__) return

  var mode = window.__ELDERCARE_SAFE_AREA_MODE__ || 'auto'
  var native = window.__ELDERCARE_SAFE_AREA_NATIVE__ || {}
  var num = function (v, fallback) {
    var n = Number(v)
    return isFinite(n) && n >= 0 ? n : fallback
  }
  var insets = {
    top: num(native.top, 0),
    bottom: num(native.bottom, 0),
    left: num(native.left, 0),
    right: num(native.right, 0)
  }

  var vp = document.querySelector('meta[name="viewport"]')
  if (vp) {
    if (vp.content.indexOf('viewport-fit=') < 0) vp.content = vp.content + ', viewport-fit=cover'
  } else {
    vp = document.createElement('meta')
    vp.name = 'viewport'
    vp.content = 'width=device-width, initial-scale=1, viewport-fit=cover'
    document.head.appendChild(vp)
  }

  function apply() {
    var root = document.documentElement
    var px = function (v) { return v + 'px' }
    root.style.setProperty('--ec-native-safe-top', px(insets.top))
    root.style.setProperty('--ec-native-safe-bottom', px(insets.bottom))
    root.style.setProperty('--ec-native-safe-left', px(insets.left))
    root.style.setProperty('--ec-native-safe-right', px(insets.right))
    root.style.setProperty('--ec-safe-top', 'max(env(safe-area-inset-top, 0px), ' + px(insets.top) + ')')
    root.style.setProperty('--ec-safe-bottom', 'max(env(safe-area-inset-bottom, 0px), ' + px(insets.bottom) + ')')
    root.style.setProperty('--ec-safe-left', 'max(env(safe-area-inset-left, 0px), ' + px(insets.left) + ')')
    root.style.setProperty('--ec-safe-right', 'max(env(safe-area-inset-right, 0px), ' + px(insets.right) + ')')
    window.__ELDERCARE_SAFE_AREA__ = {
      top: insets.top, bottom: insets.bottom, left: insets.left, right: insets.right,
      mode: mode, viewportFit: 'cover', ready: true
    }
    window.__ELDERCARE_SAFE_AREA_READY__ = true

    /* 后台网页 prefers-color-scheme 同步：与原生状态栏/顶栏同色，无白条/黑条断层 */
    if (isAdmin) {
      var injected = window.__ELDERCARE_THEME__
      var dark = injected === 'dark' || (!injected && typeof matchMedia === 'function' &&
        matchMedia('(prefers-color-scheme: dark)').matches)
      root.setAttribute('data-ec-theme', dark ? 'dark' : 'light')
      document.querySelectorAll('meta[name="theme-color"]').forEach(function (m) {
        if (!m.media || m.media.indexOf('dark') >= 0) m.setAttribute('content', dark ? '#0B2E2C' : '#0F766E')
        else m.setAttribute('content', dark ? '#0B2E2C' : '#0F766E')
      })
    }
  }

  var styleId = 'eldercare-safe-area-shim'
  var style = document.getElementById(styleId)
  if (!style) {
    style = document.createElement('style')
    style.id = styleId
    document.head.appendChild(style)
  }
  var isAdmin = mode === 'admin' || location.pathname.indexOf('/admin/') === 0
  style.textContent = isAdmin
    ? [
        /* 整个后台文档下移状态栏/刘海高度，底部避开手势条，左右避开刘海 */
        'html{box-sizing:border-box;padding-top:var(--ec-safe-top)!important;padding-bottom:var(--ec-safe-bottom)!important;padding-left:var(--ec-safe-left)!important;padding-right:var(--ec-safe-right)!important}',
        'body{box-sizing:border-box;min-height:100%;overflow-x:hidden}',
        /* 固定顶栏与侧边菜单：位于安全区内容层，z-index 高于普通内容，pointer-events 明确可点 */
        'header,[class*="topbar"],[class*="header-bar"],.ant-layout-header,.lp-side-nav{position:relative;z-index:30;pointer-events:auto}',
        'nav,.lp-side-nav,.lp-side-nav-actions,.ant-layout-sider,.ant-menu,[role="menu"],[role="navigation"],[class*="sider"],[class*="sidebar"]{z-index:40;pointer-events:auto}',
        '.lp-nav-btn,.lp-side-nav-actions a,.ant-menu-item,.ant-dropdown-trigger,[role="menuitem"]{pointer-events:auto;min-height:44px;min-width:44px;touch-action:manipulation}',
        /* CDK 遮罩容器本身不拦截点击；只有实际弹层才接收点击 */
        '.cdk-overlay-container,.ant-modal-root,.ant-drawer-root{pointer-events:none!important;padding-top:var(--ec-safe-top);padding-bottom:var(--ec-safe-bottom)}',
        '.cdk-overlay-container>*,.ant-modal-wrap,.ant-drawer{pointer-events:auto}',
        '.preloader-hidden,.preloader-hidden *{pointer-events:none!important;visibility:hidden!important}',
        /* 原生壳底部操作栏之上不出现重复遮罩 */
        '.eldercare-native-bar{pointer-events:auto}',
        /* 后台网页跟随系统深色：顶栏/侧栏/表单/卡片深色可读，图标与文字高对比 */
        'html[data-ec-theme="dark"] body,html[data-ec-theme="dark"] .lp-page,html[data-ec-theme="dark"] .lp-side,html[data-ec-theme="dark"] .lp-side-nav{background:#0E1A19!important;color:#E6F4F1!important}',
        'html[data-ec-theme="dark"] .lp-side-nav-actions,html[data-ec-theme="dark"] .lp-nav-btn,html[data-ec-theme="dark"] input,html[data-ec-theme="dark"] .ant-input,html[data-ec-theme="dark"] .ant-input-affix-wrapper{background:#172A28!important;color:#E6F4F1!important;border-color:#2F4B47!important}',
        'html[data-ec-theme="dark"] .lp-side-brand-name,html[data-ec-theme="dark"] h1,html[data-ec-theme="dark"] p,html[data-ec-theme="dark"] label{color:#E6F4F1!important}',
        'html[data-ec-theme="dark"] .ant-btn-primary{background:#2DD4BF!important;color:#0B2E2C!important;border-color:#2DD4BF!important}'
      ].join('\n')
    : [
        'html{box-sizing:border-box;padding-top:var(--ec-safe-top);padding-bottom:var(--ec-safe-bottom);padding-left:var(--ec-safe-left);padding-right:var(--ec-safe-right)}',
        '.ec-safe-header{padding-top:var(--ec-safe-top);padding-left:var(--ec-safe-left);padding-right:var(--ec-safe-right)}',
        '.ec-safe-footer{padding-bottom:var(--ec-safe-bottom)}'
      ].join('\n')

  apply()

  /* 原生壳在窗口 insets 变化时更新数值并重新应用，横竖屏切换即时生效 */
  window.__ELDERCARE_UPDATE_SAFE_AREA__ = function (next) {
    if (!next || typeof next !== 'object') return false
    insets.top = num(next.top, insets.top)
    insets.bottom = num(next.bottom, insets.bottom)
    insets.left = num(next.left, insets.left)
    insets.right = num(next.right, insets.right)
    apply()
    return true
  }

  if (isAdmin && typeof matchMedia === 'function') {
    matchMedia('(prefers-color-scheme: dark)').addEventListener?.('change', apply)
  }
})()
