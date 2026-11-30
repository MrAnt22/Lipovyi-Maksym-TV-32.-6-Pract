package com.example.batterystorage.practice4.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StationStatus(val label: String) {
    CHARGING("Заряджання"),
    DISCHARGING("Розряджання"),
    IDLE("Очікування"),
    MAINTENANCE("На обслуговуванні")
}

data class BatteryStation(
    val id: Int,
    val name: String,
    val type: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val powerKw: Int,
    val chargePercent: Int,
    val status: StationStatus,
    val lastUpdateMillis: Long
) {
    val lastUpdateText: String
        get() = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("uk", "UA"))
            .format(Date(lastUpdateMillis))
}
