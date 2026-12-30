package com.eldercare.robot

import android.content.Context
import org.json.JSONObject

/**
 * P0 Android 离线持久化：使用 SharedPreferences 缓存最近一次真实血压与同步时间。
 * 仅在后端不可用时作为「离线缓存」展示/播报，明确标注缓存时间与非实时，绝不生成假数据。
 * 演示阶段选 SharedPreferences（零额外依赖）；数据量扩大后可平滑迁移到 Room。
 */
object HealthCacheStore {
    private const val PREFS = "eldercare_health_cache"
    private const val KEY_LATEST_BP = "latest_bp_json"
    private const val KEY_CACHED_AT = "cached_at"

    data class CachedBp(
        val systolic: Int,
        val diastolic: Int,
        val measuredAt: String,
        val source: String,
        val cachedAt: String,
    )

    @Synchronized
    fun saveLatestBpFromJson(context: Context, record: JSONObject) {
        val sys = record.optInt("systolic", -1)
        val dia = record.optInt("diastolic", -1)
        if (sys <= dia || sys <= 0) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LATEST_BP, record.toString())
            .putString(KEY_CACHED_AT, java.time.LocalDateTime.now().toString())
            .apply()
    }

    @Synchronized
    fun loadLatestBp(context: Context): CachedBp? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LATEST_BP, null) ?: return null
        return try {
            val record = JSONObject(raw)
            CachedBp(
                systolic = record.optInt("systolic"),
                diastolic = record.optInt("diastolic"),
                measuredAt = record.optString("measuredAt"),
                source = record.optString("source"),
                cachedAt = prefs.getString(KEY_CACHED_AT, "") ?: "",
            )
        } catch (_: Exception) {
            null
        }
    }

    fun formatOfflineAnswer(cached: CachedBp): String =
        "离线缓存：最近一次血压为 ${cached.systolic} 比 ${cached.diastolic} 毫米汞柱，" +
            "测量时间 ${cached.measuredAt.replace('T', ' ')}。" +
            "该数据来自本机缓存（${cached.cachedAt.replace('T', ' ')}），非实时结果，仅供参考。"
}
