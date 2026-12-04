package com.example.batterystorage.rgr.ui.unit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.local.TelemetryStats
import com.example.batterystorage.rgr.data.repository.EssEngine
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.domain.BatteryPhysics
import com.example.batterystorage.rgr.domain.EssAnalytics
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class UnitDetailUiState(
    val unit: StorageUnit? = null,
    val latest: UnitTelemetry? = null,
    val cRate: Double = 0.0,
    val ocvCell: Double = 0.0,
    val cyclesToEol: Int = 0,
    val history: List<UnitTelemetry> = emptyList(),   // у хронологічному порядку
    val stats: TelemetryStats? = null
)

/** Детальний екран стійки (маршрут unit/{unitId}): паспорт, поточні показники і графіки за 24 год. */
class UnitDetailViewModel(
    private val unitId: Int,
    engine: EssEngine,
    repository: EssRepository,
    clock: () -> Long
) : ViewModel() {

    private val from = clock() - 24 * 3_600_000L

    val uiState: StateFlow<UnitDetailUiState> = combine(
        repository.observeUnits().map { list -> list.firstOrNull { it.id == unitId } },
        engine.snapshot.map { s -> s?.units?.firstOrNull { it.unitId == unitId } },
        repository.observeTelemetry(unitId, from, Long.MAX_VALUE, 24 * 60 * 2),
        repository.observeTelemetryStats(unitId, from, Long.MAX_VALUE)
    ) { unit, latest, history, stats ->
        UnitDetailUiState(
            unit = unit,
            latest = latest ?: history.firstOrNull(),
            cRate = if (unit != null && latest != null) BatteryPhysics.cRate(latest.powerKw, unit) else 0.0,
            ocvCell = BatteryPhysics.cellOcv((latest ?: history.firstOrNull())?.soc ?: 0.0),
            cyclesToEol = unit?.let { EssAnalytics.cyclesToEndOfLife(it.stateOfHealth) } ?: 0,
            history = thin(history.reversed(), 160),
            stats = stats
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitDetailUiState())

    companion object {
        /** Проріджування ряду до [max] точок (кожна n-та) для швидкого малювання. */
        fun <T> thin(list: List<T>, max: Int): List<T> {
            if (list.size <= max) return list
            val step = list.size.toDouble() / max
            return (0 until max).map { list[(it * step).toInt()] }
        }
    }
}
