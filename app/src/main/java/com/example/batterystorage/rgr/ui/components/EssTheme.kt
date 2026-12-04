package com.example.batterystorage.rgr.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.domain.UnitState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Кольорова схема Material 3 для модуля РГР: базовий тон — синьо-зелений («енергетичний»). */
private val EssLight = lightColorScheme(
    primary = Color(0xFF00696E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF0F5),
    onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6365),
    secondaryContainer = Color(0xFFCCE8E9),
    tertiary = Color(0xFF8B5000),
    tertiaryContainer = Color(0xFFFFDCBE),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    background = Color(0xFFF7FAFA),
    surface = Color(0xFFF7FAFA),
    surfaceVariant = Color(0xFFDAE4E5),
    surfaceContainer = Color(0xFFECF2F2),
    surfaceContainerHigh = Color(0xFFE6ECEC),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC8C9)
)

private val EssDark = darkColorScheme(
    primary = Color(0xFF80D4D9),
    onPrimary = Color(0xFF003739),
    primaryContainer = Color(0xFF004F53),
    secondary = Color(0xFFB0CCCD),
    tertiary = Color(0xFFFFB870),
    error = Color(0xFFFFB4AB)
)

@Composable
fun EssTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) EssDark else EssLight, content = content)
}

/** Семантичні кольори: заряд, розряд, мережа, навантаження. */
object EssColors {
    val Charge = Color(0xFF2E7D32)
    val Discharge = Color(0xFFE65100)
    val Grid = Color(0xFF1565C0)
    val Load = Color(0xFF6A1B9A)
    val Soc = Color(0xFF00838F)
    val Temperature = Color(0xFFC62828)
    val Ok = Color(0xFF2E7D32)
    val Warning = Color(0xFFF9A825)
    val Critical = Color(0xFFC62828)

    fun forSeverity(s: Severity) = when (s) {
        Severity.CRITICAL -> Critical
        Severity.WARNING -> Warning
        Severity.INFO -> Grid
    }

    fun forState(s: UnitState) = when (s) {
        UnitState.CHARGING -> Charge
        UnitState.DISCHARGING -> Discharge
        UnitState.IDLE -> Color(0xFF607D8B)
        UnitState.OFFLINE -> Color(0xFF9E9E9E)
    }

    /** Колір рівня заряду: червоний < 20 %, бурштиновий < 40 %, інакше зелений. */
    fun forSoc(soc: Double) = when {
        soc < 20 -> Critical
        soc < 40 -> Warning
        else -> Ok
    }
}

/** Форматування чисел з українським десятковим роздільником (кома). */
fun Double.fmt(digits: Int = 1): String =
    String.format(Locale.US, "%.${digits}f", this).replace('.', ',').replace("-", "−")

fun Long.timeLabel(pattern: String = "HH:mm"): String = SimpleDateFormat(pattern, Locale("uk")).format(Date(this))

/**
 * Українська форма іменника після числівника: 1 запис, 2 записи, 5 записів, 11 записів, 21 запис.
 * @param one форма для 1, 21, 31…; @param few — для 2–4, 22–24…; @param many — для решти.
 */
fun pluralUk(n: Int, one: String, few: String, many: String): String {
    val m100 = kotlin.math.abs(n) % 100
    val m10 = m100 % 10
    return when {
        m100 in 11..14 -> many
        m10 == 1 -> one
        m10 in 2..4 -> few
        else -> many
    }
}

/** «5 записів», «1 пакет», «3 пакети». */
fun countUk(n: Int, one: String, few: String, many: String) = "$n ${pluralUk(n, one, few, many)}"

/** Час події: лише «HH:mm», якщо подія того ж дня, що й [reference], інакше з датою. */
fun Long.timeLabelRelative(reference: Long): String {
    val day = { t: Long -> java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(t)) }
    return if (day(this) == day(reference)) timeLabel("HH:mm") else timeLabel("dd.MM HH:mm")
}

/** Тривалість у годинах → «2 год 15 хв». */
fun formatHours(h: Double): String {
    val total = (h * 60).toInt()
    val hh = total / 60
    val mm = total % 60
    return if (hh > 0) "$hh год $mm хв" else "$mm хв"
}
