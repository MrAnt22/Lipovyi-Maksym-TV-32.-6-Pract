package com.example.batterystorage.rgr.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.repository.EssEngine
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.domain.BatteryPhysics
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.ControlStrategy
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSnapshot
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn

/** Картка стійки на головному екрані. */
data class UnitCardState(
    val unit: StorageUnit,
    val telemetry: UnitTelemetry?,
    val cRate: Double
)

data class DashboardUiState(
    val loading: Boolean = true,
    val timestamp: Long = 0,
    val mode: OperatingMode = OperatingMode.IDLE,
    val averageSoc: Double = 0.0,
    val storedKwh: Double = 0.0,
    val totalCapacityKwh: Double = 0.0,
    val essKw: Double = 0.0,
    val loadKw: Double = 0.0,
    val gridKw: Double = 0.0,
    val setpointKw: Double = 0.0,
    val maxTemperature: Double = 0.0,
    val hoursToLimit: Double? = null,
    val units: List<UnitCardState> = emptyList(),
    val activeAlarms: Int = 0,
    val criticalAlarms: Int = 0,
    val running: Boolean = false,
    val socTrend: List<Float> = emptyList(),
    val gridTrend: List<Float> = emptyList()
)

/**
 * Модуль 1 — моніторинг у реальному часі. Поєднує (combine) кілька реактивних
 * джерел: знімок системи, налаштування, паспорти стійок, активні тривоги і стан циклу.
 */
class DashboardViewModel(
    engine: EssEngine,
    repository: EssRepository
) : ViewModel() {

    /** Ковзне вікно останніх 60 значень SoC і потужності мережі для міні-графіків. */
    private val trends = engine.snapshot.filterNotNull()
        .scan(Pair(emptyList<Float>(), emptyList<Float>())) { acc, s ->
            Pair(
                (acc.first + s.averageSoc.toFloat()).takeLast(TREND_SIZE),
                (acc.second + s.gridKw.toFloat()).takeLast(TREND_SIZE)
            )
        }

    private val alarms = repository.observeActiveAlarms().onStart { emit(emptyList()) }

    val uiState: StateFlow<DashboardUiState> = combine(
        engine.snapshot,
        engine.settings,
        repository.observeUnits(),
        combine(alarms, engine.running, ::Pair),
        trends
    ) { snapshot, settings, units, (activeAlarms, running), trend ->
        build(snapshot, settings, units, activeAlarms, running, trend)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    companion object {
        const val TREND_SIZE = 60

        /** Чиста функція побудови стану екрана — перевіряється юніт-тестом. */
        fun build(
            snapshot: SystemSnapshot?,
            settings: ControlSettings,
            units: List<StorageUnit>,
            alarms: List<Alarm>,
            running: Boolean,
            trend: Pair<List<Float>, List<Float>>
        ): DashboardUiState {
            val byId = snapshot?.units?.associateBy { it.unitId }.orEmpty()
            val cards = units.map { u ->
                val t = byId[u.id]
                UnitCardState(u, t, if (t != null) BatteryPhysics.cRate(t.powerKw, u) else 0.0)
            }
            val active = alarms.filter { it.isActive || !it.isAcknowledged }
            if (snapshot == null) {
                return DashboardUiState(
                    loading = true, units = cards, running = running,
                    activeAlarms = active.size, criticalAlarms = active.count { it.severity == Severity.CRITICAL }
                )
            }
            return DashboardUiState(
                loading = false,
                timestamp = snapshot.timestamp,
                mode = snapshot.mode,
                averageSoc = snapshot.averageSoc,
                storedKwh = snapshot.storedEnergyKwh,
                totalCapacityKwh = snapshot.totalCapacityKwh,
                essKw = snapshot.acPowerKw,
                loadKw = snapshot.loadKw,
                gridKw = snapshot.gridKw,
                setpointKw = snapshot.setpointKw,
                maxTemperature = snapshot.maxTemperature,
                hoursToLimit = ControlStrategy.hoursToLimit(snapshot, settings),
                units = cards,
                activeAlarms = active.size,
                criticalAlarms = active.count { it.severity == Severity.CRITICAL },
                running = running,
                socTrend = trend.first,
                gridTrend = trend.second
            )
        }
    }
}
