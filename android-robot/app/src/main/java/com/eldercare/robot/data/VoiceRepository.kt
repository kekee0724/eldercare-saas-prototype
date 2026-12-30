package com.eldercare.robot.data

import com.eldercare.robot.data.db.HealthDatabase
import com.eldercare.robot.data.db.toDto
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

    suspend fun ask(text: String): VoiceResult = try {
        val envelope = api.voiceQuery(VoiceQueryRequest(text.trim()))
        UserFacingError.requireSuccess(envelope.code)
        val data = envelope.data ?: throw IllegalStateException("服务返回异常")
        data.data?.let { database.healthDao().upsertAll(listOf(it.toEntity())) }
        VoiceResult(data.answer ?: "暂时没查到结果，请再试一次。", offline = false)
    } catch (error: Exception) {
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
