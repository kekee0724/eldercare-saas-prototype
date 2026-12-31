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
    val glucoseContext: String? = null,
    val spo2: Int? = null,
    val temperature: Double? = null,
    val measuredAt: String? = null,
    val source: String? = null,
)

data class VoiceQueryRequest(
    val text: String,
    val elderUserId: Long? = null,
)

data class VoiceQueryData(
    val intent: String? = null,
    val answer: String? = null,
    val data: HealthRecordDto? = null,
)

data class VoiceAsrData(
    val asrAvailable: Boolean = false,
    val transcript: String? = null,
    val message: String? = null,
)

data class TenantTypeDto(
    val code: String = "",
    val name: String = "",
    val description: String = "",
)

data class TenantTypesData(
    val publicReadOnly: Boolean = false,
    val items: List<TenantTypeDto> = emptyList(),
)

data class TenantItemDto(
    val tenantId: String = "",
    val tenantType: String = "",
    val tenantTypeName: String = "",
    val displayName: String = "",
    val communityLabel: String = "",
    val status: String = "ACTIVE",
    val isDemo: Boolean = false,
    val demoPhone: String? = null,
    val demoCode: String? = null,
    val demoRole: String? = null,
)

data class TenantDirectoryData(
    val publicReadOnly: Boolean = false,
    val publicFieldsOnly: Boolean = false,
    val items: List<TenantItemDto> = emptyList(),
)

data class SmsCodeRequest(
    val phone: String,
    val tenantId: String? = null,
)

data class SmsCodeData(
    val tenantId: String? = null,
    val displayName: String? = null,
    val maskedPhone: String? = null,
    val demo: Boolean = false,
    val demoCode: String? = null,
    val expiresIn: Int = 0,
    val phoneVerifiedStep: String? = null,
    val demoHint: String? = null,
    val productionBoundary: String? = null,
)

data class PhoneVerifyRequest(
    val phone: String,
    val code: String,
)

/** 第 1 步手机号验证结果：含短时效凭证与第 2 步可选机构列表。 */
data class PhoneVerifyData(
    val phoneVerifyToken: String = "",
    val verified: Boolean = false,
    val loginOrder: String? = null,
    val bound: Boolean = false,
    val phone: String? = null,
    val maskedPhone: String? = null,
    val tenants: List<BoundTenantDto> = emptyList(),
    val defaultTenantId: String? = null,
    val nearestTenantId: String? = null,
    val tenantId: String? = null,
    val tenantName: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val locationSource: String? = null,
    val locationNote: String? = null,
    val distanceKm: Double? = null,
    val message: String? = null,
)

data class PhoneLoginRequest(
    val tenantId: String,
    val phone: String,
    val code: String,
)

data class ElderLoginRequest(
    val phoneVerifyToken: String? = null,
    val tenantId: String? = null,
    val phone: String? = null,
    val code: String? = null,
)

data class BoundTenantDto(
    val tenantId: String = "",
    val tenantName: String = "",
    val tenantType: String = "",
    val tenantTypeName: String = "",
    val communityLabel: String = "",
    val elderUserId: Long = 0,
    val elderName: String = "",
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val lastUsed: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceKm: Double? = null,
    val defaultTenant: Boolean = false,
    val nearestTenant: Boolean = false,
    val selectionHint: String? = null,
)

data class ElderSwitchTenantRequest(
    val tenantId: String,
    val refreshToken: String? = null,
)

data class PhoneBindingData(
    val bound: Boolean = false,
    val tenantId: String? = null,
    val tenantName: String? = null,
    val tenantType: String? = null,
    val tenantTypeName: String? = null,
    val communityLabel: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val tenants: List<BoundTenantDto> = emptyList(),
    val defaultTenantId: String? = null,
    val nearestTenantId: String? = null,
    val locationSource: String? = null,
    val locationNote: String? = null,
    val distanceKm: Double? = null,
    val message: String? = null,
)

data class AppVersionData(
    val appKey: String? = null,
    val latestVersion: String? = null,
    val versionCode: Int = 0,
    val minSupportedVersionCode: Int = 1,
    val releaseDate: String? = null,
    val forceUpdate: Boolean = false,
    val minSupportedVersion: String? = null,
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val fileSize: Long = 0,
    val changelog: String? = null,
    val hasUpdate: Boolean = false,
    val updateEligible: Boolean = false,
    val history: List<AppVersionData> = emptyList(),
)

data class PhoneLoginData(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val tenantId: String? = null,
    val role: String? = null,
    val username: String? = null,
    val tenantName: String? = null,
    val tenantType: String? = null,
    val tenantTypeName: String? = null,
    val communityLabel: String? = null,
    val displayName: String? = null,
    val demo: Boolean = false,
    val identity: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val boundTenants: List<BoundTenantDto> = emptyList(),
)

data class MeData(
    val tenantId: String? = null,
    val tenantName: String? = null,
    val tenantType: String? = null,
    val tenantTypeName: String? = null,
    val communityLabel: String? = null,
    val isDemo: Boolean = false,
    val username: String? = null,
    val role: String? = null,
    val elderUserId: Long? = null,
    val elderName: String? = null,
    val familyUserId: Long? = null,
    val familyName: String? = null,
    val boundTenants: List<BoundTenantDto> = emptyList(),
    val defaultTenantId: String? = null,
    val nearestTenantId: String? = null,
    val locationSource: String? = null,
    val locationNote: String? = null,
)

data class WechatStatusData(
    val connected: Boolean = false,
    val mode: String? = null,
    val message: String? = null,
    val requirements: String? = null,
    val reservedAccountFields: List<String> = emptyList(),
)

data class WechatDemoBindRequest(
    val tenantId: String,
    val phone: String,
    val code: String,
    val nickname: String = "演示用户",
)

data class WechatDemoBindData(
    val connected: Boolean = false,
    val demoOnly: Boolean = false,
    val stage: String? = null,
    val displayName: String? = null,
    val maskedPhone: String? = null,
    val wechatOpenid: String? = null,
    val wechatUnionid: String? = null,
    val notice: String? = null,
)

data class FamilyContactDto(
    val id: Long = 0,
    val familyUserId: Long = 0,
    val name: String = "",
    val relation: String = "",
    val demoTag: String = "演示",
    val contactCode: String? = null,
    val sortOrder: Int = 0,
)

data class FamilyContactsData(
    val elderUserId: Long = 0,
    val elderName: String? = null,
    val demo: Boolean = false,
    val rtcConnected: Boolean = false,
    val publicFieldsOnly: Boolean = false,
    val notice: String? = null,
    val items: List<FamilyContactDto> = emptyList(),
)

data class FamilyCallRecordDto(
    val id: Long = 0,
    val elderUserId: Long = 0,
    val familyContactId: Long = 0,
    val familyUserId: Long = 0,
    val familyName: String = "",
    val relation: String = "",
    val status: String = "",
    val notice: String? = null,
    val createdAt: String? = null,
)

data class FamilyCallRecordsData(
    val elderUserId: Long = 0,
    val rtcConnected: Boolean = false,
    val notice: String? = null,
    val total: Int = 0,
    val items: List<FamilyCallRecordDto> = emptyList(),
)

data class FamilyCallRequest(
    val elderUserId: Long,
    val contactId: Long,
)

data class FamilyCallCreateData(
    val connected: Boolean = false,
    val rtcConnected: Boolean = false,
    val notice: String? = null,
    val record: FamilyCallRecordDto? = null,
)
