package com.eldercare.robot.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    @POST("api/auth/demo-login")
    suspend fun demoLogin(): ApiEnvelope<LoginData>

    @GET("api/system/health")
    suspend fun serviceHealth(): ApiEnvelope<HealthStatusData>

    @GET("api/health/elder/{elderId}/latest-blood-pressure")
    suspend fun latestBloodPressure(
        @Path("elderId") elderId: Long = ApiConstants.ELDER_ID,
    ): ApiEnvelope<HealthRecordDto>

    @GET("api/health/records")
    suspend fun healthRecords(
        @Query("elderUserId") elderUserId: Long = ApiConstants.ELDER_ID,
        @Query("limit") limit: Int = 8,
    ): ApiEnvelope<List<HealthRecordDto>>

    @POST("api/voice/query")
    suspend fun voiceQuery(@Body request: VoiceQueryRequest): ApiEnvelope<VoiceQueryData>
}
