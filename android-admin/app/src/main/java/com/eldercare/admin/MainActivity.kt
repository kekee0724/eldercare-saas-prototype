package com.eldercare.admin

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.activity.ComponentActivity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 安伴管家 Android 壳：先浏览公开官网，点击「后台管理」提示登录并直达 /admin/。
 * - 启动进入公开浏览主页，未登录不展示个人数据；
 * - 仅 eldercare 域内导航，外链交系统浏览器；
 * - JS / DOM / Cookie 持久化，文件上传与下载处理；
 * - 进度条、启动页、人话失败页与「重新加载」；
 * - 启动更新检查（稍后再说 24h 不重复、强制更新、离线静默）与关于页手动检查/版本记录；
 * - 不硬编码任何账号、密码或令牌。
 */
class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashView: View
    private lateinit var errorView: View
    private lateinit var safeTopBar: View
    private lateinit var browseBar: View
    private var safeTop = 0
    private var safeBottom = 0
    private var safeLeft = 0
    private var safeRight = 0
    private lateinit var btnBrowse: Button
    private lateinit var btnAdmin: Button
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()

    private val filePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        fileChooserCallback?.onReceiveValue(if (uri == null) emptyArray() else arrayOf(uri))
        fileChooserCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        splashView = findViewById(R.id.splashView)
        errorView = findViewById(R.id.errorView)
        safeTopBar = findViewById(R.id.safeTopBar)
        browseBar = findViewById(R.id.browseBar)
        btnBrowse = findViewById(R.id.btnBrowse)
        btnAdmin = findViewById(R.id.btnAdmin)
        applyEdgeToEdgeInsets()
        ThemeManager.applySystemUi(this)
        applyThemeChrome()
        btnBrowse.setOnClickListener {
            errorView.visibility = View.GONE
            webView.loadUrl(BASE_URL)
        }
        btnAdmin.setOnClickListener { requestAdminLogin() }
        findViewById<Button>(R.id.retryButton).setOnClickListener {
            errorView.visibility = View.GONE
            splashView.visibility = View.VISIBLE
            webView.reload()
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = "$userAgentString AnbanManager/1.0.0"
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (isInternal(url)) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                errorView.visibility = View.GONE
                progressBar.visibility = View.VISIBLE
                progressBar.progress = 0
            }

            override fun onPageFinished(view: WebView, url: String?) {
                splashView.visibility = View.GONE
                progressBar.visibility = View.GONE
                CookieManager.getInstance().flush()
                injectSafeAreaShim(view)
                val inAdmin = url.orEmpty().contains("/admin/")
                browseBar.visibility = View.VISIBLE
                btnAdmin.text = if (inAdmin) "后台管理 · 已进入" else "后台管理 · 需登录"
                btnBrowse.text = if (inAdmin) "返回公开浏览" else "公开浏览"
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!request.isForMainFrame) return
                showError()
            }

            override fun onReceivedHttpError(
                view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse
            ) {
                if (request.isForMainFrame && errorResponse.statusCode >= 500) showError()
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progressBar.progress = newProgress
                if (newProgress >= 80) splashView.visibility = View.GONE
                if (newProgress >= 100) progressBar.visibility = View.GONE
            }

            override fun onShowFileChooser(
                view: WebView, filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                filePicker.launch(fileChooserParams.acceptTypes.firstOrNull() ?: "*/*")
                return true
            }
        }
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            val filename = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(filename)
                .setMimeType(mimeType)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                .addRequestHeader("User-Agent", userAgent)
            runCatching { getSystemService(DownloadManager::class.java).enqueue(req) }
        }

        webView.loadUrl(BASE_URL)
        checkUpdateOnStartup()
    }

    /**
     * 安全区适配：WebView 边缘到边缘铺满，原生状态栏/刘海/手势条由 insets 实测预留。
     * - 顶部安全区由 safeTopBar 绘制与主题一致的状态栏底色，网页内容通过 shim 下移；
     * - 底部操作栏避开手势条，网页内容通过 shim 避开底部操作栏 + 手势条；
     * - 横竖屏与刘海屏旋转时 insets 回调实时更新并重新注入 shim。
     */
    private fun applyEdgeToEdgeInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.setOnApplyWindowInsetsListener { _, insets ->
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cutout = insets.displayCutout
                RawInsets(
                    insets.getInsets(WindowInsets.Type.statusBars()).top,
                    insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
                    cutout?.safeInsetLeft ?: 0,
                    cutout?.safeInsetRight ?: 0,
                    cutout?.safeInsetTop ?: 0
                )
            } else {
                @Suppress("DEPRECATION")
                val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) insets.displayCutout else null
                @Suppress("DEPRECATION")
                RawInsets(
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetBottom,
                    cutout?.safeInsetLeft ?: 0,
                    cutout?.safeInsetRight ?: 0,
                    cutout?.safeInsetTop ?: 0
                )
            }
            safeTop = maxOf(raw.status, raw.cutoutTop)
            safeLeft = raw.left
            safeRight = raw.right
            val basePad = (10 * resources.displayMetrics.density).toInt()
            safeBottom = raw.nav + basePad * 2 + (52 * resources.displayMetrics.density).toInt()
            safeTopBar.visibility = View.VISIBLE
            safeTopBar.layoutParams = safeTopBar.layoutParams.apply { height = safeTop }
            browseBar.setPadding(safeLeft, basePad, safeRight, raw.nav + basePad)
            (progressBar.layoutParams as FrameLayout.LayoutParams).topMargin = safeTop
            injectSafeAreaShim(webView)
            insets
        }
    }

    private fun safeAreaScript(): String {
        val shim = runCatching {
            assets.open("safe-area-shim.js").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        return "window.__ELDERCARE_SAFE_AREA_MODE__='admin';" +
            "window.__ELDERCARE_THEME__='" + (if (ThemeManager.isDark(this)) "dark" else "light") + "';" +
            "document.documentElement.setAttribute('data-ec-theme', window.__ELDERCARE_THEME__);" +
            "window.__ELDERCARE_SAFE_AREA_NATIVE__={" +
            "top:$safeTop,bottom:$safeBottom,left:$safeLeft,right:$safeRight};" +
            shim
    }

    private fun injectSafeAreaShim(view: WebView) {
        if (!::webView.isInitialized) return
        runCatching { view.evaluateJavascript(safeAreaScript(), null) }
    }

    /** 关键功能「后台管理」点击时先提示登录，确认后直达管理后台登录页，不丢当前上下文。 */
    private fun requestAdminLogin() {
        val current = webView.url.orEmpty()
        if (current.contains("/admin/")) {
            webView.loadUrl(ADMIN_URL)
            return
        }
        AlertDialog.Builder(this)
            .setTitle("登录后进入后台管理")
            .setMessage("未登录时仅展示公开介绍与服务内容。登录顺序统一为先输入手机号与验证码完成身份验证，再选择机构；完成后将直达管理后台，当前浏览位置不会丢失。")
            .setPositiveButton("去登录") { _, _ ->
                errorView.visibility = View.GONE
                webView.loadUrl(ADMIN_URL)
            }
            .setNegativeButton("继续浏览", null)
            .show()
    }

    private fun showError() {
        splashView.visibility = View.GONE
        progressBar.visibility = View.GONE
        errorView.visibility = View.VISIBLE
    }

    private fun isInternal(url: String): Boolean =
        runCatching { Uri.parse(url).host?.equals(HOST, ignoreCase = true) == true }.getOrDefault(false)

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.menu_check_update -> { checkUpdate(manual = true); true }
        R.id.menu_history -> { showHistory(); true }
        R.id.menu_about -> { showAbout(); true }
        R.id.menu_theme -> {
            ThemeManager.showChooser(this) { applyThemeChrome(); injectSafeAreaShim(webView) }
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /** 顶部安全区底色与系统状态栏同色，深色/浅色主题切换无白条/黑条断层。 */
    private fun applyThemeChrome() {
        val dark = ThemeManager.isDark(this)
        safeTopBar.setBackgroundColor(if (dark) 0xFF0B2E2C.toInt() else 0xFF115E59.toInt())
        browseBar.setBackgroundColor(if (dark) 0xFF172A28.toInt() else 0xFFFFFFFF.toInt())
        findViewById<FrameLayout>(R.id.rootContainer)
            .setBackgroundColor(if (dark) 0xFF0E1A19.toInt() else 0xFFF0FDFA.toInt())
    }

    override fun onBackPressed() {
        if (errorView.visibility == View.VISIBLE) {
            errorView.visibility = View.GONE
            webView.reload()
        } else if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { CookieManager.getInstance().flush() }
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applySystemUi(this)
        applyThemeChrome()
        injectSafeAreaShim(webView)
        webView.onResume()
    }

    override fun onDestroy() {
        fileChooserCallback?.onReceiveValue(null)
        webView.destroy()
        super.onDestroy()
    }

    // ---------- 版本更新（与后端 /api/app-versions/admin 同数据源） ----------

    private fun prefs() = getSharedPreferences("anban_admin_update", Context.MODE_PRIVATE)

    private fun checkUpdateOnStartup() {
        // 始终读取版本公告再决定是否提示：强制更新（低于最低支持版）不受 24h「稍后再说」抑制
        Thread { fetchLatest(manual = false) }.start()
    }

    private fun checkUpdate(manual: Boolean) {
        Thread { fetchLatest(manual = true) }.start()
    }

    private fun fetchLatest(manual: Boolean) {
        val req = Request.Builder()
            .url("$ORIGIN/api/app-versions/admin/latest?currentVersion=$currentVersion&currentVersionCode=$currentVersionCode")
            .get()
            .header("X-Client-Env", "APP")
            .header("X-Client-Platform", "android")
            .header("X-Native-Bridge", "ElderCareAndroidNative")
            .header("X-Native-Proof", NATIVE_SHELL_PROOF)
            .build()
        val json = runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty()).optJSONObject("data")
            }
        }.getOrNull()
        runOnUiThread {
            if (json == null) {
                if (manual) friendlyDialog(getString(R.string.error_title), getString(R.string.error_body))
                return@runOnUiThread // 离线静默，不打扰
            }
            val eligible = json.optBoolean("updateEligible")
            val hasUpdate = json.optBoolean("hasUpdate")
            val force = json.optBoolean("forceUpdate")
            val version = json.optString("latestVersion")
            val changelog = json.optString("changelog")
            val url = json.optString("downloadUrl")
            val last = prefs().getLong("later_dismiss_ms", 0L)
            val within24h = System.currentTimeMillis() - last < 24L * 60 * 60 * 1000
            if (!eligible || !hasUpdate || (!manual && !force && within24h)) {
                if (manual && !hasUpdate) friendlyDialog(getString(R.string.no_update), getString(R.string.no_update_body))
                return@runOnUiThread
            }
            val builder = AlertDialog.Builder(this)
                .setTitle(getString(R.string.update_title))
                .setMessage("新版本 $version\n\n$changelog")
                .setPositiveButton(getString(R.string.update_now)) { _, _ -> openDownload(url) }
            if (!force) {
                builder.setNegativeButton(getString(R.string.update_later)) { _, _ ->
                    prefs().edit().putLong("later_dismiss_ms", System.currentTimeMillis()).apply()
                }
            }
            builder.setCancelable(false).show()
        }
    }

    private fun showAbout() {
        friendlyDialog(getString(R.string.about_title),
            "安伴管家 $currentVersion\n" +
                "智慧养老服务站管理平台 Android 客户端。\n" +
                "登录与业务数据均由服务端验证，本应用不保存账号密码。")
    }

    private fun showHistory() {
        Thread {
            val req = Request.Builder().url("$ORIGIN/api/app-versions/admin/history").get().build()
            val items = runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList<String>()
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        "${o.optString("latestVersion")} · ${o.optString("releaseDate")}\n${o.optString("changelog")}"
                    }
                }
            }.getOrDefault(emptyList())
            runOnUiThread {
                if (items.isEmpty()) friendlyDialog(getString(R.string.error_title), getString(R.string.error_body))
                else AlertDialog.Builder(this)
                    .setTitle(getString(R.string.version_history))
                    .setItems(items.toTypedArray()) { _, _ -> }
                    .setPositiveButton(getString(R.string.close), null).show()
            }
        }.start()
    }

    private fun openDownload(url: String) {
        val full = if (url.startsWith("http")) url else ORIGIN + url
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full))) }
    }

    private fun friendlyDialog(title: String, body: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(body)
            .setPositiveButton(getString(R.string.close), null).show()
    }

    private val currentVersion: String
        get() = runCatching { packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.6" }
            .getOrDefault("1.0.6")

    private val currentVersionCode: Long
        get() = runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) info.longVersionCode
            else info.versionCode.toLong()
        }.getOrDefault(7L)

    private data class RawInsets(
        val status: Int, val nav: Int, val left: Int, val right: Int, val cutoutTop: Int
    )

    companion object {
        private const val HOST = "eldercare.0520888.xyz"
        private const val ORIGIN = "https://$HOST"
        private const val BASE_URL = "$ORIGIN/"
        private const val ADMIN_URL = "$ORIGIN/admin/"
        private const val NATIVE_SHELL_PROOF = "eldercare-native-shell-proof-20261231"
    }
}
