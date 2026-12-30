package com.eldercare.robot.data

data class ApiEnvelope<T>(
    val code: Int = -1,
    val message: String? = null,
    val data: T? = null,
)

data class LoginData(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Long = 0,
)

data class HealthStatusData(
    val status: String? = null,
)

data class HealthRecordDto(
    val id: Long = 0,
    val recordType: String? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val heartRate: Int? = null,
    val glucoseValue: Double? = null,
    val measuredAt: String? = null,
    val source: String? = null,
)

data class VoiceQueryRequest(
    val text: String,
    val elderUserId: Long = ApiConstants.ELDER_ID,
)

data class VoiceQueryData(
    val intent: String? = null,
    val answer: String? = null,
    val data: HealthRecordDto? = null,
)
