package com.example.batterystorage.rgr.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.local.TelemetryStats
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.UnitTelemetry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class HistoryPeriod(val title: String, val hours: Int) {
    H1("1 год", 1), H6("6 год", 6), H24("24 год", 24), H48("48 год", 48)
}

/** Фільтр запису: «усі», «лише з відхиленнями» (T ≥ 38 °C або розкид ≥ 35 мВ). */
enum class RecordFilter(val title: String) { ALL("Усі"), ANOMALIES("Відхилення") }

data class HistoryFilter(
    val unitId: Int? = null,
    val period: HistoryPeriod = HistoryPeriod.H6,
    val records: RecordFilter = RecordFilter.ALL,
    val anchor: Long = 0
)

data class HistoryUiState(
    val loading: Boolean = true,
    val filter: HistoryFilter = HistoryFilter(),
    val units: List<StorageUnit> = emptyList(),
    val rows: List<UnitTelemetry> = emptyList(),
    val stats: TelemetryStats? = null,
    val error: String? = null
)

/**
 * Модуль 2 — журнал вимірювань із Room. Кожна зміна фільтра перезапускає запит
 * (flatMapLatest скасовує попередню підписку), а сам запит повертає Flow,
 * тож нові записи з'являються в списку автоматично.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: EssRepository,
    private val clock: () -> Long
) : ViewModel() {

    private val filter = MutableStateFlow(HistoryFilter(anchor = clock()))

    val uiState: StateFlow<HistoryUiState> = filter.flatMapLatest { f ->
        val from = f.anchor - f.period.hours * HOUR
        combine(
            repository.observeTelemetry(f.unitId, from, Long.MAX_VALUE, ROW_LIMIT),
            repository.observeTelemetryStats(f.unitId, from, Long.MAX_VALUE),
            repository.observeUnits()
        ) { rows, stats, units ->
            HistoryUiState(
                loading = false, filter = f, units = units,
                rows = applyRecordFilter(rows, f.records), stats = stats
            )
        }.onStart { emit(HistoryUiState(loading = true, filter = f)) }
    }.catch { e -> emit(HistoryUiState(loading = false, error = e.message ?: "Помилка читання бази даних")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun selectUnit(unitId: Int?) = filter.update { it.copy(unitId = unitId, anchor = clock()) }
    fun selectPeriod(period: HistoryPeriod) = filter.update { it.copy(period = period, anchor = clock()) }
    fun selectRecords(records: RecordFilter) = filter.update { it.copy(records = records) }
    fun refresh() = filter.update { it.copy(anchor = clock()) }

    companion object {
        const val HOUR = 3_600_000L
        const val ROW_LIMIT = 300
        const val ANOMALY_TEMP = 38.0
        const val ANOMALY_SPREAD_MV = 35.0

        fun isAnomaly(t: UnitTelemetry) = t.temperature >= ANOMALY_TEMP || t.cellSpreadMv >= ANOMALY_SPREAD_MV

        fun applyRecordFilter(rows: List<UnitTelemetry>, f: RecordFilter) =
            if (f == RecordFilter.ANOMALIES) rows.filter(::isAnomaly) else rows
    }
}

/** Експорт вибірки у CSV (роздільник «;», як у Excel з українською локаллю). */
fun List<UnitTelemetry>.toCsv(): String = buildString {
    appendLine("unit;timestamp;soc;voltage;current;power_kw;temperature;cell_max;cell_min")
    this@toCsv.forEach {
        appendLine("${it.unitId};${it.timestamp};${it.soc};${it.voltage};${it.current};${it.powerKw};${it.temperature};${it.cellMaxV};${it.cellMinV}")
    }
}
