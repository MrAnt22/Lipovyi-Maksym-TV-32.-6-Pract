package com.example.batterystorage.rgr.domain

import kotlin.math.abs
import kotlin.math.pow

/**
 * Спрощена еквівалентна модель літій-залізо-фосфатної (LFP) батарейної стійки:
 *  - напруга розімкненого кола комірки OCV(SoC) — кусково-лінійна апроксимація;
 *  - напруга стійки U = Nₛ·OCV(SoC) + I·R (омічне падіння, I > 0 при заряді);
 *  - SoC — метод кулонівського підрахунку (coulomb counting) з кулонівським ККД;
 *  - температура — теплова модель першого порядку: нагрів джоулевими втратами I²R
 *    і охолодження до температури середовища зі сталою часу τ.
 */
object BatteryPhysics {

    /** Табличні точки OCV(SoC) для комірки LFP, (SoC %, В). */
    private val OCV_TABLE = listOf(
        0.0 to 2.90, 5.0 to 3.15, 10.0 to 3.22, 20.0 to 3.26, 40.0 to 3.29,
        60.0 to 3.31, 80.0 to 3.33, 90.0 to 3.35, 95.0 to 3.40, 100.0 to 3.55
    )

    const val COULOMBIC_EFFICIENCY = 0.995
    const val AMBIENT_TEMP_C = 25.0

    /** Типова теплоємність стійки, Дж/К (≈ 1 т комірок з питомою теплоємністю ≈ 1000 Дж/(кг·К)). */
    const val HEAT_CAPACITY_J_PER_K = 1.0e6

    /** Напруга розімкненого кола однієї комірки, В. Лінійна інтерполяція між точками таблиці. */
    fun cellOcv(soc: Double): Double {
        val s = soc.coerceIn(0.0, 100.0)
        for (i in 1 until OCV_TABLE.size) {
            val (s1, v1) = OCV_TABLE[i - 1]
            val (s2, v2) = OCV_TABLE[i]
            if (s <= s2) return v1 + (v2 - v1) * (s - s1) / (s2 - s1)
        }
        return OCV_TABLE.last().second
    }

    /**
     * Струм стійки для заданої потужності, А.
     * Розв'язує P = (U₀ + I·R)·I відносно I (квадратне рівняння), де U₀ = Nₛ·OCV.
     */
    fun currentForPower(powerKw: Double, unit: StorageUnit, soc: Double): Double {
        if (powerKw == 0.0) return 0.0
        val u0 = unit.cellsInSeries * cellOcv(soc)
        val r = unit.internalResistanceOhm
        val p = powerKw * 1000.0
        // R·I² + U₀·I − P = 0  →  I = (−U₀ + √(U₀² + 4RP)) / 2R
        val disc = u0 * u0 + 4 * r * p
        if (disc < 0) return -u0 / (2 * r) // теоретична межа потужності розряду
        return (-u0 + kotlin.math.sqrt(disc)) / (2 * r)
    }

    /** Напруга на клемах стійки, В. */
    fun terminalVoltage(unit: StorageUnit, soc: Double, current: Double): Double =
        unit.cellsInSeries * cellOcv(soc) + current * unit.internalResistanceOhm

    /**
     * Новий SoC після протікання струму [current] протягом [hours] год.
     * При заряді враховується кулонівський ККД, при розряді — ні (втрати вже в напрузі).
     */
    fun nextSoc(soc: Double, current: Double, hours: Double, unit: StorageUnit): Double {
        val ah = current * hours * if (current > 0) COULOMBIC_EFFICIENCY else 1.0
        return (soc + ah / unit.usableCapacityAh * 100.0).coerceIn(0.0, 100.0)
    }

    /** Нова температура стійки після кроку [hours] (явний метод Ейлера). */
    fun nextTemperature(
        temp: Double,
        current: Double,
        hours: Double,
        unit: StorageUnit,
        ambient: Double = AMBIENT_TEMP_C
    ): Double {
        val seconds = hours * 3600.0
        val heatW = current * current * unit.internalResistanceOhm
        val heating = heatW * seconds / unit.heatCapacityJPerK
        val cooling = (temp - ambient) * hours / unit.thermalTimeConstantH
        return temp + heating - cooling
    }

    /**
     * Розкид напруг комірок, В. Зростає на краях діапазону SoC, де крива OCV крута,
     * і пропорційно деградації стійки.
     */
    fun cellSpread(unit: StorageUnit, soc: Double): Double {
        val base = 0.006 + (100.0 - unit.stateOfHealth) * 0.0012
        val edge = 1.0 + 3.0 * (abs(soc - 50.0) / 50.0).pow(2)
        return base * edge
    }

    /** C-rate: відношення потужності до доступної ємності, 1/год. */
    fun cRate(powerKw: Double, unit: StorageUnit): Double =
        if (unit.usableCapacityKwh <= 0) 0.0 else abs(powerKw) / unit.usableCapacityKwh
}
