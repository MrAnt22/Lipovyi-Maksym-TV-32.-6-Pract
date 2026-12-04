package com.example.batterystorage.rgr.ui

import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.local.TelemetryStats
import com.example.batterystorage.rgr.data.repository.AlarmUpdate
import com.example.batterystorage.rgr.data.repository.ControlCommand
import com.example.batterystorage.rgr.data.repository.EssEngine
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.data.repository.InvalidSettingsException
import com.example.batterystorage.rgr.data.repository.SyncRepository
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSample
import com.example.batterystorage.rgr.domain.SystemSnapshot
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Підміняє Dispatchers.Main тестовим диспетчером (viewModelScope працює на Main). */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = StandardTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

/** Репозиторій у пам'яті на MutableStateFlow — без Room, для швидких тестів ViewModel. */
class FakeEssRepository(units: List<StorageUnit> = emptyList()) : EssRepository {
    val unitsFlow = MutableStateFlow(units)
    val samples = MutableStateFlow<List<SystemSample>>(emptyList())
    val telemetry = MutableStateFlow<List<UnitTelemetry>>(emptyList())
    val alarms = MutableStateFlow<List<Alarm>>(emptyList())
    val commands = MutableStateFlow<List<ControlCommand>>(emptyList())
    val unsynced = MutableStateFlow(0)
    var lastTelemetryQuery: Triple<Int?, Long, Long>? = null

    override fun observeUnits(): Flow<List<StorageUnit>> = unitsFlow
    override suspend fun getUnits() = unitsFlow.value
    override suspend fun ensureUnits(defaults: List<StorageUnit>) { if (unitsFlow.value.isEmpty()) unitsFlow.value = defaults }
    override suspend fun setUnitEnabled(id: Int, enabled: Boolean) {
        unitsFlow.value = unitsFlow.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
    }
    override suspend fun saveSnapshot(snapshot: SystemSnapshot, synced: Boolean) = saveSnapshots(listOf(snapshot), synced)
    override suspend fun saveSnapshots(snapshots: List<SystemSnapshot>, synced: Boolean) {
        telemetry.value = telemetry.value + snapshots.flatMap { it.units }
    }
    override suspend fun lastSampleTime(): Long? = samples.value.lastOrNull()?.timestamp
    override suspend fun lastAverageSoc(): Double? = samples.value.lastOrNull()?.averageSoc
    override suspend fun lastTelemetry(): List<UnitTelemetry> = emptyList()
    override suspend fun prune(before: Long) {}

    override fun observeSamples(from: Long, to: Long) = samples.map { l -> l.filter { it.timestamp in from..to } }
    override fun observeTelemetry(unitId: Int?, from: Long, to: Long, limit: Int): Flow<List<UnitTelemetry>> {
        lastTelemetryQuery = Triple(unitId, from, to)
        return telemetry.map { l ->
            l.filter { (unitId == null || it.unitId == unitId) && it.timestamp in from..to }
                .sortedByDescending { it.timestamp }.take(limit)
        }
    }
    override fun observeTelemetryStats(unitId: Int?, from: Long, to: Long) = observeTelemetry(unitId, from, to, Int.MAX_VALUE).map { l ->
        TelemetryStats(
            l.size, l.minOfOrNull { it.soc }, l.map { it.soc }.average(), l.maxOfOrNull { it.soc },
            l.minOfOrNull { it.temperature }, l.map { it.temperature }.average(), l.maxOfOrNull { it.temperature },
            l.maxOfOrNull { it.cellSpreadMv }
        )
    }

    override suspend fun openAlarmKeys(): Set<String> = emptySet()
    override suspend fun processAlarms(candidates: List<AlarmCandidate>, at: Long) = AlarmUpdate(emptyList(), emptyList())
    override fun observeActiveAlarms() = alarms.map { l -> l.filter { it.isActive || !it.isAcknowledged } }
    override fun observeAlarmHistory(limit: Int) = alarms.map { it.take(limit) }
    override fun observeUnacknowledgedCount() = alarms.map { l -> l.count { !it.isAcknowledged } }
    override suspend fun acknowledgeAlarm(id: Long, at: Long) {
        alarms.value = alarms.value.map { if (it.id == id && it.acknowledgedAt == null) it.copy(acknowledgedAt = at) else it }
    }
    override suspend fun acknowledgeAll(at: Long) {
        alarms.value = alarms.value.map { if (it.acknowledgedAt == null) it.copy(acknowledgedAt = at) else it }
    }

    override suspend fun logCommand(settings: ControlSettings, at: Long, note: String) {
        commands.value = listOf(
            ControlCommand(commands.value.size + 1L, at, settings.mode, settings.manualPowerKw, settings.peakThresholdKw, settings.socMin, settings.socMax, note)
        ) + commands.value
    }
    override suspend fun lastSettings(): ControlSettings? = null
    override fun observeCommands(limit: Int) = commands.map { it.take(limit) }
    override fun observeUnsyncedCount(): Flow<Int> = unsynced
}

/** Рушій-заглушка: стан задається з тесту, команди перевіряються тим самим валідатором. */
class FakeEngine(private val repo: EssRepository? = null) : EssEngine {
    override val snapshot = MutableStateFlow<SystemSnapshot?>(null)
    override val settings = MutableStateFlow(ControlSettings())
    override val running = MutableStateFlow(false)
    val enabledCalls = mutableListOf<Pair<Int, Boolean>>()

    override suspend fun applySettings(newSettings: ControlSettings, note: String): Result<Unit> {
        val e = SettingsValidator.validate(newSettings)
        if (e.isNotEmpty()) return Result.failure(InvalidSettingsException(e))
        settings.value = newSettings
        repo?.logCommand(newSettings, 0, note)
        return Result.success(Unit)
    }
    override suspend fun setUnitEnabled(unitId: Int, enabled: Boolean) {
        enabledCalls += unitId to enabled
        repo?.setUnitEnabled(unitId, enabled)
    }
    override fun setRunning(run: Boolean) { running.value = run }
}

class FakeSync(var result: SyncResult = SyncResult.NothingToSync) : SyncRepository {
    var calls = 0
    override suspend fun syncPending(): SyncResult { calls++; return result }
}
