package com.eldercare.bpsimulator.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/** 统一公网入口，所有接口使用相对路径，界面不展示任何地址、端口或技术栈。 */
object BpApiConstants {
    const val BASE_URL = "https://eldercare.0520888.xyz/"
    const val VOICE_QUERY_TEXT = "帮我查一下上次量的血压"
}

data class ApiEnvelope<T>(
    val code: Int = 0,
    val message: String? = null,
    val data: T? = null,
)

data class DemoLoginData(
    val accessToken: String? = null,
    val tenantId: String? = null,
)

data class UserDto(
    val id: Long? = null,
    val name: String? = null,
    val role: String? = null,
    val contactCode: String? = null,
)

data class IotReadingRequest(
    val deviceId: String,
    val elderUserId: Long,
    val systolic: Int,
    val diastolic: Int,
    val heartRate: Int,
    val protocol: String,
    val model: String,
)

data class HealthRecordDto(
    val id: Long? = null,
    val elderUserId: Long? = null,
    val recordType: String? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val measuredAt: String? = null,
    val source: String? = null,
)

data class IotDeviceDto(
    val deviceId: String? = null,
    val elderUserId: Long? = null,
    val deviceType: String? = null,
    val model: String? = null,
    val online: Boolean? = null,
)

data class AlertDto(
    val alertType: String? = null,
    val severity: String? = null,
    val title: String? = null,
    val content: String? = null,
    val familyUserIds: List<Long>? = null,
    val notificationIds: List<Long>? = null,
)

data class IotReadingResult(
    val record: HealthRecordDto? = null,
    val device: IotDeviceDto? = null,
    val alert: AlertDto? = null,
)

data class VoiceQueryRequest(
    val text: String,
    val elderUserId: Long,
    val mode: String = "rule",
)

data class VoiceQueryData(
    val intent: String? = null,
    val answer: String? = null,
    val disclaimer: String? = null,
    val record: HealthRecordDto? = null,
)

interface BpApiService {
    @POST("api/auth/demo-login")
    suspend fun demoLogin(): ApiEnvelope<DemoLoginData>

    @GET("api/users")
    suspend fun users(
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<List<UserDto>>

    @GET("api/iot/devices")
    suspend fun devices(
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<List<IotDeviceDto>>

    @POST("api/iot/readings")
    suspend fun reportReading(
        @Body request: IotReadingRequest,
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<IotReadingResult>

    @POST("api/voice/query")
    suspend fun voiceQuery(
        @Body request: VoiceQueryRequest,
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<VoiceQueryData>

    @GET("api/health/elder/{elderId}/latest-blood-pressure")
    suspend fun latestBloodPressure(
        @Path("elderId") elderId: Long,
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<HealthRecordDto>
}
