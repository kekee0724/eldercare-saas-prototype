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

    suspend fun load(): HealthBundle = try {
        val latest = api.latestBloodPressure().also { UserFacingError.requireSuccess(it.code) }.data
        val records = api.healthRecords(limit = 8).also { UserFacingError.requireSuccess(it.code) }.data.orEmpty()
        val merged = buildList {
            if (latest != null) add(latest)
            addAll(records)
        }.distinctBy { it.id }.sortedByDescending { it.measuredAt.orEmpty() }
        database.healthDao().upsertAll(merged.map { it.toEntity() })
        HealthBundle(latest ?: merged.firstOrNull(), merged, offline = false)
    } catch (error: Exception) {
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
