package com.example.batterystorage.rgr.domain

import kotlin.math.max

/** Агрегований запис системного журналу (одна точка часового ряду). */
data class SystemSample(
    val timestamp: Long,
    val loadKw: Double,
    val essKw: Double,
    val gridKw: Double,
    val averageSoc: Double,
    val maxTemperature: Double,
    val mode: OperatingMode
)

/** Ключові показники ефективності (KPI) накопичувача за період. */
data class EssKpi(
    val energyChargedKwh: Double,
    val energyDischargedKwh: Double,
    val roundTripEfficiency: Double?,   // %, null — мало даних
    val equivalentFullCycles: Double,
    val peakLoadKw: Double,
    val peakGridKw: Double,
    val peakReductionPercent: Double,
    val averageSoc: Double,
    val loadFactor: Double,             // коефіцієнт заповнення графіка мережі: середнє / пік
    val maxTemperature: Double
) {
    companion object {
        val EMPTY = EssKpi(0.0, 0.0, null, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * Розрахунок показників за часовим рядом методом лівих прямокутників:
 * енергія інтервалу = P(tᵢ) · (tᵢ₊₁ − tᵢ).
 */
object EssAnalytics {

    private const val HOUR_MS = 3_600_000.0

    fun kpi(samples: List<SystemSample>, totalCapacityKwh: Double): EssKpi {
        if (samples.size < 2) return EssKpi.EMPTY
        val sorted = samples.sortedBy { it.timestamp }
        var charged = 0.0
        var discharged = 0.0
        var gridEnergy = 0.0
        var duration = 0.0
        for (i in 0 until sorted.size - 1) {
            val dtH = (sorted[i + 1].timestamp - sorted[i].timestamp) / HOUR_MS
            if (dtH <= 0) continue
            val p = sorted[i].essKw
            if (p > 0) charged += p * dtH else discharged += -p * dtH
            gridEnergy += max(0.0, sorted[i].gridKw) * dtH
            duration += dtH
        }
        // ККД циклу має сенс, коли за період накопичувач пройшов помітну частину циклу,
        // і коригується на різницю SoC на початку та в кінці періоду.
        val socDeltaKwh = (sorted.last().averageSoc - sorted.first().averageSoc) / 100.0 * totalCapacityKwh
        val rte = if (charged > 0.1 * totalCapacityKwh) {
            ((discharged + max(0.0, socDeltaKwh)) / (charged + max(0.0, -socDeltaKwh)) * 100.0).coerceAtMost(100.0)
        } else null

        val peakLoad = sorted.maxOf { it.loadKw }
        val peakGrid = sorted.maxOf { it.gridKw }
        val avgGrid = if (duration > 0) gridEnergy / duration else 0.0
        return EssKpi(
            energyChargedKwh = charged,
            energyDischargedKwh = discharged,
            roundTripEfficiency = rte,
            equivalentFullCycles = if (totalCapacityKwh > 0) discharged / totalCapacityKwh else 0.0,
            peakLoadKw = peakLoad,
            peakGridKw = peakGrid,
            peakReductionPercent = if (peakLoad > 0) (peakLoad - peakGrid) / peakLoad * 100.0 else 0.0,
            averageSoc = sorted.map { it.averageSoc }.average(),
            loadFactor = if (peakGrid > 0) avgGrid / peakGrid else 0.0,
            maxTemperature = sorted.maxOf { it.maxTemperature }
        )
    }

    /** Агрегація ряду до [buckets] точок (середнє в кошику) — для графіків. */
    fun downsample(samples: List<SystemSample>, buckets: Int): List<SystemSample> {
        if (samples.size <= buckets || buckets <= 0) return samples
        val sorted = samples.sortedBy { it.timestamp }
        val size = sorted.size.toDouble() / buckets
        return (0 until buckets).map { b ->
            val chunk = sorted.subList((b * size).toInt(), ((b + 1) * size).toInt().coerceAtMost(sorted.size))
            SystemSample(
                timestamp = chunk.first().timestamp,
                loadKw = chunk.map { it.loadKw }.average(),
                essKw = chunk.map { it.essKw }.average(),
                gridKw = chunk.map { it.gridKw }.average(),
                averageSoc = chunk.map { it.averageSoc }.average(),
                maxTemperature = chunk.maxOf { it.maxTemperature },
                mode = chunk.last().mode
            )
        }
    }

    /**
     * Прогноз кількості циклів до кінця ресурсу (SoH = 80 %) за лінійною моделлю деградації.
     * @param fadePerCycle втрата ємності за еквівалентний цикл, п. п.
     */
    fun cyclesToEndOfLife(stateOfHealth: Double, fadePerCycle: Double = 0.0035): Int =
        if (stateOfHealth <= 80.0) 0 else ((stateOfHealth - 80.0) / fadePerCycle).toInt()
}
