package com.example.batterystorage.rgr.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Профіль навантаження об'єкта, який живиться через накопичувач (невелике
 * підприємство): база, ранковий і вечірній піки, нічний спад та детермінований
 * «шум», щоб розрахунки були відтворюваними.
 */
object LoadProfile {
    fun loadKw(hourOfDay: Double, dayIndex: Long = 0): Double {
        fun bump(center: Double, width: Double, height: Double) =
            height * exp(-(hourOfDay - center) * (hourOfDay - center) / (2 * width * width))
        val base = 170.0 + 30.0 * sin((hourOfDay - 6.0) / 24.0 * 2 * Math.PI)
        val peaks = bump(9.0, 1.6, 170.0) + bump(19.0, 1.8, 210.0) + bump(13.5, 2.5, 60.0)
        val noise = 12.0 * sin(hourOfDay * 7.3 + dayIndex * 1.7) + 6.0 * sin(hourOfDay * 17.9)
        return (base + peaks + noise).coerceAtLeast(60.0)
    }

    /** Температура повітря в контейнері накопичувача, °C: мінімум уночі, максимум близько 15:00. */
    fun ambientC(hourOfDay: Double): Double = 27.0 + 5.0 * sin((hourOfDay - 9.0) / 24.0 * 2 * Math.PI)
}

/**
 * Алгоритми керування накопичувачем. Усі функції чисті (без стану),
 * тому їх легко покрити юніт-тестами.
 */
object ControlStrategy {

    /** Нічний пільговий тариф: 23:00–07:00. */
    fun isNightTariff(hour: Double) = hour >= 23.0 || hour < 7.0

    /** Пікові години енергосистеми: 08:00–11:00 і 18:00–22:00. */
    fun isPeakTariff(hour: Double) = hour in 8.0..<11.0 || hour in 18.0..<22.0

    /**
     * Бажана потужність накопичувача до застосування обмежень, кВт.
     * @param loadKw поточне навантаження об'єкта
     * @param hour година доби (з дробовою частиною)
     */
    fun requestedPower(settings: ControlSettings, loadKw: Double, hour: Double): Double =
        when (settings.mode) {
            OperatingMode.IDLE -> 0.0
            OperatingMode.CHARGE -> settings.manualPowerKw
            OperatingMode.DISCHARGE -> -settings.manualPowerKw
            OperatingMode.PEAK_SHAVING -> {
                val threshold = settings.peakThresholdKw
                when {
                    // Навантаження вище порогу: накопичувач покриває надлишок.
                    loadKw > threshold -> -(loadKw - threshold)
                    // Великий запас до порогу: підзаряджаємося, не перевищуючи 80 % порогу.
                    loadKw < 0.8 * threshold -> 0.8 * threshold - loadKw
                    else -> 0.0
                }
            }
            OperatingMode.TIME_OF_USE -> when {
                isNightTariff(hour) -> settings.maxChargeKw * 0.6
                // У пікові години розряджаємося, але не віддаємо більше, ніж споживає об'єкт.
                isPeakTariff(hour) -> -min(settings.maxDischargeKw, loadKw)
                else -> 0.0
            }
        }

    /**
     * Обмеження уставки: межі потужності, «м'яке» звуження біля меж SoC (5 п. п.)
     * і зниження потужності (derating) за температурою.
     */
    fun applyLimits(
        requestedKw: Double,
        settings: ControlSettings,
        averageSoc: Double,
        maxTemperature: Double
    ): Double {
        var p = requestedKw.coerceIn(-settings.maxDischargeKw, settings.maxChargeKw)

        if (p > 0) {
            val room = settings.socMax - averageSoc
            p = if (room <= 0) 0.0 else p * min(1.0, room / 5.0)
        } else if (p < 0) {
            val room = averageSoc - settings.socMin
            p = if (room <= 0) 0.0 else p * min(1.0, room / 5.0)
        }

        p *= temperatureDerating(maxTemperature, settings)
        return if (abs(p) < 0.5) 0.0 else p
    }

    /** Коефіцієнт зниження потужності за температурою: 1 до tempDerateStart, 0 від tempMax. */
    fun temperatureDerating(temp: Double, settings: ControlSettings): Double = when {
        temp <= settings.tempDerateStart -> 1.0
        temp >= settings.tempMax -> 0.0
        else -> 1.0 - (temp - settings.tempDerateStart) / (settings.tempMax - settings.tempDerateStart)
    }

    /**
     * Розподіл сумарної уставки між стійками пропорційно доступній ємності,
     * з обмеженням потужності кожної стійки. Вимкнені стійки отримують 0.
     */
    fun distribute(totalKw: Double, units: List<StorageUnit>, socs: Map<Int, Double>, settings: ControlSettings): Map<Int, Double> {
        val active = units.filter { u ->
            val soc = socs[u.id] ?: 0.0
            u.enabled && when {
                totalKw > 0 -> soc < settings.socMax
                totalKw < 0 -> soc > settings.socMin
                else -> true
            }
        }
        val weightSum = active.sumOf { it.usableCapacityKwh }
        return units.associate { u ->
            val share = if (u in active && weightSum > 0) totalKw * u.usableCapacityKwh / weightSum else 0.0
            u.id to share.coerceIn(-u.maxPowerKw, u.maxPowerKw)
        }
    }

    /** Оцінка часу до повного заряду / розряду за поточної потужності, год (null — не змінюється). */
    fun hoursToLimit(snapshot: SystemSnapshot, settings: ControlSettings): Double? {
        val p = snapshot.essPowerKw
        if (abs(p) < 0.5) return null
        val target = if (p > 0) settings.socMax else settings.socMin
        val energy = (target - snapshot.averageSoc) / 100.0 * snapshot.totalCapacityKwh
        val hours = energy / p
        return if (hours < 0) 0.0 else hours
    }
}
