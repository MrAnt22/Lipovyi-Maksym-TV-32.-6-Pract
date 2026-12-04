package com.example.batterystorage.rgr.data.repository

import androidx.room.withTransaction
import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.local.ControlCommandEntity
import com.example.batterystorage.rgr.data.local.EssDatabase
import com.example.batterystorage.rgr.data.local.TelemetryStats
import com.example.batterystorage.rgr.data.local.toDomain
import com.example.batterystorage.rgr.data.local.toEntity
import com.example.batterystorage.rgr.data.local.toSampleEntity
import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSample
import com.example.batterystorage.rgr.domain.SystemSnapshot
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Реалізація репозиторію на Room. Усі запити на читання повертають «холодні» Flow. */
class EssRepositoryImpl(private val db: EssDatabase) : EssRepository {

    private val unitDao = db.unitDao()
    private val telemetryDao = db.telemetryDao()
    private val sampleDao = db.sampleDao()
    private val alarmDao = db.alarmDao()
    private val commandDao = db.commandDao()

    override fun observeUnits(): Flow<List<StorageUnit>> =
        unitDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getUnits(): List<StorageUnit> = unitDao.getAll().map { it.toDomain() }

    override suspend fun ensureUnits(defaults: List<StorageUnit>) {
        if (unitDao.getAll().isEmpty()) unitDao.upsert(defaults.map { it.toEntity() })
    }

    override suspend fun setUnitEnabled(id: Int, enabled: Boolean) = unitDao.setEnabled(id, enabled)

    override suspend fun saveSnapshot(snapshot: SystemSnapshot, synced: Boolean) =
        saveSnapshots(listOf(snapshot), synced)

    override suspend fun saveSnapshots(snapshots: List<SystemSnapshot>, synced: Boolean) {
        db.withTransaction {
            sampleDao.insertAll(snapshots.map { it.toSampleEntity() })
            telemetryDao.insertAll(snapshots.flatMap { s -> s.units.map { it.toEntity().copy(synced = synced) } })
        }
    }

    override suspend fun lastSampleTime(): Long? = sampleDao.last()?.timestamp

    override suspend fun lastAverageSoc(): Double? = sampleDao.last()?.averageSoc

    override suspend fun lastTelemetry(): List<UnitTelemetry> {
        val last = telemetryDao.lastTimestamp() ?: return emptyList()
        return telemetryDao.getAt(last).map { it.toDomain() }
    }

    override suspend fun prune(before: Long) {
        telemetryDao.deleteOlderThan(before)
        sampleDao.deleteOlderThan(before)
    }

    override fun observeSamples(from: Long, to: Long): Flow<List<SystemSample>> =
        sampleDao.observeRange(from, to).map { list -> list.map { it.toDomain() } }

    override fun observeTelemetry(unitId: Int?, from: Long, to: Long, limit: Int): Flow<List<UnitTelemetry>> =
        telemetryDao.observeRange(unitId, from, to, limit).map { list -> list.map { it.toDomain() } }

    override fun observeTelemetryStats(unitId: Int?, from: Long, to: Long): Flow<TelemetryStats> =
        telemetryDao.observeStats(unitId, from, to).distinctUntilChanged()

    override suspend fun openAlarmKeys(): Set<String> = alarmDao.getOpen().map { it.alarmKey }.toSet()

    /**
     * Синхронізує таблицю тривог із результатом перевірки:
     *  - нова умова → нова тривога;
     *  - умова посилилась (WARNING → CRITICAL) → стара закривається, створюється нова;
     *  - умова зникла → тривога закривається (clearedAt), але лишається в списку до підтвердження.
     */
    override suspend fun processAlarms(candidates: List<AlarmCandidate>, at: Long): AlarmUpdate {
        val open = alarmDao.getOpen()
        val openByKey = open.associateBy { it.alarmKey }
        val byKey = candidates.associateBy { it.key }

        val escalated = candidates.filter { c ->
            val o = openByKey[c.key] ?: return@filter false
            c.severity.weight > (runCatching { Severity.valueOf(o.severity) }.getOrNull()?.weight ?: 0)
        }
        val fresh = candidates.filter { it.key !in openByKey } + escalated
        val toClear = open.filter { it.alarmKey !in byKey || it.alarmKey in escalated.map { e -> e.key } }.map { it.id }

        if (fresh.isNotEmpty() || toClear.isNotEmpty()) {
            alarmDao.apply(toClear, fresh.map { it.toEntity(at) }, at)
        }
        return AlarmUpdate(fresh, toClear)
    }

    override fun observeActiveAlarms(): Flow<List<Alarm>> =
        alarmDao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeAlarmHistory(limit: Int): Flow<List<Alarm>> =
        alarmDao.observeAll(limit).map { list -> list.map { it.toDomain() } }

    override fun observeUnacknowledgedCount(): Flow<Int> = alarmDao.observeUnacknowledgedCount()

    override suspend fun acknowledgeAlarm(id: Long, at: Long) = alarmDao.acknowledge(id, at)

    override suspend fun acknowledgeAll(at: Long) = alarmDao.acknowledgeAll(at)

    override suspend fun logCommand(settings: ControlSettings, at: Long, note: String) {
        commandDao.insert(
            ControlCommandEntity(
                timestamp = at, mode = settings.mode.name, manualPowerKw = settings.manualPowerKw,
                peakThresholdKw = settings.peakThresholdKw, socMin = settings.socMin,
                socMax = settings.socMax, note = note
            )
        )
    }

    override suspend fun lastSettings(): ControlSettings? = commandDao.last()?.let {
        ControlSettings(
            mode = runCatching { OperatingMode.valueOf(it.mode) }.getOrDefault(OperatingMode.PEAK_SHAVING),
            manualPowerKw = it.manualPowerKw, peakThresholdKw = it.peakThresholdKw,
            socMin = it.socMin, socMax = it.socMax
        )
    }

    override fun observeCommands(limit: Int): Flow<List<ControlCommand>> =
        commandDao.observeRecent(limit).map { list ->
            list.map {
                ControlCommand(
                    it.id, it.timestamp,
                    runCatching { OperatingMode.valueOf(it.mode) }.getOrDefault(OperatingMode.IDLE),
                    it.manualPowerKw, it.peakThresholdKw, it.socMin, it.socMax, it.note
                )
            }
        }

    override fun observeUnsyncedCount(): Flow<Int> = telemetryDao.observeUnsyncedCount()
}
