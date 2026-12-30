package com.eldercare.bpsimulator.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** 统一公网入口，所有接口使用相对路径，界面不展示任何地址、端口或技术栈细节。 */
object BpApiConstants {
    const val BASE_URL = "https://eldercare.0520888.xyz/"
    const val VOICE_QUERY_TEXT = "帮我查一下上次量的血压"
    const val MODE_MQTT = "MQTT"
    const val MODE_HTTP = "HTTP"
}

data class ApiEnvelope<T>(
    val code: Int = 0,
    val message: String? = null,
    val data: T? = null,
)

data class DemoLoginData(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val tenantId: String? = null,
    val tenantName: String? = null,
    val role: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val identity: String? = null,
)

data class BoundTenantDto(
    val tenantId: String? = null,
    val tenantName: String? = null,
    val tenantTypeName: String? = null,
    val communityLabel: String? = null,
    val lastUsed: Boolean = false,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val distanceKm: Double? = null,
    val defaultTenant: Boolean = false,
    val nearestTenant: Boolean = false,
    val selectionHint: String? = null,
)

data class PhoneBindingDto(
    val bound: Boolean = false,
    val tenantId: String? = null,
    val tenantName: String? = null,
    val elderName: String? = null,
    val tenants: List<BoundTenantDto>? = null,
    val defaultTenantId: String? = null,
    val message: String? = null,
)

data class PhoneVerifyRequestDto(val phone: String, val code: String)
data class PhoneVerifyData(
    val phoneVerifyToken: String = "",
    val verified: Boolean = false,
    val loginOrder: String? = null,
    val bound: Boolean = false,
    val maskedPhone: String? = null,
    val elderName: String? = null,
    val tenants: List<BoundTenantDto>? = null,
    val defaultTenantId: String? = null,
    val tenantId: String? = null,
    val tenantName: String? = null,
    val message: String? = null,
)

data class SmsCodeRequestDto(val phone: String, val tenantId: String? = null)
data class SmsCodeData(val demoCode: String? = null, val demoHint: String? = null, val productionBoundary: String? = null)
data class ElderLoginRequestDto(
    val phoneVerifyToken: String? = null,
    val tenantId: String? = null,
    val phone: String? = null,
    val code: String? = null,
)
data class RefreshRequestDto(val refreshToken: String)

data class UserDto(
    val id: Long? = null,
    val name: String? = null,
    val role: String? = null,
    val contactCode: String? = null,
)

data class IotReadingRequest(
    val deviceId: String,
    val elderUserId: Long,
    val recordType: String = "BLOOD_PRESSURE",
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val glucoseValue: Double? = null,
    val glucoseContext: String? = null,
    val spo2: Int? = null,
    val temperature: Double? = null,
    val protocol: String,
    val model: String,
)

/** 网关心跳请求：/iot-api/device/heartbeat。 */
data class GatewayHeartbeatRequest(
    val deviceId: String,
    val elderUserId: Long,
    val model: String,
)

/** 后端直连心跳请求：/api/iot/heartbeat。 */
data class DirectHeartbeatRequest(
    val deviceId: String,
    val elderUserId: Long,
    val deviceType: String = "BLOOD_PRESSURE_MONITOR",
    val model: String,
)

/** 网关上报请求：/iot-api/device/report（protocol=MQTT 时服务端发布到回环 MQTT 主题）。 */
data class GatewayReportRequest(
    val deviceId: String,
    val elderUserId: Long,
    val recordType: String = "BLOOD_PRESSURE",
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val glucoseValue: Double? = null,
    val glucoseContext: String? = null,
    val spo2: Int? = null,
    val temperature: Double? = null,
    val protocol: String,
    val model: String,
)

data class GatewayPublishedDto(
    val deviceId: String? = null,
    val elderUserId: Long? = null,
    val recordType: String? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val glucoseValue: Double? = null,
    val glucoseContext: String? = null,
    val spo2: Int? = null,
    val temperature: Double? = null,
    val measuredAt: String? = null,
    val model: String? = null,
)

/** 网关 MQTT 上报响应：published 为服务端发布到 MQTT 主题的报文，latestMetric 为服务端入库后回读值。 */
data class GatewayReportResult(
    val protocol: String? = null,
    val mqttTopic: String? = null,
    val published: GatewayPublishedDto? = null,
    val alert: AlertDto? = null,
    val latestMetric: HealthRecordDto? = null,
    val latestBloodPressure: HealthRecordDto? = null,
)

data class HealthRecordDto(
    val id: Long? = null,
    val elderUserId: Long? = null,
    val recordType: String? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val glucoseValue: Double? = null,
    val glucoseContext: String? = null,
    val spo2: Int? = null,
    val temperature: Double? = null,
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
    val deliveryPath: String? = null,
    val mqttTopic: String? = null,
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

    @GET("api/public/phone-binding")
    suspend fun phoneBinding(
        @Query("phone") phone: String,
        @Header("X-Phone-Verify-Token") verifyToken: String? = null,
    ): ApiEnvelope<PhoneBindingDto>

    @POST("api/auth/sms-code")
    suspend fun smsCode(@Body request: SmsCodeRequestDto): ApiEnvelope<SmsCodeData>

    @POST("api/auth/phone-verify")
    suspend fun phoneVerify(@Body request: PhoneVerifyRequestDto): ApiEnvelope<PhoneVerifyData>

    @POST("api/auth/elder-login")
    suspend fun elderLogin(@Body request: ElderLoginRequestDto): ApiEnvelope<DemoLoginData>

    @POST("api/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequestDto): ApiEnvelope<DemoLoginData>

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

    // MQTT 模式：先心跳，再经网关接口由服务端发布到回环 MQTT 主题并入库
    @POST("iot-api/device/heartbeat")
    suspend fun gatewayHeartbeat(
        @Body request: GatewayHeartbeatRequest,
    ): ApiEnvelope<IotDeviceDto>

    @POST("iot-api/device/report")
    suspend fun gatewayReport(
        @Body request: GatewayReportRequest,
    ): ApiEnvelope<GatewayReportResult>

    // HTTP 模式：先心跳，再直连后端 HTTP 上报接口
    @POST("api/iot/heartbeat")
    suspend fun directHeartbeat(
        @Body request: DirectHeartbeatRequest,
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<IotDeviceDto>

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

    @GET("api/health/elder/{elderId}/latest")
    suspend fun latestMetric(
        @Path("elderId") elderId: Long,
        @Query("recordType") recordType: String,
        @Header("Authorization") authorization: String,
        @Header("X-Tenant-Id") tenantId: String,
    ): ApiEnvelope<HealthRecordDto>
}
