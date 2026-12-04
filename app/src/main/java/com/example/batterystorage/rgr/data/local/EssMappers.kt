package com.example.batterystorage.rgr.data.local

import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.AlarmType
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.domain.StorageUnit
import com.example.batterystorage.rgr.domain.SystemSample
import com.example.batterystorage.rgr.domain.SystemSnapshot
import com.example.batterystorage.rgr.domain.UnitTelemetry

/** Перетворення між сутностями Room і доменними моделями. */

fun StorageUnitEntity.toDomain() = StorageUnit(
    id, name, chemistry, nominalCapacityKwh, capacityAh, cellsInSeries, maxPowerKw,
    stateOfHealth, internalResistanceOhm, thermalTimeConstantH, enabled, heatCapacityJPerK
)

fun StorageUnit.toEntity() = StorageUnitEntity(
    id, name, chemistry, nominalCapacityKwh, capacityAh, cellsInSeries, maxPowerKw,
    stateOfHealth, internalResistanceOhm, thermalTimeConstantH, enabled, heatCapacityJPerK
)

fun UnitTelemetry.toEntity() = TelemetryEntity(
    unitId = unitId, timestamp = timestamp, soc = soc, voltage = voltage, current = current,
    powerKw = powerKw, temperature = temperature, cellMaxV = cellMaxV, cellMinV = cellMinV
)

fun TelemetryEntity.toDomain() = UnitTelemetry(
    unitId, timestamp, soc, voltage, current, powerKw, temperature, cellMaxV, cellMinV
)

fun SystemSnapshot.toSampleEntity() = SystemSampleEntity(
    timestamp = timestamp, loadKw = loadKw, essKw = acPowerKw, gridKw = gridKw,
    averageSoc = averageSoc, maxTemperature = maxTemperature, mode = mode.name
)

fun SystemSampleEntity.toDomain() = SystemSample(
    timestamp, loadKw, essKw, gridKw, averageSoc, maxTemperature,
    runCatching { OperatingMode.valueOf(mode) }.getOrDefault(OperatingMode.IDLE)
)

fun AlarmCandidate.toEntity(at: Long) = AlarmEntity(
    alarmKey = key, type = type.name, severity = severity.name, unitId = unitId,
    message = message, value = value, threshold = threshold, raisedAt = at
)

/** Тривога в зручному для UI вигляді. */
data class Alarm(
    val id: Long,
    val type: AlarmType,
    val severity: Severity,
    val unitId: Int?,
    val message: String,
    val raisedAt: Long,
    val clearedAt: Long?,
    val acknowledgedAt: Long?
) {
    val isActive: Boolean get() = clearedAt == null
    val isAcknowledged: Boolean get() = acknowledgedAt != null
}

fun AlarmEntity.toDomain() = Alarm(
    id = id,
    type = runCatching { AlarmType.valueOf(type) }.getOrDefault(AlarmType.LOW_SOC),
    severity = runCatching { Severity.valueOf(severity) }.getOrDefault(Severity.INFO),
    unitId = unitId, message = message, raisedAt = raisedAt, clearedAt = clearedAt, acknowledgedAt = acknowledgedAt
)
