package com.example.batterystorage.practice4.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Робочий стан накопичувача енергії. */
enum class StationStatus(val label: String) {
    CHARGING("Заряджання"),
    DISCHARGING("Розряджання"),
    IDLE("Очікування"),
    MAINTENANCE("На обслуговуванні")
}

/**
 * Станція накопичення енергії (Battery Storage) — об'єкт, що показується
 * у списку (LazyColumn) і на мапі (маркер).
 */
data class BatteryStation(
    val id: Int,
    val name: String,
    val type: String,              // тип акумуляторної технології
    val description: String,       // короткий опис для картки
    val latitude: Double,
    val longitude: Double,
    val powerKw: Int,              // номінальна потужність, кВт
    val chargePercent: Int,        // поточний рівень заряду, %
    val status: StationStatus,
    val lastUpdateMillis: Long     // час останнього оновлення (для сортування за датою)
) {
    /** Дата у форматі для відображення в UI. */
    val lastUpdateText: String
        get() = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("uk", "UA"))
            .format(Date(lastUpdateMillis))
}
