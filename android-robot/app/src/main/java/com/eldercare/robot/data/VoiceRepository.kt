package com.eldercare.robot.data

import com.eldercare.robot.data.db.HealthDatabase
import com.eldercare.robot.data.db.toEntity
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceRepository @Inject constructor(
    private val api: ApiService,
    private val database: HealthDatabase,
) {
    data class VoiceResult(
        val answer: String,
        val offline: Boolean,
    )

    suspend fun ask(text: String, elderUserId: Long?, tenantId: String?): VoiceResult {
        if (elderUserId == null) {
            return VoiceResult("这个机构目前还没有演示健康记录，无法查询血压。", offline = false)
        }
        return try {
            val envelope = api.voiceQuery(VoiceQueryRequest(text.trim(), elderUserId), tenantId)
            UserFacingError.requireSuccess(envelope.code)
            val data = envelope.data ?: throw IllegalStateException("服务返回异常")
            data.data?.let { database.healthDao().upsertAll(listOf(it.toEntity())) }
            VoiceResult(data.answer ?: "暂时没查到结果，请再试一次。", offline = false)
        } catch (error: Exception) {
            if (error is HttpException && error.code() in listOf(401, 403)) {
                return VoiceResult(UserFacingError.friendlyApiError(error.code(), error.message()), offline = false)
            }
            val wantsBp = text.contains("血压") || text.contains("高压") || text.contains("低压")
            val cached = database.healthDao().latest()
            if (wantsBp && cached != null) {
                VoiceResult(
                    "暂时连不上服务。上次看到的血压是 ${cached.systolic ?: "-"} 比 ${cached.diastolic ?: "-"}，" +
                        "测量时间 ${UserFacingError.friendlyTime(cached.measuredAt)}。这不是最新结果，仅供参考。",
                    offline = true,
                )
            } else {
                val friendly = when (error) {
                    is HttpException -> UserFacingError.httpMessage(error.code())
                    else -> UserFacingError.message(error)
                }
                VoiceResult(friendly, offline = true)
            }
        }
    }
}
