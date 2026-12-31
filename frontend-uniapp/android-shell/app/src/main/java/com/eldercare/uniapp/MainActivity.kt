package com.eldercare.uniapp

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/**
 * uni-app 跨端版 Android 壳工程入口。
 *
 * 页面与静态资源完全来自 APK 内置 assets/app/（uni-app H5 真构建产物），
 * 以 https://eldercare.0520888.xyz/app/ 作为文档 baseURL：
 * - /app/assets/ 与 /app/static/ 下的文件由 shouldInterceptRequest 从内置资产返回；
 * - /api/ 下的请求不拦截，直接同源访问公网后端，不写死本机地址与端口。
 */
class MainActivity : Activity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.applySystemUi(this)
        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = "$userAgentString ElderCareUniApp/1.0.0"
            }
            // 原生壳桥接对象：与注入标识、UA 共同构成 App 运行环境多重校验，网页端无法具备
            addJavascriptInterface(object {
                @JavascriptInterface
                fun platform(): String = "android"
            }, "eldercareNativeBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(shellInjectScript(), null)
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: android.webkit.WebResourceRequest
                ): WebResourceResponse? {
                    val url = request.url.toString()
                    if (!url.startsWith(BASE_URL)) return null
                    val rawPath = url.removePrefix(BASE_URL).substringBefore('?').substringBefore('#')
                    val assetPath = if (rawPath.isEmpty() || rawPath == "index.html") {
                        "app/index.html"
                    } else {
                        "app/$rawPath"
                    }
                    if (rawPath.contains("..")) return null
                    return try {
                        val stream = assets.open(assetPath)
                        val ext = assetPath.substringAfterLast('.', "")
                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                            ?: "application/octet-stream"
                        val encoding = if (mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json") {
                            "UTF-8"
                        } else null
                        WebResourceResponse(mime, encoding, stream)
                    } catch (_: Exception) {
                        WebResourceResponse(
                            "text/plain", "UTF-8",
                            ByteArrayInputStream("404 Not Found: $assetPath".toByteArray(Charsets.UTF_8))
                        ).apply { setStatusCodeAndReasonPhrase(404, "Not Found") }
                    }
                }
            }
        }
        setContentView(webView)
        val indexHtml = assets.open("app/index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        webView.loadDataWithBaseURL(BASE_URL, indexHtml, "text/html", "UTF-8", BASE_URL)
        webView.evaluateJavascript(shellInjectScript(), null)
    }

    private fun shellInjectScript(): String {
        val shim = runCatching { assets.open("safe-area-shim.js").bufferedReader().use { it.readText() } }.getOrDefault("")
        return NATIVE_SHELL_INJECT +
            "window.__ELDERCARE_THEME__='" + (if (ThemeManager.isDark(this)) "dark" else "light") + "';" +
            "document.documentElement.setAttribute('data-ec-theme', window.__ELDERCARE_THEME__);" +
            shim
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applySystemUi(this)
        webView.evaluateJavascript(shellInjectScript(), null)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.theme_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.menu_theme -> {
            ThemeManager.showChooser(this) { webView.evaluateJavascript(shellInjectScript(), null) }
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val BASE_URL = "https://eldercare.0520888.xyz/app/"
        private const val NATIVE_SHELL_INJECT =
            "window.__ELDERCARE_NATIVE_APP__=true;window.__ELDERCARE_NATIVE_BRIDGE__='ElderCareUniAppShell';"
    }
}
