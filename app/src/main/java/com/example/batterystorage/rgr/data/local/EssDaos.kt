package com.example.batterystorage.rgr.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StorageUnitDao {
    @Query("SELECT * FROM storage_units ORDER BY id")
    fun observeAll(): Flow<List<StorageUnitEntity>>

    @Query("SELECT * FROM storage_units ORDER BY id")
    suspend fun getAll(): List<StorageUnitEntity>

    @Upsert
    suspend fun upsert(units: List<StorageUnitEntity>)

    @Query("UPDATE storage_units SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Int, enabled: Boolean)
}

/** Агрегат «мін / сер / макс» для звіту за період. */
data class TelemetryStats(
    val count: Int,
    val minSoc: Double?, val avgSoc: Double?, val maxSoc: Double?,
    val minTemp: Double?, val avgTemp: Double?, val maxTemp: Double?,
    val maxSpreadMv: Double?
)

@Dao
interface TelemetryDao {
    @Insert
    suspend fun insertAll(rows: List<TelemetryEntity>)

    @Query(
        "SELECT * FROM unit_telemetry WHERE (:unitId IS NULL OR unitId = :unitId) " +
            "AND timestamp BETWEEN :from AND :to ORDER BY timestamp DESC, unitId LIMIT :limit"
    )
    fun observeRange(unitId: Int?, from: Long, to: Long, limit: Int): Flow<List<TelemetryEntity>>

    @Query(
        "SELECT COUNT(*) AS count, MIN(soc) AS minSoc, AVG(soc) AS avgSoc, MAX(soc) AS maxSoc, " +
            "MIN(temperature) AS minTemp, AVG(temperature) AS avgTemp, MAX(temperature) AS maxTemp, " +
            "MAX((cellMaxV - cellMinV) * 1000.0) AS maxSpreadMv " +
            "FROM unit_telemetry WHERE (:unitId IS NULL OR unitId = :unitId) AND timestamp BETWEEN :from AND :to"
    )
    fun observeStats(unitId: Int?, from: Long, to: Long): Flow<TelemetryStats>

    @Query("SELECT * FROM unit_telemetry WHERE synced = 0 ORDER BY timestamp LIMIT :limit")
    suspend fun getUnsynced(limit: Int): List<TelemetryEntity>

    @Query("SELECT COUNT(*) FROM unit_telemetry WHERE synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE unit_telemetry SET synced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("DELETE FROM unit_telemetry WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long): Int

    @Query("SELECT MAX(timestamp) FROM unit_telemetry")
    suspend fun lastTimestamp(): Long?

    @Query("SELECT * FROM unit_telemetry WHERE timestamp = :timestamp ORDER BY unitId")
    suspend fun getAt(timestamp: Long): List<TelemetryEntity>
}

@Dao
interface SystemSampleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sample: SystemSampleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(samples: List<SystemSampleEntity>)

    @Query("SELECT * FROM system_samples WHERE timestamp BETWEEN :from AND :to ORDER BY timestamp")
    fun observeRange(from: Long, to: Long): Flow<List<SystemSampleEntity>>

    @Query("SELECT * FROM system_samples ORDER BY timestamp DESC LIMIT 1")
    suspend fun last(): SystemSampleEntity?

    @Query("DELETE FROM system_samples WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long): Int
}

@Dao
interface AlarmDao {
    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    /** Активні тривоги — ті, умова яких ще не зникла, або непідтверджені. */
    @Query(
        "SELECT * FROM alarms WHERE clearedAt IS NULL OR acknowledgedAt IS NULL " +
            "ORDER BY CASE severity WHEN 'CRITICAL' THEN 0 WHEN 'WARNING' THEN 1 ELSE 2 END, raisedAt DESC"
    )
    fun observeActive(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms ORDER BY raisedAt DESC LIMIT :limit")
    fun observeAll(limit: Int): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE clearedAt IS NULL")
    suspend fun getOpen(): List<AlarmEntity>

    @Query("UPDATE alarms SET clearedAt = :at WHERE id IN (:ids)")
    suspend fun clear(ids: List<Long>, at: Long)

    @Query("UPDATE alarms SET acknowledgedAt = :at WHERE id = :id AND acknowledgedAt IS NULL")
    suspend fun acknowledge(id: Long, at: Long)

    @Query("UPDATE alarms SET acknowledgedAt = :at WHERE acknowledgedAt IS NULL")
    suspend fun acknowledgeAll(at: Long)

    @Query("SELECT COUNT(*) FROM alarms WHERE acknowledgedAt IS NULL")
    fun observeUnacknowledgedCount(): Flow<Int>

    /** Атомарно закриває зниклі тривоги і додає нові. */
    @Transaction
    suspend fun apply(toClear: List<Long>, toInsert: List<AlarmEntity>, at: Long) {
        if (toClear.isNotEmpty()) clear(toClear, at)
        toInsert.forEach { insert(it) }
    }
}

@Dao
interface ControlCommandDao {
    @Insert
    suspend fun insert(command: ControlCommandEntity): Long

    @Query("SELECT * FROM control_commands ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ControlCommandEntity>>

    @Query("SELECT * FROM control_commands ORDER BY timestamp DESC LIMIT 1")
    suspend fun last(): ControlCommandEntity?
}
