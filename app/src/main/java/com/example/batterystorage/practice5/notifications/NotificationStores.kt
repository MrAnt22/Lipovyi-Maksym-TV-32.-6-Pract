package com.example.batterystorage.practice5.notifications

import android.content.Context
import com.example.batterystorage.practice5.sensors.SensorKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private fun hhmmss(t: Long) = SimpleDateFormat("HH:mm:ss", Locale("uk", "UA")).format(Date(t))

/** Запис журналу показаних (або відфільтрованих) сповіщень. */
data class LogEntry(
    val time: Long,
    val category: NotifCategory,
    val title: String,
    val delivered: Boolean          // false — подію відфільтровано (категорію вимкнено)
) {
    val timeText get() = hhmmss(time)
}

/** Журнал сповіщень — спільний для UI та фонових Worker (той самий процес). */
object NotificationLog {
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun add(entry: LogEntry) = _entries.update { (listOf(entry) + it).take(50) }
    fun clear() { _entries.value = emptyList() }
}

/**
 * Увімкнені категорії сповіщень. Зберігаються в SharedPreferences, бо Worker
 * може спрацювати, коли екран закрито, і має знати актуальний вибір
 * користувача — так реалізовано фільтрацію подій за категоріями.
 */
object NotificationPrefs {
    private const val FILE = "p5_notification_prefs"
    private val _enabled = MutableStateFlow<Set<NotifCategory>?>(null)

    fun enabled(context: Context): StateFlow<Set<NotifCategory>?> {
        if (_enabled.value == null) _enabled.value = load(context)
        return _enabled.asStateFlow()
    }

    fun isEnabled(context: Context, c: NotifCategory) = c in (_enabled.value ?: load(context))

    fun toggle(context: Context, c: NotifCategory) {
        val current = _enabled.value ?: load(context)
        val next = if (c in current) current - c else current + c
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putStringSet("enabled", next.map { it.name }.toSet()).apply()
        _enabled.value = next
    }

    private fun load(context: Context): Set<NotifCategory> =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getStringSet("enabled", null)
            ?.mapNotNull { n -> NotifCategory.entries.firstOrNull { it.name == n } }?.toSet()
            ?: NotifCategory.schedulable.toSet()
}

// ---------------------------------------------------------------------
// Просунутий рівень: інтерактивні тривоги
// ---------------------------------------------------------------------

enum class AlertStatus(val label: String) {
    ACTIVE("Активна"),
    SNOOZED("Відкладена"),
    ACKNOWLEDGED("Підтверджена"),
    VIEWED("Переглянута")
}

data class AlertItem(
    val id: Int,
    val sensor: SensorKind?,
    val title: String,
    val message: String,
    val createdAt: Long = System.currentTimeMillis(),
    val status: AlertStatus = AlertStatus.ACTIVE,
    val snoozedUntil: Long? = null,
    val updatedAt: Long = createdAt
) {
    val notificationId get() = 5000 + id
    val timeText get() = hhmmss(createdAt)
    val updatedText get() = hhmmss(updatedAt)
    val isOpen get() = status == AlertStatus.ACTIVE || status == AlertStatus.SNOOZED
}

/**
 * Єдине джерело правди про тривоги. Його змінюють і кнопки в застосунку,
 * і кнопки дій у сповіщенні (через AlertActionReceiver), а UI підписаний на
 * StateFlow — тому стан сповіщень і інтерфейсу завжди синхронізований.
 */
object AlertStore {
    private val nextId = AtomicInteger(1)
    private val _alerts = MutableStateFlow<List<AlertItem>>(emptyList())
    val alerts: StateFlow<List<AlertItem>> = _alerts.asStateFlow()

    fun create(sensor: SensorKind?, title: String, message: String): AlertItem {
        val item = AlertItem(nextId.getAndIncrement(), sensor, title, message)
        _alerts.update { listOf(item) + it }
        return item
    }

    fun get(id: Int) = _alerts.value.firstOrNull { it.id == id }

    fun hasOpenAlertFor(sensor: SensorKind) = _alerts.value.any { it.sensor == sensor && it.isOpen }

    fun setStatus(id: Int, status: AlertStatus, snoozedUntil: Long? = null) = _alerts.update { list ->
        list.map {
            if (it.id == id) it.copy(status = status, snoozedUntil = snoozedUntil,
                updatedAt = System.currentTimeMillis()) else it
        }
    }

    fun clearClosed() = _alerts.update { list -> list.filter { it.isOpen } }
}
