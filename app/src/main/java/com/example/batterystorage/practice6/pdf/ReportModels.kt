package com.example.batterystorage.practice6.pdf

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.files.DayBucket
import com.example.batterystorage.practice6.files.EnergyRecord
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordAnalytics
import com.example.batterystorage.practice6.files.RecordQuery
import com.example.batterystorage.practice6.files.StationCatalog
import com.example.batterystorage.practice6.files.StationSummary

/** Розділи звіту, які користувач вмикає на просунутому рівні. */
enum class ReportSection(val title: String) {
    SUMMARY("Зведені показники"),
    STATIONS("Стан станцій"),
    CHARTS("Графіки та діаграми"),
    DAILY("Добовий енергообмін"),
    ALERTS("Попередження та рекомендації"),
    METHODOLOGY("Пояснення показників")
}

/** Звідки брати дані: файли заняття №22 або демо-генератор. */
enum class DataSource(val label: String) { JSON_FILE("JSON (№22)"), CSV_FILE("CSV (№22)"), DEMO("Демо-дані") }

/** Рівень складності визначає склад документа. */
enum class ReportLevel { BASIC, MEDIUM, ADVANCED }

/** Параметри звіту, отримані від користувача (форма просунутого рівня). */
data class ReportRequest(
    val title: String = "Звіт про стан системи накопичення енергії",
    val author: String = "",
    val organization: String = "Оператор BESS «Київщина»",
    val comment: String = "",
    val period: Period = Period.WEEK,
    val stationIds: Set<Int> = emptySet(),
    val sections: Set<ReportSection> = ReportSection.entries.toSet(),
    val source: DataSource = DataSource.JSON_FILE,
    val titlePage: Boolean = true,
    val level: ReportLevel = ReportLevel.ADVANCED
)

enum class AlertLevel(val label: String) { INFO("Інфо"), WARNING("Увага"), CRITICAL("Критично") }
data class ReportAlert(val level: AlertLevel, val station: String, val text: String)

/** Підготовлені для документа дані (без Android — тестуються на JVM). */
data class ReportData(
    val request: ReportRequest,
    val generatedAt: Long,
    val records: List<EnergyRecord>,
    val stations: List<StationSummary>,
    val days: List<DayBucket>,
    val statusShare: Map<StationStatus, Int>,
    val alerts: List<ReportAlert>,
    val usedDemoData: Boolean
) {
    val chargedMwh get() = days.sumOf { it.chargedKwh } / 1000
    val dischargedMwh get() = days.sumOf { it.dischargedKwh } / 1000
    val averageSoc get() = if (records.isEmpty()) 0.0 else records.map { it.socPercent }.average()
    val peakPowerMw get() = (records.maxOfOrNull { kotlin.math.abs(it.powerKw) } ?: 0.0) / 1000
}

/** Перетворює журнал показників на дані звіту: фільтр періоду/станцій, агрегати, попередження. */
object ReportDataBuilder {
    fun build(all: List<EnergyRecord>, req: ReportRequest, now: Long, usedDemo: Boolean): ReportData {
        val records = RecordAnalytics.apply(all, RecordQuery(period = req.period, stationIds = req.stationIds), now).sortedBy { it.timestamp }
        val stations = RecordAnalytics.byStation(records)
        val days = RecordAnalytics.byDay(records)
        val share = StationStatus.entries.associateWith { s -> records.count { it.status == s } }.filterValues { it > 0 }
        return ReportData(req, now, records, stations, days, share, alerts(records, stations), usedDemo)
    }

    /** Правила попереджень для оператора BESS. */
    fun alerts(records: List<EnergyRecord>, stations: List<StationSummary>): List<ReportAlert> {
        val out = ArrayList<ReportAlert>()
        stations.forEach { s ->
            if (s.lastSoc < 20) out += ReportAlert(AlertLevel.CRITICAL, s.name, "Низький заряд ${s.lastSoc} % — обмежити розряд, запланувати заряджання в нічний тариф.")
            else if (s.lastSoc > 95) out += ReportAlert(AlertLevel.INFO, s.name, "Заряд ${s.lastSoc} % — станція готова до покриття пікового навантаження.")
            val maxT = records.filter { it.stationId == s.stationId }.mapNotNull { it.temperatureC }.maxOrNull()
            if (maxT != null && maxT > 35) out += ReportAlert(AlertLevel.WARNING, s.name, "Температура досягала ${"%.1f".format(maxT)} °C — перевірити систему охолодження.")
            val rt = s.roundTripPercent
            if (rt != null && s.chargedKwh > 1000 && rt < 70) out += ReportAlert(AlertLevel.WARNING, s.name, "Низьке співвідношення віддано/прийнято (${rt.toInt()} %) — можливі втрати або накопичення заряду.")
        }
        records.filter { it.status == StationStatus.MAINTENANCE }.map { it.stationName }.distinct().forEach {
            out += ReportAlert(AlertLevel.INFO, it, "Станція перебувала на технічному обслуговуванні у звітному періоді.")
        }
        if (out.isEmpty()) out += ReportAlert(AlertLevel.INFO, "Усі станції", "Відхилень від нормальних режимів не виявлено.")
        return out.sortedBy { -it.level.ordinal }
    }

    fun stationNames(ids: Set<Int>): String =
        if (ids.isEmpty()) "усі станції (${StationCatalog.stations.size})" else ids.sorted().mapNotNull { StationCatalog.byId(it)?.name }.joinToString()
}

/**
 * Розбиття рядків таблиці на сторінки: [heights] — висоти рядків,
 * [firstAvailable] — місце, що лишилось на поточній сторінці, [pageAvailable] —
 * місце на новій сторінці (з урахуванням повтору заголовка таблиці).
 * Повертає діапазони індексів рядків для кожного фрагмента таблиці.
 * Чиста функція — перевіряється юніт-тестами.
 */
object TablePaginator {
    fun split(heights: List<Float>, firstAvailable: Float, pageAvailable: Float): List<IntRange> {
        val chunks = ArrayList<IntRange>()
        var start = 0
        var free = firstAvailable
        var i = 0
        while (i < heights.size) {
            if (heights[i] > free && i > start) {
                chunks += start until i; start = i; free = pageAvailable; continue
            }
            if (heights[i] > free && i == start && free < pageAvailable) {
                // навіть перший рядок не влазить у залишок — переходимо на нову сторінку
                if (start == 0 && chunks.isEmpty()) chunks += IntRange.EMPTY
                free = pageAvailable; continue
            }
            free -= heights[i]; i++
        }
        if (start < heights.size) chunks += start until heights.size
        return chunks
    }
}
