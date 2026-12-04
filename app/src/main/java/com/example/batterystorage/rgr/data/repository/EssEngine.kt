package com.example.batterystorage.rgr.data.repository

import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.AlarmEvaluator
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Помилка перевірки налаштувань: поле → повідомлення. */
class InvalidSettingsException(val errors: Map<String, String>) : IllegalArgumentException(errors.values.joinToString("; "))

/**
 * Джерело «живих» даних для екранів моніторингу і точка прийому команд керування.
 * ViewModel працюють лише з цим інтерфейсом, тому реальний обмін із контролером
 * (Modbus/MQTT) можна підключити без змін в інтерфейсі користувача.
 */
interface EssEngine {
    val snapshot: StateFlow<SystemSnapshot?>
    val settings: StateFlow<ControlSettings>
    val running: StateFlow<Boolean>
    suspend fun applySettings(newSettings: ControlSettings, note: String): Result<Unit>
    suspend fun setUnitEnabled(unitId: Int, enabled: Boolean)
    fun setRunning(run: Boolean)
}

/**
 * Реалізація на основі імітатора [EssSimulator].
 * Один такт = [stepMinutes] модельного часу; такти виконуються кожні [tickMs] мс,
 * тобто модельний час іде у 60 разів швидше за реальний — добовий цикл видно за 24 хв.
 * На кожному такті: розрахунок знімка → запис у Room → перевірка тривог.
 */
class SimulatedEssEngine(
    private val repository: EssRepository,
    private val scope: CoroutineScope,
    private val defaultUnits: List<StorageUnit> = EssSimulator.DEFAULT_UNITS,
    private val now: () -> Long = System::currentTimeMillis,
    private val stepMinutes: Double = 1.0,
    private val tickMs: Long = 1_000,
    private val seedHours: Int = 48,
    private val seedStepMinutes: Int = 5,
    private val retentionHours: Int = 24 * 7,
    private val initialSoc: Double = 55.0,
    private val loadScale: Double = 1.0,
    private val baseSettings: ControlSettings = ControlSettings(),
    private val onAlarmsRaised: suspend (List<AlarmCandidate>) -> Unit = {}
) : EssEngine {

    private val _snapshot = MutableStateFlow<SystemSnapshot?>(null)
    override val snapshot: StateFlow<SystemSnapshot?> = _snapshot.asStateFlow()

    private val _settings = MutableStateFlow(baseSettings)
    override val settings: StateFlow<ControlSettings> = _settings.asStateFlow()

    private val _running = MutableStateFlow(false)
    override val running: StateFlow<Boolean> = _running.asStateFlow()

    private val mutex = Mutex()
    private var simulator: EssSimulator? = null
    private var simTime = 0L
    private var ticks = 0L
    private var loop: Job? = null

    private val stepMs get() = (stepMinutes * 60_000).toLong()

    /** Ініціалізація: паспорти стійок, відновлення налаштувань і стану, генерація історії. */
    suspend fun initialize() = mutex.withLock {
        if (simulator != null) return@withLock
        repository.ensureUnits(defaultUnits)
        val units = repository.getUnits()
        // Режим і уставки — з журналу команд, межі обладнання — з паспорта об'єкта
        repository.lastSettings()?.let {
            _settings.value = it.copy(maxChargeKw = baseSettings.maxChargeKw, maxDischargeKw = baseSettings.maxDischargeKw)
        }

        val lastTime = repository.lastSampleTime()
        if (lastTime == null) {
            val sim = EssSimulator(units, initialSoc = units.associate { it.id to initialSoc }, loadScale = loadScale)
            val step = seedStepMinutes * 60_000L
            var t = (now() - seedHours * 3_600_000L) / step * step
            val end = now()
            val batch = mutableListOf<SystemSnapshot>()
            while (t <= end) {
                val snap = sim.step(t, seedStepMinutes / 60.0, _settings.value)
                batch += snap
                val candidates = AlarmEvaluator.evaluate(snap, _settings.value, openKeys = repository.openAlarmKeys())
                repository.processAlarms(candidates, t)
                if (batch.size >= 96) { repository.saveSnapshots(batch.toList(), synced = true); batch.clear() }
                t += step
            }
            if (batch.isNotEmpty()) repository.saveSnapshots(batch, synced = true)
            simulator = sim
            simTime = t
            _snapshot.value = sim.step(t, 0.0, _settings.value)
        } else {
            val last = repository.lastTelemetry()
            simulator = EssSimulator(
                units,
                initialSoc = last.associate { it.unitId to it.soc }.ifEmpty { units.associate { it.id to 55.0 } },
                initialTemp = last.associate { it.unitId to it.temperature }.ifEmpty { units.associate { it.id to 25.0 } },
                loadScale = loadScale
            )
            simTime = lastTime + stepMs
        }
    }

    /** Один такт моделювання; повертає знімок. Використовується циклом і тестами. */
    suspend fun tick(): SystemSnapshot = mutex.withLock {
        val sim = checkNotNull(simulator) { "initialize() не викликано" }
        val snap = sim.step(simTime, stepMinutes / 60.0, _settings.value)
        repository.saveSnapshot(snap)
        val candidates = AlarmEvaluator.evaluate(snap, _settings.value, openKeys = repository.openAlarmKeys())
        val update = repository.processAlarms(candidates, snap.timestamp)
        if (update.raised.isNotEmpty()) onAlarmsRaised(update.raised)
        _snapshot.value = snap
        simTime += stepMs
        if (++ticks % 600 == 0L) repository.prune(simTime - retentionHours * 3_600_000L)
        snap
    }

    override fun setRunning(run: Boolean) {
        if (run == _running.value) return
        _running.value = run
        if (run) {
            loop = scope.launch {
                initialize()
                while (isActive && _running.value) {
                    tick()
                    delay(tickMs)
                }
            }
        } else {
            loop?.cancel()
            loop = null
        }
    }

    override suspend fun applySettings(newSettings: ControlSettings, note: String): Result<Unit> {
        val errors = SettingsValidator.validate(newSettings)
        if (errors.isNotEmpty()) return Result.failure(InvalidSettingsException(errors))
        _settings.value = newSettings
        repository.logCommand(newSettings, if (simTime > 0) simTime else now(), note)
        return Result.success(Unit)
    }

    override suspend fun setUnitEnabled(unitId: Int, enabled: Boolean) {
        repository.setUnitEnabled(unitId, enabled)
        mutex.withLock {
            val sim = simulator ?: return@withLock
            val units = sim.units.map { if (it.id == unitId) it.copy(enabled = enabled) else it }
            simulator = EssSimulator(
                units,
                initialSoc = units.associate { it.id to sim.socOf(it.id) },
                initialTemp = units.associate { it.id to sim.temperatureOf(it.id) },
                loadScale = loadScale
            )
        }
    }
}
