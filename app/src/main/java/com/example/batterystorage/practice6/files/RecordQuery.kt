package com.example.batterystorage.practice6.files

import com.example.batterystorage.practice4.data.StationStatus
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/** Період аналізу (просунутий рівень). */
enum class Period(val label: String, val hours: Int?) {
    DAY("24 год", 24), WEEK("7 днів", 24 * 7), MONTH("30 днів", 24 * 30), ALL("Увесь час", null)
}

enum class SortField(val label: String) {
    TIME("Дата"), POWER("Потужність"), ENERGY("Енергія"), SOC("SoC"), STATION("Станція"), TYPE("Тип станції")
}

/** Параметри фільтрації та сортування; порожня множина означає «усі». */
data class RecordQuery(
    val period: Period = Period.ALL,
    val types: Set<String> = emptySet(),
    val stationIds: Set<Int> = emptySet(),
    val statuses: Set<StationStatus> = emptySet(),
    val sort: SortField = SortField.TIME,
    val ascending: Boolean = false
)

/** Агрегат за добу: скільки енергії станції прийняли й віддали. */
data class DayBucket(val dayStart: Long, val chargedKwh: Double, val dischargedKwh: Double, val count: Int)

/** Підсумок по станції за обраний період. */
data class StationSummary(
    val stationId: Int, val name: String, val type: String, val records: Int,
    val chargedKwh: Double, val dischargedKwh: Double, val avgSoc: Double, val peakPowerKw: Double, val lastSoc: Int
) {
    /** Ефективність циклу (віддано / прийнято), % — для аналітики. */
    val roundTripPercent: Double? get() = if (chargedKwh > 0) dischargedKwh / chargedKwh * 100 else null
}

/** Чисті функції фільтрації, сортування та агрегації — основа аналітики й графіків. */
object RecordAnalytics {
    private const val HOUR = 3_600_000L

    fun apply(records: List<EnergyRecord>, q: RecordQuery, now: Long): List<EnergyRecord> {
        val from = q.period.hours?.let { now - it * HOUR }
        val filtered = records.filter { r ->
            (from == null || r.timestamp in from..now) &&
                (q.types.isEmpty() || r.stationType in q.types) &&
                (q.stationIds.isEmpty() || r.stationId in q.stationIds) &&
                (q.statuses.isEmpty() || r.status in q.statuses)
        }
        val cmp: Comparator<EnergyRecord> = when (q.sort) {
            SortField.TIME -> compareBy { it.timestamp }
            SortField.POWER -> compareBy<EnergyRecord> { it.powerKw }.thenBy { it.timestamp }
            SortField.ENERGY -> compareBy<EnergyRecord> { it.energyKwh }.thenBy { it.timestamp }
            SortField.SOC -> compareBy<EnergyRecord> { it.socPercent }.thenBy { it.timestamp }
            SortField.STATION -> compareBy<EnergyRecord> { it.stationName }.thenBy { it.timestamp }
            SortField.TYPE -> compareBy<EnergyRecord> { it.stationType }.thenBy { it.stationName }.thenBy { it.timestamp }
        }
        return filtered.sortedWith(if (q.ascending) cmp else cmp.reversed())
    }

    /** Початок доби (00:00) у заданому часовому поясі. */
    fun dayStart(t: Long, tz: TimeZone = TimeZone.getDefault()): Long = Calendar.getInstance(tz).run {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        timeInMillis
    }

    fun byDay(records: List<EnergyRecord>, tz: TimeZone = TimeZone.getDefault()): List<DayBucket> =
        records.groupBy { dayStart(it.timestamp, tz) }.toSortedMap().map { (day, list) ->
            DayBucket(
                day,
                list.filter { it.energyKwh > 0 }.sumOf { it.energyKwh },
                list.filter { it.energyKwh < 0 }.sumOf { -it.energyKwh },
                list.size
            )
        }

    fun byStation(records: List<EnergyRecord>): List<StationSummary> =
        records.groupBy { it.stationId }.map { (id, list) ->
            val sorted = list.sortedBy { it.timestamp }
            StationSummary(
                id, sorted.first().stationName, sorted.first().stationType, list.size,
                list.filter { it.energyKwh > 0 }.sumOf { it.energyKwh },
                list.filter { it.energyKwh < 0 }.sumOf { -it.energyKwh },
                list.map { it.socPercent }.average(),
                list.maxOf { abs(it.powerKw) },
                sorted.last().socPercent
            )
        }.sortedBy { it.stationId }

    /** Наступний вільний id (для нових записів з форми). */
    fun nextId(records: List<EnergyRecord>): Long = (records.maxOfOrNull { it.id } ?: 0L) + 1
}
