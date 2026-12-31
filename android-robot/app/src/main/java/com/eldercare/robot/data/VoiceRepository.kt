package com.eldercare.robot.data

import com.eldercare.robot.data.db.HealthDatabase
import com.eldercare.robot.data.db.toEntity
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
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

    /** 录音上传服务端本地 whisper 转写；不可用时返回诚实提示，绝不伪造转写文本。 */
    suspend fun uploadAudio(file: File, elderUserId: Long?, tenantId: String?): VoiceAsrData {
        return try {
            val part = MultipartBody.Part.createFormData(
                "audio", file.name, file.asRequestBody((if (file.extension.equals("wav", true)) "audio/wav" else "audio/mp4").toMediaType()))
            val envelope = api.voiceAsr(part, elderUserId, tenantId)
            UserFacingError.requireSuccess(envelope.code)
            envelope.data ?: VoiceAsrData(false, null, "语音转写未成功，可打字输入")
        } catch (error: Exception) {
            val friendly = when (error) {
                is HttpException -> UserFacingError.httpMessage(error.code())
                else -> UserFacingError.message(error)
            }
            VoiceAsrData(false, null, "录音未能转写（$friendly），可打字输入")
        }
    }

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
