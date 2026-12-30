package com.eldercare.robot.data

import com.eldercare.robot.data.db.HealthDatabase
import com.eldercare.robot.data.db.toDto
import com.eldercare.robot.data.db.toEntity
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HealthRepository @Inject constructor(
    private val api: ApiService,
    private val database: HealthDatabase,
) {
    data class HealthBundle(
        val latest: HealthRecordDto?,
        val records: List<HealthRecordDto>,
        val offline: Boolean,
        val message: String? = null,
    )

    /** 按当前租户的真实老人编号读取；无数据租户直接空状态，不读旧缓存、不编造数据。 */
    suspend fun load(elderUserId: Long?, tenantId: String?): HealthBundle {
        if (elderUserId == null) {
            return HealthBundle(null, emptyList(), offline = false,
                message = "这个机构目前还没有演示健康记录，切换机构后可查看对应记录。")
        }
        return try {
            val latest = api.latestBloodPressure(elderUserId, tenantId)
                .also { UserFacingError.requireSuccess(it.code) }.data
            val records = api.healthRecords(elderUserId, 8, tenantId)
                .also { UserFacingError.requireSuccess(it.code) }.data.orEmpty()
            val merged = buildList {
                if (latest != null) add(latest)
                addAll(records)
            }.distinctBy { it.id }.sortedByDescending { it.measuredAt.orEmpty() }
            database.healthDao().upsertAll(merged.map { it.toEntity() })
            HealthBundle(latest ?: merged.firstOrNull(), merged, offline = false)
        } catch (error: Exception) {
            // 停用/越权不得回退到旧租户缓存
            if (error is HttpException && error.code() in listOf(401, 403)) {
                return HealthBundle(null, emptyList(), offline = false,
                    message = UserFacingError.friendlyApiError(error.code(), error.message()))
            }
            val cached = database.healthDao().recent(8).map { it.toDto() }
            val friendly = when (error) {
                is HttpException -> UserFacingError.httpMessage(error.code())
                else -> UserFacingError.message(error)
            }
            if (cached.isNotEmpty()) {
                HealthBundle(cached.firstOrNull(), cached, offline = true, message = UserFacingError.OFFLINE_BANNER)
            } else {
                HealthBundle(null, emptyList(), offline = true, message = friendly)
            }
        }
    }
}
