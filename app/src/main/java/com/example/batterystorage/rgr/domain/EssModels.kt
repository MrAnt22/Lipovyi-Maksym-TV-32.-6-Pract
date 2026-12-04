package com.example.batterystorage.rgr.domain

/**
 * Доменні моделі системи накопичення енергії (СНЕ, англ. BESS — Battery Energy Storage System).
 *
 * Знак потужності й струму в усьому застосунку однаковий:
 *  «+» — накопичувач заряджається (споживає енергію з мережі),
 *  «−» — розряджається (віддає енергію навантаженню).
 */

/** Режим роботи накопичувача, який задає оператор. */
enum class OperatingMode(val title: String, val description: String) {
    IDLE("Очікування", "Перетворювач вимкнено, потужність 0"),
    CHARGE("Заряд", "Ручний заряд із заданою потужністю"),
    DISCHARGE("Розряд", "Ручний розряд із заданою потужністю"),
    PEAK_SHAVING("Зрізання піків", "Розряд, коли навантаження перевищує поріг"),
    TIME_OF_USE("За тарифом", "Заряд уночі, розряд у пікові години")
}

/** Стан окремої батарейної стійки. */
enum class UnitState(val title: String) {
    CHARGING("Заряд"),
    DISCHARGING("Розряд"),
    IDLE("Очікування"),
    OFFLINE("Вимкнено")
}

/** Паспортні дані батарейної стійки (рядок таблиці storage_units). */
data class StorageUnit(
    val id: Int,
    val name: String,
    val chemistry: String,
    val nominalCapacityKwh: Double,
    val capacityAh: Double,
    val cellsInSeries: Int,
    val maxPowerKw: Double,
    val stateOfHealth: Double,          // %, частка залишкової ємності від номінальної
    val internalResistanceOhm: Double,  // опір стійки, Ом
    val thermalTimeConstantH: Double,   // постійна часу охолодження, год
    val enabled: Boolean = true,
    val heatCapacityJPerK: Double = BatteryPhysics.HEAT_CAPACITY_J_PER_K
) {
    /** Доступна (з урахуванням деградації) ємність, кВт·год. */
    val usableCapacityKwh: Double get() = nominalCapacityKwh * stateOfHealth / 100.0
    val usableCapacityAh: Double get() = capacityAh * stateOfHealth / 100.0
}

/** Миттєві показники однієї стійки. */
data class UnitTelemetry(
    val unitId: Int,
    val timestamp: Long,
    val soc: Double,            // %
    val voltage: Double,        // В
    val current: Double,        // А
    val powerKw: Double,        // кВт
    val temperature: Double,    // °C
    val cellMaxV: Double,       // В
    val cellMinV: Double        // В
) {
    val cellSpreadMv: Double get() = (cellMaxV - cellMinV) * 1000.0
    val state: UnitState
        get() = when {
            powerKw > 0.5 -> UnitState.CHARGING
            powerKw < -0.5 -> UnitState.DISCHARGING
            else -> UnitState.IDLE
        }
}

/** Знімок стану всієї системи в один момент часу. */
data class SystemSnapshot(
    val timestamp: Long,
    val mode: OperatingMode,
    val loadKw: Double,
    val setpointKw: Double,
    val units: List<UnitTelemetry>,
    val unitCapacitiesKwh: Map<Int, Double>,
    val pcsEfficiency: Double = PCS_EFFICIENCY
) {
    /** Сумарна потужність батарей на шині постійного струму, кВт (+ заряд, − розряд). */
    val essPowerKw: Double get() = units.sumOf { it.powerKw }

    /**
     * Потужність накопичувача на боці змінного струму (з урахуванням ККД перетворювача):
     * при заряді з мережі береться більше, ніж надходить у батареї, при розряді віддається менше.
     */
    val acPowerKw: Double
        get() = essPowerKw.let { if (it >= 0) it / pcsEfficiency else it * pcsEfficiency }

    /** Потужність, що надходить з мережі: навантаження + заряд (розряд її зменшує). */
    val gridKw: Double get() = loadKw + acPowerKw

    /** Середній SoC, зважений за доступною ємністю стійок, %. */
    val averageSoc: Double
        get() {
            val total = units.sumOf { unitCapacitiesKwh[it.unitId] ?: 0.0 }
            if (total <= 0.0) return 0.0
            return units.sumOf { it.soc * (unitCapacitiesKwh[it.unitId] ?: 0.0) } / total
        }

    /** Запасена енергія, кВт·год. */
    val storedEnergyKwh: Double
        get() = units.sumOf { it.soc / 100.0 * (unitCapacitiesKwh[it.unitId] ?: 0.0) }

    val totalCapacityKwh: Double get() = unitCapacitiesKwh.values.sum()
    val maxTemperature: Double get() = units.maxOfOrNull { it.temperature } ?: 0.0

    companion object {
        /** ККД двонапрямленого перетворювача (PCS) в один бік. */
        const val PCS_EFFICIENCY = 0.975
    }
}

/** Налаштування керування, які змінює оператор (зберігаються в StateFlow і журналі команд). */
data class ControlSettings(
    val mode: OperatingMode = OperatingMode.PEAK_SHAVING,
    val manualPowerKw: Double = 150.0,
    val peakThresholdKw: Double = 320.0,
    val socMin: Double = 10.0,
    val socMax: Double = 95.0,
    val maxChargeKw: Double = 400.0,
    val maxDischargeKw: Double = 400.0,
    val tempDerateStart: Double = 40.0,
    val tempMax: Double = 50.0
)

/** Рівень критичності тривоги. */
enum class Severity(val title: String, val weight: Int) {
    INFO("Інформація", 0),
    WARNING("Попередження", 1),
    CRITICAL("Аварія", 2)
}

/** Типи тривог, що їх перевіряє [AlarmEvaluator]. */
enum class AlarmType(val title: String) {
    OVER_TEMPERATURE("Перегрів стійки"),
    CELL_OVERVOLTAGE("Перенапруга комірки"),
    CELL_UNDERVOLTAGE("Глибокий розряд комірки"),
    CELL_IMBALANCE("Розбаланс комірок"),
    LOW_SOC("Низький рівень заряду"),
    GRID_PEAK("Перевищення піку мережі")
}

/** Кандидат у тривогу — результат перевірки одного знімка. */
data class AlarmCandidate(
    val type: AlarmType,
    val severity: Severity,
    val unitId: Int?,
    val value: Double,
    val threshold: Double,
    val message: String
) {
    /** Ключ для усунення дублікатів: одна активна тривога на тип і стійку. */
    val key: String get() = "${type.name}:${unitId ?: 0}"
}
