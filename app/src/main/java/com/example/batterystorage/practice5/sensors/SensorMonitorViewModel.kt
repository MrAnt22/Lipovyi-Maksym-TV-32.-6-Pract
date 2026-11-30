package com.example.batterystorage.practice5.sensors

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Спільні порогові значення: їх задає панель №17, а використовує монітор сповіщень №18. */
object ThresholdStore {
    private val _thresholds = MutableStateFlow(SensorKind.entries.associateWith { it.defaultThreshold })
    val thresholds: StateFlow<Map<SensorKind, Float>> = _thresholds.asStateFlow()

    fun set(kind: SensorKind, value: Float) = _thresholds.update { it + (kind to value) }
    fun reset() { _thresholds.value = SensorKind.entries.associateWith { it.defaultThreshold } }
}

// ---------- Стани екрана ----------

/** Базовий рівень: історія одного сенсора. */
data class BasicSensorState(
    val kind: SensorKind = SensorKind.BATTERY_TEMPERATURE,
    val running: Boolean = false,
    val history: List<SensorReading> = emptyList(),
    val rejected: Int = 0
) {
    val current: SensorReading? get() = history.firstOrNull()
    val min: Float? get() = history.minOfOrNull { it.value }
    val max: Float? get() = history.maxOfOrNull { it.value }
    val avg: Float? get() = if (history.isEmpty()) null else history.map { it.value }.average().toFloat()
}

enum class RangeFilter(val label: String) { ALL("Усі"), EXCEEDED("Перевищення"), NORMAL("Норма") }

enum class SortMode(val label: String) { TIME("Час ↓"), SENSOR("Сенсор"), VALUE("Критичність ↓") }

/** Рядок таблиці журналу на просунутому рівні. */
data class LogRow(val reading: SensorReading, val threshold: Float) {
    val exceeded: Boolean get() = reading.kind.exceeds(reading.value, threshold)

    /** Відношення до порогу: > 1 — поріг порушено (для «нижче порогу» — навпаки). */
    val severity: Float
        get() = if (reading.kind.alertBelow) threshold / reading.value.coerceAtLeast(0.01f)
        else kotlin.math.abs(reading.value) / threshold
}

/** Просунутий рівень: інтерактивна панель. */
data class PanelState(
    val available: List<SensorKind> = SensorKind.entries,
    val enabled: Set<SensorKind> = SensorKind.entries.toSet(),
    val thresholds: Map<SensorKind, Float> = SensorKind.entries.associateWith { it.defaultThreshold },
    val latest: Map<SensorKind, SensorReading> = emptyMap(),
    val group: SensorGroup? = null,
    val range: RangeFilter = RangeFilter.ALL,
    val sort: SortMode = SortMode.TIME,
    val rows: List<LogRow> = emptyList(),
    val totalLogged: Int = 0
) {
    /** Сенсори, що зараз порушують поріг. */
    val alerts: List<SensorReading>
        get() = enabled.mapNotNull { latest[it] }
            .filter { it.kind.exceeds(it.value, thresholds.getValue(it.kind)) }
}

/**
 * ViewModel практичного заняття №17.
 * Усі дані віддаються як StateFlow, тому Compose автоматично перемальовує
 * інтерфейс при кожному новому показнику («реактивне» оновлення).
 */
class SensorMonitorViewModel(app: Application) : AndroidViewModel(app) {

    private val source = SensorHub.source(app)

    // ---------- Базовий рівень: один сенсор (температура акумулятора) ----------
    private val _basic = MutableStateFlow(BasicSensorState())
    val basic: StateFlow<BasicSensorState> = _basic.asStateFlow()
    private var basicJob: Job? = null

    fun toggleBasic() {
        if (basicJob?.isActive == true) {
            basicJob?.cancel()                     // скасування корутини = відписка від сенсора
            _basic.update { it.copy(running = false) }
            return
        }
        _basic.update { it.copy(running = true) }
        basicJob = viewModelScope.launch {
            source.readings(SensorKind.BATTERY_TEMPERATURE).collect { value ->
                _basic.update { s ->
                    if (!s.kind.isValid(value)) s.copy(rejected = s.rejected + 1) // базова перевірка
                    else s.copy(history = (listOf(SensorReading(s.kind, value)) + s.history).take(15))
                }
            }
        }
    }

