package com.example.batterystorage.rgr.domain

/**
 * Перевірка налаштувань керування перед відправленням команди.
 * Повертає мапу «поле → текст помилки»; порожня мапа означає, що налаштування коректні.
 */
object SettingsValidator {
    const val FIELD_MANUAL = "manualPowerKw"
    const val FIELD_THRESHOLD = "peakThresholdKw"
    const val FIELD_SOC_MIN = "socMin"
    const val FIELD_SOC_MAX = "socMax"

    /** Мінімальний робочий діапазон SoC, п. п. */
    const val MIN_SOC_WINDOW = 30.0

    /** Найбільший допустимий поріг піку: 1000 кВт або 2,5 потужності перетворювача для великих об'єктів. */
    fun maxThreshold(s: ControlSettings): Double = maxOf(1000.0, 2.5 * s.maxChargeKw)

    fun validate(s: ControlSettings): Map<String, String> {
        val e = linkedMapOf<String, String>()
        if (!s.manualPowerKw.isFinite() || s.manualPowerKw <= 0.0) e[FIELD_MANUAL] = "Потужність має бути більшою за 0"
        else if (s.manualPowerKw > s.maxChargeKw) e[FIELD_MANUAL] = "Не більше ${s.maxChargeKw.toInt()} кВт (межа перетворювача)"

        if (!s.peakThresholdKw.isFinite() || s.peakThresholdKw < 50.0) e[FIELD_THRESHOLD] = "Поріг — щонайменше 50 кВт"
        else if (s.peakThresholdKw > maxThreshold(s)) e[FIELD_THRESHOLD] = "Поріг — не більше ${maxThreshold(s).toInt()} кВт"

        if (s.socMin !in 5.0..40.0) e[FIELD_SOC_MIN] = "Мінімальний SoC: від 5 до 40 %"
        if (s.socMax !in 60.0..100.0) e[FIELD_SOC_MAX] = "Максимальний SoC: від 60 до 100 %"
        if (FIELD_SOC_MIN !in e && FIELD_SOC_MAX !in e && s.socMax - s.socMin < MIN_SOC_WINDOW) {
            e[FIELD_SOC_MAX] = "Різниця між межами SoC — не менше ${MIN_SOC_WINDOW.toInt()} п. п."
        }
        return e
    }

    /** Розбір числа з поля введення: допускає кому як десятковий роздільник. */
    fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
