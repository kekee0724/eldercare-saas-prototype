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
        '.eldercare-native-bar{pointer-events:auto}'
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
})()
