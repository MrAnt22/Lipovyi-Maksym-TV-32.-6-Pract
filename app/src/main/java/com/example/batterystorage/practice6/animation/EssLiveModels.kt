package com.example.batterystorage.practice6.animation

import com.example.batterystorage.practice4.data.StationRepository
import com.example.batterystorage.practice4.data.StationStatus
import kotlin.math.abs
import kotlin.random.Random

/** Напрямок зміни показника між двома оновленнями. */
enum class Trend(val arrow: String) { UP("▲"), DOWN("▼"), FLAT("■") }

/**
 * Живий стан однієї станції накопичення енергії (варіант 10).
 * [prevSoc] зберігається, щоб UI міг анімувати перехід «старе → нове значення».
 */
data class LiveStation(
    val id: Int,
    val name: String,
    val type: String,
    val capacityKwh: Float,
    val ratedPowerKw: Float,
    val soc: Float,
    val prevSoc: Float,
    val powerKw: Float,          // > 0 — заряджання, < 0 — розряджання
    val status: StationStatus,
    val socHistory: List<Float>
) {
    val trend: Trend
        get() = when {
            soc - prevSoc > 0.05f -> Trend.UP
            prevSoc - soc > 0.05f -> Trend.DOWN
            else -> Trend.FLAT
        }

    /** Орієнтовний час до повного заряду / розряду в годинах (null, якщо станція не працює). */
    val hoursToLimit: Float?
        get() = when {
            powerKw > 1f -> (100f - soc) / 100f * capacityKwh / powerKw
            powerKw < -1f -> soc / 100f * capacityKwh / -powerKw
            else -> null
        }
}

data class EssLiveState(
    val stations: List<LiveStation> = emptyList(),
    val totalPowerHistory: List<Float> = emptyList(),
    val tick: Int = 0
) {
    val totalPowerKw: Float get() = stations.sumOf { it.powerKw.toDouble() }.toFloat()
    val averageSoc: Float get() = if (stations.isEmpty()) 0f else stations.map { it.soc }.average().toFloat()
    val storedKwh: Float get() = stations.sumOf { (it.soc / 100f * it.capacityKwh).toDouble() }.toFloat()
}

/**
 * Імітація парку накопичувачів для домашнього завдання заняття №21.
 * Крок [step] — чиста функція (стан + генератор випадкових чисел → новий стан),
 * тому її поведінку перевіряють юніт-тести.
 */
object EssLiveSim {
    const val HISTORY = 40

    fun initial(): EssLiveState {
        val stations = (1..8).mapNotNull { StationRepository.byId(it) }.map { s ->
            // Ємність умовно дорівнює двом годинам роботи на номінальній потужності
            val capacity = s.powerKw * 2f
            val power = when (s.status) {
                StationStatus.CHARGING -> s.powerKw * 0.6f
                StationStatus.DISCHARGING -> -s.powerKw * 0.5f
                else -> 0f
            }
            LiveStation(
                s.id, s.name, s.type, capacity, s.powerKw.toFloat(), s.chargePercent.toFloat(),
                s.chargePercent.toFloat(), power, s.status, listOf(s.chargePercent.toFloat())
            )
        }
        val st = EssLiveState(stations)
        return st.copy(totalPowerHistory = listOf(st.totalPowerKw))
    }

    /**
     * Один крок моделі тривалістю [dtHours] годин (прискорений час):
     * потужність «блукає» навколо робочої точки, SoC змінюється на P·dt/E,
     * на межах 5 % / 98 % станція автоматично переходить в очікування.
     */
    fun step(s: EssLiveState, rnd: Random, dtHours: Float = 0.05f): EssLiveState {
        val next = s.stations.map { st ->
            val base = when (st.status) {
                StationStatus.CHARGING -> st.ratedPowerKw * 0.6f
                StationStatus.DISCHARGING -> -st.ratedPowerKw * 0.5f
                else -> 0f
            }
            val noise = if (base == 0f) 0f else (rnd.nextFloat() - 0.5f) * 0.2f * st.ratedPowerKw
            var power = (base + noise).coerceIn(-st.ratedPowerKw, st.ratedPowerKw)
            var soc = (st.soc + power * dtHours / st.capacityKwh * 100f).coerceIn(0f, 100f)
            var status = st.status
            if (status == StationStatus.CHARGING && soc >= 98f) { status = StationStatus.IDLE; power = 0f; soc = 98f }
            if (status == StationStatus.DISCHARGING && soc <= 5f) { status = StationStatus.IDLE; power = 0f; soc = 5f }
            st.copy(
                soc = soc, prevSoc = st.soc, powerKw = power, status = status,
                socHistory = (st.socHistory + soc).takeLast(HISTORY)
            )
        }
        val ns = s.copy(stations = next, tick = s.tick + 1)
        return ns.copy(totalPowerHistory = (s.totalPowerHistory + ns.totalPowerKw).takeLast(HISTORY))
    }

    /** Команда оператора: перемкнути режим станції (інтерактивність ДЗ). Станцію на обслуговуванні не змінюємо. */
    fun command(s: EssLiveState, id: Int, status: StationStatus): EssLiveState = s.copy(
        stations = s.stations.map { st ->
            if (st.id != id || st.status == StationStatus.MAINTENANCE) st
            else st.copy(
                status = status,
                powerKw = when (status) {
                    StationStatus.CHARGING -> st.ratedPowerKw * 0.6f
                    StationStatus.DISCHARGING -> -st.ratedPowerKw * 0.5f
                    else -> 0f
                }
            )
        }
    )

    /** Відносна «інтенсивність» потоку енергії 0…1 — задає швидкість анімації ліній. */
    fun flowIntensity(st: LiveStation): Float = (abs(st.powerKw) / st.ratedPowerKw).coerceIn(0f, 1f)
}
