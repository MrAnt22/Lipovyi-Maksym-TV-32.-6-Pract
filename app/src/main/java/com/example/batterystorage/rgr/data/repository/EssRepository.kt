package com.example.batterystorage.rgr.data.repository

import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.local.TelemetryStats
import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSample
import com.example.batterystorage.rgr.domain.SystemSnapshot
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.flow.Flow

/** Запис журналу команд у доменному вигляді. */
data class ControlCommand(
    val id: Long,
    val timestamp: Long,
    val mode: OperatingMode,
    val manualPowerKw: Double,
    val peakThresholdKw: Double,
    val socMin: Double,
    val socMax: Double,
    val note: String
)

/** Результат обробки тривог за один крок. */
data class AlarmUpdate(val raised: List<AlarmCandidate>, val clearedIds: List<Long>)

/**
 * Єдине джерело даних для ViewModel. Інтерфейс відокремлює UI від Room,
 * тому у тестах ViewModel його легко замінити на фейкову реалізацію.
 */
interface EssRepository {
    fun observeUnits(): Flow<List<StorageUnit>>
    suspend fun getUnits(): List<StorageUnit>
    suspend fun ensureUnits(defaults: List<StorageUnit>)
    suspend fun setUnitEnabled(id: Int, enabled: Boolean)

    suspend fun saveSnapshot(snapshot: SystemSnapshot, synced: Boolean = false)
    suspend fun saveSnapshots(snapshots: List<SystemSnapshot>, synced: Boolean)
    suspend fun lastSampleTime(): Long?
    suspend fun lastAverageSoc(): Double?
    suspend fun lastTelemetry(): List<UnitTelemetry>
    suspend fun prune(before: Long)

    fun observeSamples(from: Long, to: Long): Flow<List<SystemSample>>
    fun observeTelemetry(unitId: Int?, from: Long, to: Long, limit: Int): Flow<List<UnitTelemetry>>
    fun observeTelemetryStats(unitId: Int?, from: Long, to: Long): Flow<TelemetryStats>

    suspend fun openAlarmKeys(): Set<String>
    suspend fun processAlarms(candidates: List<AlarmCandidate>, at: Long): AlarmUpdate
    fun observeActiveAlarms(): Flow<List<Alarm>>
    fun observeAlarmHistory(limit: Int): Flow<List<Alarm>>
    fun observeUnacknowledgedCount(): Flow<Int>
    suspend fun acknowledgeAlarm(id: Long, at: Long)
    suspend fun acknowledgeAll(at: Long)

    suspend fun logCommand(settings: ControlSettings, at: Long, note: String)
    suspend fun lastSettings(): ControlSettings?
    fun observeCommands(limit: Int): Flow<List<ControlCommand>>

    fun observeUnsyncedCount(): Flow<Int>
}
