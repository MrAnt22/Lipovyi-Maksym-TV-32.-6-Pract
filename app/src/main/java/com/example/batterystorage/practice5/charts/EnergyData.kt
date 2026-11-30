package com.example.batterystorage.practice5.charts

import com.example.batterystorage.practice4.data.StationRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Точка часового ряду: момент часу і енергія/потужність. */
data class EnergyPoint(val time: Long, val value: Float)

/** Стовпчик порівняльної діаграми. */
data class BarItem(val label: String, val value: Float, val details: String)

/** Часовий інтервал на просунутому рівні: тривалість і крок агрегації. */
enum class ChartInterval(val label: String, val hours: Int, val bucketHours: Int, val pattern: String) {
    DAY("24 год", 24, 1, "HH:mm"),
    WEEK("7 днів", 24 * 7, 6, "dd.MM HH"),
    MONTH("30 днів", 24 * 30, 24, "dd.MM")
}

/** Додаткові показники ряду. */
data class SeriesStats(
    val total: Float,
    val average: Float,
    val peak: EnergyPoint?,
    val min: EnergyPoint?
) {
    /** Коефіцієнт нерівномірності навантаження (пік / середнє). */
    val peakToAverage: Float get() = if (average > 0f && peak != null) peak.value / average else 0f

    companion object {
        fun of(points: List<EnergyPoint>): SeriesStats = SeriesStats(
            total = points.sumOf { it.value.toDouble() }.toFloat(),
            average = if (points.isEmpty()) 0f else points.map { it.value }.average().toFloat(),
            peak = points.maxByOrNull { it.value },
            min = points.minByOrNull { it.value }
        )
    }
}

/**
 * Генератор навчальних даних про енергоспоживання для системи накопичення
 * енергії: навантаження, яке живиться від накопичувача, з добовим профілем
 * (ранковий та вечірній піки, нічний спад), меншим споживанням у вихідні
 * та випадковим шумом. Seed фіксований, тому дані відтворювані.
 */
object EnergyRepository {
    const val HOUR = 3_600_000L

    /** Типовий добовий профіль, кВт·год за годину. */
    fun profile(hourOfDay: Float, weekend: Boolean): Float {
        fun bump(center: Float, width: Float, height: Float) =
            height * exp(-((hourOfDay - center) * (hourOfDay - center)) / (2 * width * width))
        val base = 180f + 40f * sin(((hourOfDay - 6f) / 24f * 2 * PI).toFloat())
        val value = base + bump(8.5f, 1.6f, 160f) + bump(19.5f, 2.0f, 260f) + bump(13f, 2.5f, 60f)
        return value * if (weekend) 0.78f else 1f
    }

    /** Погодинний ряд за останні [hours] годин, що закінчується в [end]. */
    fun hourly(hours: Int, end: Long = alignHour(System.currentTimeMillis()), seed: Int = 10): List<EnergyPoint> {
        val rnd = Random(seed)
        val cal = Calendar.getInstance()
        return (hours - 1 downTo 0).map { back ->
            val t = end - back * HOUR
            cal.timeInMillis = t
            val h = cal.get(Calendar.HOUR_OF_DAY).toFloat()
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
            EnergyPoint(t, max(20f, profile(h, weekend) * (0.9f + rnd.nextFloat() * 0.2f)))
        }
    }

    /** Агрегація (сума) по кошиках розміром [bucketHours] годин. */
    fun aggregate(points: List<EnergyPoint>, bucketHours: Int): List<EnergyPoint> =
        if (bucketHours <= 1) points
        else points.chunked(bucketHours).map { c -> EnergyPoint(c.first().time, c.sumOf { it.value.toDouble() }.toFloat()) }

    fun series(interval: ChartInterval, end: Long = alignHour(System.currentTimeMillis())) =
        aggregate(hourly(interval.hours, end), interval.bucketHours)

    /** Ковзне середнє (лінія тренду для комбінованого графіка). */
    fun movingAverage(points: List<EnergyPoint>, window: Int = 3): List<EnergyPoint> =
        points.mapIndexed { i, p ->
            val from = max(0, i - window + 1)
            EnergyPoint(p.time, points.subList(from, i + 1).map { it.value }.average().toFloat())
        }

    /** Миттєва потужність навантаження для «живого» графіка, кВт. */
    fun instantPower(time: Long, rnd: Random): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        val h = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
        return profile(h, false) * (0.85f + rnd.nextFloat() * 0.3f)
    }

    /** Енергія, віддана кожною станцією за добу (МВт·год). */
    fun byStation(): List<BarItem> = stationEnergy().map { (name, type, mwh, power) ->
        BarItem(shortName(name), mwh, "$name\n$type · $power кВт\nВіддано: ${"%.1f".format(Locale.US, mwh)} МВт·год")
    }

    /** Сумарна енергія за типом технології (МВт·год). */
    fun byTechnology(): List<BarItem> = stationEnergy().groupBy { it.second }.map { (type, list) ->
        val sum = list.sumOf { it.third.toDouble() }.toFloat()
        BarItem(type, sum, "$type\nСтанцій: ${list.size}\nВіддано: ${"%.1f".format(Locale.US, sum)} МВт·год")
    }.sortedByDescending { it.value }

    /** (назва, тип, МВт·год за добу, потужність). Еквівалентні години роботи залежать від типу. */
    private fun stationEnergy(): List<Quad> = (1..8).mapNotNull { StationRepository.byId(it) }.map { s ->
        val hours = when (s.type) {
            "Літій-іонна" -> 2.4f
            "Проточна" -> 4.5f
            "Свинцево-кислотна" -> 1.6f
            else -> 0.4f // суперконденсатор: короткі імпульси
        }
        Quad(s.name, s.type, s.powerKw * hours / 1000f, s.powerKw)
    }

    private data class Quad(val first: String, val second: String, val third: Float, val fourth: Int)

    private fun shortName(n: String) = n.substringBefore(" ").substringBefore("-")

    fun alignHour(t: Long) = t - t % HOUR

    fun format(t: Long, pattern: String): String = SimpleDateFormat(pattern, Locale("uk", "UA")).format(Date(t))
}
