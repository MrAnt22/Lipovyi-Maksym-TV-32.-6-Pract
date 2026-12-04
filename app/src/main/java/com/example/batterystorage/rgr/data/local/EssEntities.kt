package com.example.batterystorage.rgr.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Паспорт батарейної стійки. */
@Entity(tableName = "storage_units")
data class StorageUnitEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val chemistry: String,
    val nominalCapacityKwh: Double,
    val capacityAh: Double,
    val cellsInSeries: Int,
    val maxPowerKw: Double,
    val stateOfHealth: Double,
    val internalResistanceOhm: Double,
    val thermalTimeConstantH: Double,
    val enabled: Boolean,
    /** Додано у версії схеми 2 (масштабування моделі для об'єктів різної потужності). */
    @ColumnInfo(defaultValue = "1000000.0") val heatCapacityJPerK: Double = 1.0e6
)

/** Телеметрія стійки в момент часу. synced = true після успішного вивантаження на сервер. */
@Entity(
    tableName = "unit_telemetry",
    foreignKeys = [ForeignKey(
        entity = StorageUnitEntity::class,
        parentColumns = ["id"],
        childColumns = ["unitId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["unitId", "timestamp"]), Index(value = ["synced"])]
)
data class TelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val unitId: Int,
    val timestamp: Long,
    val soc: Double,
    val voltage: Double,
    val current: Double,
    val powerKw: Double,
    val temperature: Double,
    val cellMaxV: Double,
    val cellMinV: Double,
    val synced: Boolean = false
)

/** Системний запис: баланс потужностей (essKw — на боці змінного струму) і агреговані показники. */
@Entity(tableName = "system_samples", indices = [Index(value = ["timestamp"], unique = true)])
data class SystemSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val loadKw: Double,
    val essKw: Double,
    val gridKw: Double,
    val averageSoc: Double,
    val maxTemperature: Double,
    val mode: String
)

/** Тривога. clearedAt — момент зникнення умови, acknowledgedAt — підтвердження оператором. */
@Entity(tableName = "alarms", indices = [Index(value = ["alarmKey"]), Index(value = ["raisedAt"])])
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmKey: String,
    val type: String,
    val severity: String,
    val unitId: Int?,
    val message: String,
    val value: Double,
    val threshold: Double,
    val raisedAt: Long,
    val clearedAt: Long? = null,
    val acknowledgedAt: Long? = null
)

/** Журнал команд оператора (аудит дій керування). */
@Entity(tableName = "control_commands", indices = [Index(value = ["timestamp"])])
data class ControlCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val mode: String,
    val manualPowerKw: Double,
    val peakThresholdKw: Double,
    val socMin: Double,
    val socMax: Double,
    val note: String,
    val synced: Boolean = false
)
