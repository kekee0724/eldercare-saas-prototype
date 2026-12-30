package com.eldercare.robot.data

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    @GET("api/public/tenant-types")
    suspend fun tenantTypes(): ApiEnvelope<TenantTypesData>

    @GET("api/public/tenants")
    suspend fun tenants(@Query("type") type: String? = null): ApiEnvelope<TenantDirectoryData>

    @GET("api/public/phone-binding")
    suspend fun phoneBinding(
        @Query("phone") phone: String,
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Header("X-Phone-Verify-Token") verifyToken: String? = null,
    ): ApiEnvelope<PhoneBindingData>

    /** 第 1 步：手机号+验证码完成身份验证，签发机构选择凭证。 */
    @POST("api/auth/phone-verify")
    suspend fun phoneVerify(
        @Body request: PhoneVerifyRequest,
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
    ): ApiEnvelope<PhoneVerifyData>

    @GET("api/app-versions/{appKey}/latest")
    suspend fun latestVersion(@Path("appKey") appKey: String,
                              @Query("currentVersion") currentVersion: String): ApiEnvelope<AppVersionData>

    @GET("api/app-versions/{appKey}/history")
    suspend fun versionHistory(@Path("appKey") appKey: String): ApiEnvelope<List<AppVersionData>>

    @POST("api/auth/sms-code")
    suspend fun smsCode(@Body request: SmsCodeRequest): ApiEnvelope<SmsCodeData>

    @POST("api/auth/phone-login")
    suspend fun phoneLogin(@Body request: PhoneLoginRequest): ApiEnvelope<PhoneLoginData>

    @POST("api/auth/elder-login")
    suspend fun elderLogin(
        @Body request: ElderLoginRequest,
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
    ): ApiEnvelope<PhoneLoginData>

    @POST("api/auth/elder-switch-tenant")
    suspend fun elderSwitchTenant(
        @Body request: ElderSwitchTenantRequest,
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
    ): ApiEnvelope<PhoneLoginData>

    @GET("api/auth/me")
    suspend fun me(
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
    ): ApiEnvelope<MeData>

    @GET("api/auth/wechat/status")
    suspend fun wechatStatus(): ApiEnvelope<WechatStatusData>

    @POST("api/auth/wechat/demo-bind")
    suspend fun wechatDemoBind(@Body request: WechatDemoBindRequest): ApiEnvelope<WechatDemoBindData>

    @GET("api/system/health")
    suspend fun serviceHealth(): ApiEnvelope<HealthStatusData>

    @GET("api/family/contacts")
    suspend fun familyContacts(
        @Query("elderUserId") elderUserId: Long,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<FamilyContactsData>

    @GET("api/family/calls")
    suspend fun familyCalls(
        @Query("elderUserId") elderUserId: Long,
        @Query("limit") limit: Int = 10,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<FamilyCallRecordsData>

    @POST("api/family/calls")
    suspend fun placeFamilyCall(
        @Body request: FamilyCallRequest,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<FamilyCallCreateData>

    @GET("api/health/elder/{elderId}/latest-blood-pressure")
    suspend fun latestBloodPressure(
        @Path("elderId") elderId: Long,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<HealthRecordDto>

    @GET("api/health/records")
    suspend fun healthRecords(
        @Query("elderUserId") elderUserId: Long,
        @Query("limit") limit: Int = 8,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<List<HealthRecordDto>>

    @POST("api/voice/query")
    suspend fun voiceQuery(
        @Body request: VoiceQueryRequest,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<VoiceQueryData>

    @Multipart
    @POST("api/voice/asr")
    suspend fun voiceAsr(
        @Part audio: MultipartBody.Part,
        @Query("elderUserId") elderUserId: Long? = null,
        @Header("X-Tenant-Id") tenantId: String? = null,
    ): ApiEnvelope<VoiceAsrData>
}
