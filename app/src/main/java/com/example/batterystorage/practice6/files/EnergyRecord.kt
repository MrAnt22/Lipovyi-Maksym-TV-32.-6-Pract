package com.example.batterystorage.practice6.files

import com.example.batterystorage.practice4.data.StationRepository
import com.example.batterystorage.practice4.data.StationStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Внутрішня модель даних заняття №22: один вимір енергообміну станції
 * накопичення енергії (варіант 10 — Battery Storage).
 *
 * Знак потужності й енергії: «+» — станція заряджається (бере енергію з мережі),
 * «−» — розряджається (віддає енергію в мережу).
 */
data class EnergyRecord(
    val id: Long,
    val stationId: Int,
    val stationName: String,
    val stationType: String,
    val timestamp: Long,
    val powerKw: Double,
    val energyKwh: Double,
    val socPercent: Int,
    val status: StationStatus,
    val temperatureC: Double? = null,
    val note: String = ""
)

/** Помилка розбору: номер рядка (CSV) або шлях до елемента (JSON) і опис. */
data class ParseError(val location: String, val message: String) {
    override fun toString() = "$location: $message"
}

/** Результат читання файлу: коректні записи + список помилок (некоректні записи пропускаються). */
data class ParseResult(val records: List<EnergyRecord>, val errors: List<ParseError>)

/** Довідник станцій для форми введення (беремо з практичної №4). */
object StationCatalog {
    val stations = (1..8).mapNotNull { StationRepository.byId(it) }
    val types: List<String> get() = stations.map { it.type }.distinct()
    fun byId(id: Int) = stations.firstOrNull { it.id == id }
}

/** Формати дат: ISO-8601 у файлах (UTC), людський формат — у формі та списках. */
object DateFormats {
    private const val ISO = "yyyy-MM-dd'T'HH:mm:ss'Z'"
    private const val HUMAN = "dd.MM.yyyy HH:mm"

    fun iso(millis: Long): String = SimpleDateFormat(ISO, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))
    fun parseIso(s: String): Long? = runCatching {
        SimpleDateFormat(ISO, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }.parse(s.trim())?.time
    }.getOrNull()

    fun human(millis: Long, tz: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat(HUMAN, Locale("uk", "UA")).apply { timeZone = tz }.format(Date(millis))

    fun parseHuman(s: String, tz: TimeZone = TimeZone.getDefault()): Long? = runCatching {
        SimpleDateFormat(HUMAN, Locale("uk", "UA")).apply { timeZone = tz; isLenient = false }.parse(s.trim())?.time
    }.getOrNull()
}

/**
 * Генератор демонстраційних даних: для кожної станції — запис кожні [stepHours] год.
 * Профіль типовий для BESS: вночі (дешева енергія) заряд, у пікові години — розряд.
 */
object EnergyDemoData {
    private const val HOUR = 3_600_000L

    fun generate(now: Long, days: Int = 30, stepHours: Int = 6, seed: Int = 10): List<EnergyRecord> {
        val rnd = Random(seed)
        val start = now - days * 24 * HOUR
        var id = 1L
        val out = ArrayList<EnergyRecord>()
        StationCatalog.stations.forEach { st ->
            var soc = st.chargePercent.toDouble()
            var t = start + st.id * 17 * 60_000L
            while (t <= now) {
                val hour = ((t / HOUR) % 24).toInt()
                val maintenance = st.status == StationStatus.MAINTENANCE && t > now - 3 * 24 * HOUR
                val wave = sin((hour - 3 + st.id) / 24.0 * 2 * PI)   // >0 вночі/зранку, <0 увечері; фаза трохи різна для станцій
                var power = if (maintenance) 0.0 else st.powerKw * (0.16 * wave + (rnd.nextDouble() - 0.5) * 0.12)
                val capacity = st.powerKw * 4.0                      // 4 години роботи на номінальній потужності
                var energy = power * stepHours
                // Обмеження SoC 5…98 %: якщо енергії не вистачає — потужність зменшується
                val newSoc = soc + energy / capacity * 100
                if (newSoc > 98) { energy = (98 - soc) / 100 * capacity; power = energy / stepHours }
                if (newSoc < 5) { energy = (5 - soc) / 100 * capacity; power = energy / stepHours }
                soc = (soc + energy / capacity * 100).coerceIn(0.0, 100.0)
                val status = when {
                    maintenance -> StationStatus.MAINTENANCE
                    power > st.powerKw * 0.03 -> StationStatus.CHARGING
                    power < -st.powerKw * 0.03 -> StationStatus.DISCHARGING
                    else -> StationStatus.IDLE
                }
                out += EnergyRecord(
                    id = id++, stationId = st.id, stationName = st.name, stationType = st.type, timestamp = t,
                    powerKw = round1(power), energyKwh = round1(energy), socPercent = soc.roundToInt(), status = status,
                    temperatureC = round1(22 + kotlin.math.abs(power) / st.powerKw * 9 + rnd.nextDouble() * 2),
                    note = if (maintenance) "Планове ТО" else ""
                )
                t += stepHours * HOUR
            }
        }
        return out.sortedBy { it.timestamp }
    }

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0
}