    // ---------- Середній рівень: кілька сенсорів одночасно ----------
    /** Останні показники всіх сенсорів (спільний гарячий потік SensorHub). */
    val latest: StateFlow<Map<SensorKind, SensorReading>> = SensorHub.latest(app)

    private val _history = MutableStateFlow<Map<SensorKind, List<Float>>>(emptyMap())
    /** Короткі історії (до 40 точок) для міні-графіків у картках. */
    val history: StateFlow<Map<SensorKind, List<Float>>> = _history.asStateFlow()

    private val _log = MutableStateFlow<List<SensorReading>>(emptyList())

    init {
        viewModelScope.launch {
            var lastSeen = emptyMap<SensorKind, Long>()
            latest.collect { map ->
                val fresh = map.values.filter { lastSeen[it.kind] != it.timestamp }
                lastSeen = map.mapValues { it.value.timestamp }
                if (fresh.isEmpty()) return@collect
                _history.update { h ->
                    h + fresh.associate { r -> r.kind to ((h[r.kind] ?: emptyList()) + r.value).takeLast(40) }
                }
                _log.update { (fresh + it).take(200) }   // журнал для таблиці (до 200 записів)
            }
        }
    }

    // ---------- Просунутий рівень: вибір сенсорів, пороги, фільтр, сортування ----------
    private val enabled = MutableStateFlow(SensorKind.entries.toSet())
    private val group = MutableStateFlow<SensorGroup?>(null)
    private val range = MutableStateFlow(RangeFilter.ALL)
    private val sort = MutableStateFlow(SortMode.TIME)

    private data class Filters(
        val enabled: Set<SensorKind>, val group: SensorGroup?,
        val range: RangeFilter, val sort: SortMode
    )

    private val filters = combine(enabled, group, range, sort) { e, g, r, s -> Filters(e, g, r, s) }

    /** combine перераховує таблицю при зміні будь-якого критерію або нових даних. */
    val panel: StateFlow<PanelState> = combine(
        filters, ThresholdStore.thresholds, latest, _log
    ) { f, thresholds, latestMap, log ->
        buildPanel(
            available = SensorKind.entries.filter { source.isAvailable(it) },
            enabled = f.enabled, thresholds = thresholds, latest = latestMap,
            group = f.group, range = f.range, sort = f.sort, log = log
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PanelState())

    fun toggleSensor(kind: SensorKind) = enabled.update { if (kind in it) it - kind else it + kind }
    fun setThreshold(kind: SensorKind, value: Float) = ThresholdStore.set(kind, value)
    fun setGroup(g: SensorGroup?) { group.value = g }
    fun setRange(r: RangeFilter) { range.value = r }
    fun setSort(s: SortMode) { sort.value = s }
    fun resetPanel() {
        enabled.value = SensorKind.entries.toSet(); group.value = null
        range.value = RangeFilter.ALL; sort.value = SortMode.TIME; ThresholdStore.reset()
    }

    companion object {
        /** Чиста функція побудови стану панелі — легко перевіряється юніт-тестом. */
        fun buildPanel(
            available: List<SensorKind>,
            enabled: Set<SensorKind>,
            thresholds: Map<SensorKind, Float>,
            latest: Map<SensorKind, SensorReading>,
            group: SensorGroup?,
            range: RangeFilter,
            sort: SortMode,
            log: List<SensorReading>
        ): PanelState {
            val rows = log
                .filter { it.kind in enabled && it.kind in available }
                .filter { group == null || it.kind.group == group }
                .map { LogRow(it, thresholds.getValue(it.kind)) }
                .filter {
                    when (range) {
                        RangeFilter.ALL -> true
                        RangeFilter.EXCEEDED -> it.exceeded
                        RangeFilter.NORMAL -> !it.exceeded
                    }
                }
                .let { list ->
                    when (sort) {
                        SortMode.TIME -> list.sortedByDescending { it.reading.timestamp }
                        SortMode.SENSOR -> list.sortedWith(
                            compareBy<LogRow> { it.reading.kind.ordinal }
                                .thenByDescending { it.reading.timestamp }
                        )
                        // Одиниці різні, тому сортуємо за відношенням до порогу (критичністю)
                        SortMode.VALUE -> list.sortedByDescending { it.severity }
                    }
                }
            return PanelState(
                available = available, enabled = enabled, thresholds = thresholds,
                latest = latest, group = group, range = range, sort = sort,
                rows = rows, totalLogged = log.size
            )
        }
    }
}
