package com.example.batterystorage.rgr.domain

import java.util.Locale

/** Порогові значення для перевірки тривог і зони нечутливості (гістерезис). */
data class AlarmThresholds(
    val tempWarning: Double = 40.0,
    val tempCritical: Double = 50.0,
    val tempDeadband: Double = 2.0,
    val cellOverVoltage: Double = 3.60,
    val cellUnderVoltage: Double = 2.80,
    val cellDeadband: Double = 0.03,
    val imbalanceWarningMv: Double = 40.0,
    val imbalanceDeadbandMv: Double = 5.0,
    val lowSocMargin: Double = 3.0,
    val socDeadband: Double = 2.0,
    val gridPeakMargin: Double = 1.05,
    val gridDeadband: Double = 0.03
)

/**
 * Перевіряє знімок системи на порушення порогів і повертає список кандидатів у тривоги.
 *
 * Щоб тривога не «мерехтіла», коли показник коливається біля порогу, для вже
 * відкритих тривог (ключі в [openKeys]) поріг зсувається на зону нечутливості:
 * тривога виникає при T ≥ 40 °C, а знімається лише при T < 38 °C.
 * Функція не має стану: збереження і закриття тривог виконує репозиторій.
 */
object AlarmEvaluator {

    fun evaluate(
        snapshot: SystemSnapshot,
        settings: ControlSettings,
        thresholds: AlarmThresholds = AlarmThresholds(),
        openKeys: Set<String> = emptySet()
    ): List<AlarmCandidate> {
        val th = thresholds
        val result = mutableListOf<AlarmCandidate>()
        fun open(type: AlarmType, unitId: Int?) = "${type.name}:${unitId ?: 0}" in openKeys

        for (u in snapshot.units) {
            val tempDb = if (open(AlarmType.OVER_TEMPERATURE, u.unitId)) th.tempDeadband else 0.0
            when {
                u.temperature >= th.tempCritical - tempDb -> result += AlarmCandidate(
                    AlarmType.OVER_TEMPERATURE, Severity.CRITICAL, u.unitId, u.temperature, th.tempCritical,
                    "Стійка ${u.unitId}: температура ${fmt(u.temperature)} °C ≥ ${fmt(th.tempCritical)} °C"
                )
                u.temperature >= th.tempWarning - tempDb -> result += AlarmCandidate(
                    AlarmType.OVER_TEMPERATURE, Severity.WARNING, u.unitId, u.temperature, th.tempWarning,
                    "Стійка ${u.unitId}: температура ${fmt(u.temperature)} °C ≥ ${fmt(th.tempWarning)} °C"
                )
            }
            val ovDb = if (open(AlarmType.CELL_OVERVOLTAGE, u.unitId)) th.cellDeadband else 0.0
            if (u.cellMaxV >= th.cellOverVoltage - ovDb) result += AlarmCandidate(
                AlarmType.CELL_OVERVOLTAGE, Severity.CRITICAL, u.unitId, u.cellMaxV, th.cellOverVoltage,
                "Стійка ${u.unitId}: Umax комірки ${fmt(u.cellMaxV, 3)} В ≥ ${fmt(th.cellOverVoltage, 2)} В"
            )
            val uvDb = if (open(AlarmType.CELL_UNDERVOLTAGE, u.unitId)) th.cellDeadband else 0.0
            if (u.cellMinV <= th.cellUnderVoltage + uvDb) result += AlarmCandidate(
                AlarmType.CELL_UNDERVOLTAGE, Severity.CRITICAL, u.unitId, u.cellMinV, th.cellUnderVoltage,
                "Стійка ${u.unitId}: Umin комірки ${fmt(u.cellMinV, 3)} В ≤ ${fmt(th.cellUnderVoltage, 2)} В"
            )
            val imbDb = if (open(AlarmType.CELL_IMBALANCE, u.unitId)) th.imbalanceDeadbandMv else 0.0
            if (u.cellSpreadMv >= th.imbalanceWarningMv - imbDb) result += AlarmCandidate(
                AlarmType.CELL_IMBALANCE, Severity.WARNING, u.unitId, u.cellSpreadMv, th.imbalanceWarningMv,
                "Стійка ${u.unitId}: розкид напруг комірок ${fmt(u.cellSpreadMv, 0)} мВ"
            )
        }

        val soc = snapshot.averageSoc
        val socLimit = settings.socMin + th.lowSocMargin + if (open(AlarmType.LOW_SOC, null)) th.socDeadband else 0.0
        if (soc <= socLimit) result += AlarmCandidate(
            AlarmType.LOW_SOC, Severity.WARNING, null, soc, settings.socMin + th.lowSocMargin,
            "Середній SoC ${fmt(soc)} % — резерв майже вичерпано"
        )

        val gridFactor = th.gridPeakMargin - if (open(AlarmType.GRID_PEAK, null)) th.gridDeadband else 0.0
        if (settings.mode == OperatingMode.PEAK_SHAVING && snapshot.gridKw > settings.peakThresholdKw * gridFactor) {
            result += AlarmCandidate(
                AlarmType.GRID_PEAK, Severity.WARNING, null, snapshot.gridKw, settings.peakThresholdKw,
                "Споживання з мережі ${fmt(snapshot.gridKw, 0)} кВт > порогу ${fmt(settings.peakThresholdKw, 0)} кВт"
            )
        }
        return result
    }

    private fun fmt(v: Double, digits: Int = 1) =
        String.format(Locale.US, "%.${digits}f", v).replace('.', ',')
}
