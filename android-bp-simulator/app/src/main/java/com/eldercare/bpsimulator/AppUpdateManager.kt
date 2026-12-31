package com.eldercare.bpsimulator

import android.content.Context
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 安伴健康版本更新检查：与后端 /api/app-versions/health 同数据源，离线静默、稍后再说 24h 不重复。 */
class AppUpdateManager(private val context: Context) {
    data class VersionInfo(
        val appKey: String,
        val latestVersion: String,
        val versionCode: Int,
        val releaseDate: String,
        val forceUpdate: Boolean,
        val downloadUrl: String,
        val sha256: String,
        val fileSize: Long,
        val changelog: String,
        val hasUpdate: Boolean,
        val updateEligible: Boolean = false,
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
    private val prefs = context.getSharedPreferences("anban_health_update", Context.MODE_PRIVATE)

    fun shouldPromptOnStartup(): Boolean =
        System.currentTimeMillis() - prefs.getLong("later_dismiss_ms", 0L) >= 24L * 60 * 60 * 1000

    fun dismissLater() {
        prefs.edit().putLong("later_dismiss_ms", System.currentTimeMillis()).apply()
    }

    fun currentVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.1.4"
    }.getOrDefault("1.1.4")

    fun currentVersionCode(): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(6L)

    fun fetchLatest(): VersionInfo? = runCatching {
        val url = "${BASE_URL}api/app-versions/health/latest"
            .plus("?currentVersion=${currentVersion()}&currentVersionCode=${currentVersionCode()}")
        val req = Request.Builder().url(url).get()
            .header("X-Client-Env", "APP")
            .header("X-Client-Platform", "android")
            .header("X-Native-Bridge", "ElderCareAndroidNative")
            .header("X-Native-Proof", NATIVE_SHELL_PROOF)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val data = JSONObject(resp.body?.string().orEmpty()).optJSONObject("data") ?: return@use null
            parse(data)
        }
    }.getOrNull()

    fun fetchHistory(): List<VersionInfo> = runCatching {
        val url = "${BASE_URL}api/app-versions/health/history"
        http.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
            (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        }
    }.getOrDefault(emptyList())

    private fun parse(o: JSONObject): VersionInfo = VersionInfo(
        appKey = o.optString("appKey"),
        latestVersion = o.optString("latestVersion"),
        versionCode = o.optInt("versionCode"),
        releaseDate = o.optString("releaseDate"),
        forceUpdate = o.optBoolean("forceUpdate"),
        downloadUrl = o.optString("downloadUrl"),
        sha256 = o.optString("sha256"),
        fileSize = o.optLong("fileSize"),
        changelog = o.optString("changelog"),
        hasUpdate = o.optBoolean("hasUpdate"),
        updateEligible = o.optBoolean("updateEligible"),
    )

    companion object {
        private const val BASE_URL = "https://eldercare.0520888.xyz/"
        private const val NATIVE_SHELL_PROOF = "eldercare-native-shell-proof-20261231"
    }
}
