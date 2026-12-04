package com.example.batterystorage.rgr.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.domain.EssAnalytics
import com.example.batterystorage.rgr.domain.EssKpi
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSample
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class AnalyticsPeriod(val title: String, val hours: Int) {
    H24("24 год", 24), H48("48 год", 48), D7("7 днів", 24 * 7)
}

/** Ресурс стійки: стан здоров'я і прогноз циклів до SoH = 80 %. */
data class UnitHealth(val unit: StorageUnit, val cyclesToEol: Int)

data class AnalyticsUiState(
    val loading: Boolean = true,
    val period: AnalyticsPeriod = AnalyticsPeriod.H24,
    val kpi: EssKpi = EssKpi.EMPTY,
    val chart: List<SystemSample> = emptyList(),
    val health: List<UnitHealth> = emptyList(),
    val showLoad: Boolean = true,
    val showGrid: Boolean = true,
    val showEss: Boolean = true
)

/**
 * Модуль 3 — аналітика: KPI накопичувача (енергія заряду/розряду, ККД циклу,
 * еквівалентні цикли, зниження піку) і дані для графіків. Обчислення виконуються
 * на Dispatchers.Default, а conflate пропускає проміжні значення, якщо розрахунок
 * не встигає за надходженням нових записів.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    private val repository: EssRepository,
    private val clock: () -> Long,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private data class Options(val period: AnalyticsPeriod, val anchor: Long, val load: Boolean, val grid: Boolean, val ess: Boolean)

    private val options = MutableStateFlow(Options(AnalyticsPeriod.H24, clock(), true, true, true))

    val uiState: StateFlow<AnalyticsUiState> = options.flatMapLatest { o ->
        combine(
            repository.observeSamples(o.anchor - o.period.hours * 3_600_000L, Long.MAX_VALUE).conflate(),
            repository.observeUnits()
        ) { samples, units ->
            compute(samples, units, o.period).copy(showLoad = o.load, showGrid = o.grid, showEss = o.ess)
        }.flowOn(computeDispatcher)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsUiState())

    fun selectPeriod(p: AnalyticsPeriod) = options.update { it.copy(period = p, anchor = clock()) }
    fun toggleLoad() = options.update { it.copy(load = !it.load) }
    fun toggleGrid() = options.update { it.copy(grid = !it.grid) }
    fun toggleEss() = options.update { it.copy(ess = !it.ess) }

    companion object {
        const val CHART_POINTS = 144

        fun compute(samples: List<SystemSample>, units: List<StorageUnit>, period: AnalyticsPeriod): AnalyticsUiState {
            val capacity = units.filter { it.enabled }.sumOf { it.usableCapacityKwh }
            return AnalyticsUiState(
                loading = false,
                period = period,
                kpi = EssAnalytics.kpi(samples, capacity),
                chart = EssAnalytics.downsample(samples, CHART_POINTS),
                health = units.map { UnitHealth(it, EssAnalytics.cyclesToEndOfLife(it.stateOfHealth)) }
            )
        }
    }
}
