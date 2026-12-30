package com.eldercare.robot.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.eldercare.robot.data.HealthRecordDto

@Entity(tableName = "health_cache")
data class HealthRecordEntity(
    @PrimaryKey val id: Long,
    val recordType: String?,
    val systolic: Int?,
    val diastolic: Int?,
    val heartRate: Int?,
    val glucoseValue: Double?,
    val measuredAt: String?,
    val source: String?,
    val cachedAt: Long,
)

fun HealthRecordDto.toEntity(): HealthRecordEntity = HealthRecordEntity(
    id = id,
    recordType = recordType,
    systolic = systolic,
    diastolic = diastolic,
    heartRate = heartRate,
    glucoseValue = glucoseValue,
    measuredAt = measuredAt,
    source = source,
    cachedAt = System.currentTimeMillis(),
)

fun HealthRecordEntity.toDto(): HealthRecordDto = HealthRecordDto(
    id = id,
    recordType = recordType,
    systolic = systolic,
    diastolic = diastolic,
    heartRate = heartRate,
    glucoseValue = glucoseValue,
    measuredAt = measuredAt,
    source = source,
)

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_cache ORDER BY measuredAt DESC LIMIT 1")
    suspend fun latest(): HealthRecordEntity?

    @Query("SELECT * FROM health_cache ORDER BY measuredAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<HealthRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HealthRecordEntity>)
}

@Database(entities = [HealthRecordEntity::class], version = 1, exportSchema = false)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun healthDao(): HealthDao
}
