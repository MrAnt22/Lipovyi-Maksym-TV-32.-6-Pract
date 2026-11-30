package com.example.batterystorage.practice5.sensors

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Групи сенсорів — використовуються для фільтрації на панелі моніторингу. */
enum class SensorGroup(val label: String) {
    BATTERY("Акумулятор"),
    MOTION("Рух і положення"),
    ENVIRONMENT("Середовище")
}

/**
 * Типи сенсорів, з якими працює практична №5.
 *
 * Для варіанту 10 «Система накопичення енергії» телефон моделює невеликий
 * накопичувач: його акумулятор має реальні датчики температури, напруги та
 * струму (доступні через BatteryManager), а апаратні сенсори (світло,
 * акселерометр, гіроскоп) моделюють умови середовища та вібрацію шафи
 * з батареями.
 *
 * @param validRange фізично можливий діапазон: значення поза ним вважаються
 *                   збоєм датчика й відкидаються (базова перевірка коректності)
 * @param defaultThreshold порогове значення за замовчуванням для сповіщень
 * @param alertBelow true — тривога, коли значення НИЖЧЕ порогу (рівень заряду)
 */
enum class SensorKind(
    val title: String,
    val unit: String,
    val group: SensorGroup,
    val validRange: ClosedFloatingPointRange<Float>,
    val defaultThreshold: Float,
    val thresholdRange: ClosedFloatingPointRange<Float>,
    val alertBelow: Boolean = false,
    val description: String
) {
    BATTERY_TEMPERATURE(
        "Температура акумулятора", "°C", SensorGroup.BATTERY,
        -20f..90f, 40f, 25f..60f,
        description = "Тепловий режим комірок; понад 40 °C пришвидшується деградація"
    ),
    BATTERY_VOLTAGE(
        "Напруга акумулятора", "В", SensorGroup.BATTERY,
        2.5f..5.0f, 4.30f, 3.5f..4.5f,
        description = "Напруга на клемах; висока напруга — ознака перезаряду"
    ),
    BATTERY_CURRENT(
        "Струм акумулятора", "мА", SensorGroup.BATTERY,
        -10_000f..10_000f, 1500f, 200f..5000f,
        description = "Додатний — заряджання, від’ємний — розряджання (за модулем)"
    ),
    BATTERY_LEVEL(
        "Рівень заряду", "%", SensorGroup.BATTERY,
        0f..100f, 20f, 5f..50f, alertBelow = true,
        description = "Стан заряду (SoC); тривога при глибокому розряді"
    ),
    LIGHT(
        "Освітленість", "лк", SensorGroup.ENVIRONMENT,
        0f..120_000f, 10_000f, 100f..40_000f,
        description = "Освітлення приміщення / пряме сонце на корпусі"
    ),
    ACCELERATION(
        "Вібрація (модуль прискорення)", "м/с²", SensorGroup.MOTION,
        0f..80f, 12f, 10f..30f,
        description = "Модуль вектора акселерометра; ≈ 9,8 у спокої"
    ),
    GYROSCOPE(
        "Кутова швидкість", "рад/с", SensorGroup.MOTION,
        0f..40f, 2f, 0.5f..10f,
        description = "Модуль вектора гіроскопа — обертання / удари по шафі"
    );

    /** Коротка назва для чипів і таблиць. */
    val shortTitle: String
        get() = when (this) {
            BATTERY_TEMPERATURE -> "Температура"; BATTERY_VOLTAGE -> "Напруга"
            BATTERY_CURRENT -> "Струм"; BATTERY_LEVEL -> "Заряд"; LIGHT -> "Освітленість"
            ACCELERATION -> "Вібрація"; GYROSCOPE -> "Гіроскоп"
        }

    /** Перевірка показника на коректність (NaN, нескінченність, вихід за діапазон). */
    fun isValid(value: Float): Boolean = value.isFinite() && value in validRange

    /** Чи порушує значення поріг з урахуванням напрямку (вище / нижче). */
    fun exceeds(value: Float, threshold: Float): Boolean {
        val v = if (this == BATTERY_CURRENT) kotlin.math.abs(value) else value // струм — за модулем
        return if (alertBelow) v < threshold else v > threshold
    }

    fun format(value: Float): String = when (this) {
        BATTERY_VOLTAGE -> "%.2f".format(Locale.US, value)
        BATTERY_CURRENT, BATTERY_LEVEL, LIGHT -> "%.0f".format(Locale.US, value)
        else -> "%.1f".format(Locale.US, value)
    }

    fun formatWithUnit(value: Float) = "${format(value)} $unit"
}

/** Одне вимірювання сенсора. */
data class SensorReading(
    val kind: SensorKind,
    val value: Float,
    val timestamp: Long = System.currentTimeMillis()
) {
    val timeText: String
        get() = SimpleDateFormat("HH:mm:ss", Locale("uk", "UA")).format(Date(timestamp))
}

/** Тривимірний вектор (акселерометр, гіроскоп). */
data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    val magnitude: Float get() = kotlin.math.sqrt(x * x + y * y + z * z)
}
