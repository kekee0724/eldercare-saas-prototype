package com.eldercare.robot.data

import android.content.Context
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 版本更新检查：与后端 /api/app-versions/anban 同数据源，离线静默、稍后再说 24h 不重复。 */
@Singleton
class AppUpdateManager @Inject constructor(@dagger.hilt.android.qualifiers.ApplicationContext private val context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
    private val prefs = context.getSharedPreferences("anban_update", Context.MODE_PRIVATE)

    fun shouldPromptOnStartup(): Boolean =
        System.currentTimeMillis() - prefs.getLong("later_dismiss_ms", 0L) >= 24L * 60 * 60 * 1000

    fun dismissLater() {
        prefs.edit().putLong("later_dismiss_ms", System.currentTimeMillis()).apply()
    }

    fun currentVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.0.10"
    }.getOrDefault("2.0.10")

    fun currentVersionCode(): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(12L)

    fun fetchLatest(appKey: String = "anban"): AppVersionData? {
        val url = "${ApiConstants.BASE_URL}api/app-versions/$appKey/latest"
            .plus("?currentVersion=${currentVersion()}&currentVersionCode=${currentVersionCode()}")
        return runCatching {
            val req = Request.Builder().url(url).get()
                .header("X-Client-Env", "APP")
                .header("X-Client-Platform", "android")
                .header("X-Native-Bridge", "ElderCareAndroidNative")
                .header("X-Native-Proof", NATIVE_SHELL_PROOF)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONObject("data") ?: return@use null
                val history = mutableListOf<AppVersionData>()
                data.optJSONArray("history")?.let { arr ->
                    for (i in 0 until arr.length()) history += parse(arr.getJSONObject(i))
                }
                parse(data).copy(history = history)
            }
        }.getOrNull()
    }

    fun fetchHistory(appKey: String = "anban"): List<AppVersionData> {
        val url = "${ApiConstants.BASE_URL}api/app-versions/$appKey/history"
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
            }
        }.getOrDefault(emptyList())
    }

    private fun parse(o: JSONObject): AppVersionData = AppVersionData(
        appKey = o.optString("appKey"),
        latestVersion = o.optString("latestVersion"),
        versionCode = o.optInt("versionCode"),
        minSupportedVersionCode = o.optInt("minSupportedVersionCode", 1),
        releaseDate = o.optString("releaseDate"),
        forceUpdate = o.optBoolean("forceUpdate"),
        minSupportedVersion = o.optString("minSupportedVersion"),
        downloadUrl = o.optString("downloadUrl"),
        sha256 = o.optString("sha256"),
        fileSize = o.optLong("fileSize"),
        changelog = o.optString("changelog"),
        hasUpdate = o.optBoolean("hasUpdate"),
        updateEligible = o.optBoolean("updateEligible"),
    )
}

private const val NATIVE_SHELL_PROOF = "eldercare-native-shell-proof-20261231"
