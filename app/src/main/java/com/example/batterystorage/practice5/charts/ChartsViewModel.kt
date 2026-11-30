package com.example.batterystorage.practice5.charts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class BarGrouping(val label: String) { STATION("За станціями"), TECHNOLOGY("За технологією") }

/** Стан комбінованого графіка просунутого рівня. */
data class CombinedState(
    val interval: ChartInterval = ChartInterval.DAY,
    val bars: List<EnergyPoint> = emptyList(),
    val trend: List<EnergyPoint> = emptyList(),
    val stats: SeriesStats = SeriesStats(0f, 0f, null, null),
    val showBars: Boolean = true,
    val showLine: Boolean = true,
    val showAverage: Boolean = true,
    val zoom: Float = 1f
)

/**
 * ViewModel практичного заняття №19. Дані для графіків — у StateFlow:
 * коли значення змінюються, Compose викликає update у AndroidView і графік
 * перемальовується («реактивне» оновлення графіків).
 */
class ChartsViewModel : ViewModel() {

    // ---------- Базовий: «живий» лінійний графік потужності ----------
    private val rnd = Random(42)
    private val _live = MutableStateFlow(initialLive())
    val live: StateFlow<List<EnergyPoint>> = _live.asStateFlow()
    private val _liveRunning = MutableStateFlow(false)
    val liveRunning: StateFlow<Boolean> = _liveRunning.asStateFlow()
    private var liveJob: Job? = null

    private fun initialLive(): List<EnergyPoint> {
        val now = System.currentTimeMillis()
        return (29 downTo 0).map { i ->
            val t = now - i * LIVE_STEP_MS
            EnergyPoint(t, EnergyRepository.instantPower(t, rnd))
        }
    }

    fun toggleLive() {
        if (liveJob?.isActive == true) { liveJob?.cancel(); _liveRunning.value = false; return }
        _liveRunning.value = true
        liveJob = viewModelScope.launch {
            while (isActive) {
                delay(LIVE_STEP_MS)
                val t = System.currentTimeMillis()
                // нова точка додається в кінець, найстаріша відкидається (вікно 30 точок)
                _live.update { (it + EnergyPoint(t, EnergyRepository.instantPower(t, rnd))).takeLast(30) }
            }
        }
    }

    // ---------- Середній: стовпчикова діаграма з підказками ----------
    private val _grouping = MutableStateFlow(BarGrouping.STATION)
    val grouping: StateFlow<BarGrouping> = _grouping.asStateFlow()
    val bars: StateFlow<List<BarItem>> = _grouping.map {
        if (it == BarGrouping.STATION) EnergyRepository.byStation() else EnergyRepository.byTechnology()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EnergyRepository.byStation())

    private val _selectedBar = MutableStateFlow<Int?>(null)
    val selectedBar: StateFlow<Int?> = _selectedBar.asStateFlow()

    fun setGrouping(g: BarGrouping) { _grouping.value = g; _selectedBar.value = null }
    fun selectBar(index: Int?) { _selectedBar.value = index }

    // ---------- Просунутий: лінія + стовпчики, інтервали, масштаб ----------
    private val interval = MutableStateFlow(ChartInterval.DAY)
    private val options = MutableStateFlow(CombinedState())

    val combined: StateFlow<CombinedState> = combine(interval, options) { iv, opt ->
        val series = EnergyRepository.series(iv)
        opt.copy(
            interval = iv,
            bars = series,
            trend = EnergyRepository.movingAverage(series, window = if (iv == ChartInterval.DAY) 3 else 4),
            stats = SeriesStats.of(series)
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CombinedState())

    fun setInterval(i: ChartInterval) { interval.value = i; options.update { it.copy(zoom = 1f) } }
    fun toggleBars() = options.update { if (it.showBars && !it.showLine) it else it.copy(showBars = !it.showBars) }
    fun toggleLine() = options.update { if (it.showLine && !it.showBars) it else it.copy(showLine = !it.showLine) }
    fun toggleAverage() = options.update { it.copy(showAverage = !it.showAverage) }
    fun zoomIn() = options.update { it.copy(zoom = (it.zoom * 1.5f).coerceAtMost(8f)) }
    fun zoomOut() = options.update { it.copy(zoom = (it.zoom / 1.5f).coerceAtLeast(1f)) }
    fun resetZoom() = options.update { it.copy(zoom = 1f) }

    companion object { const val LIVE_STEP_MS = 2000L }
}
