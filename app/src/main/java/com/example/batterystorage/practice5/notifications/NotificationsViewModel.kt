package com.example.batterystorage.practice5.notifications

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.batterystorage.practice5.sensors.SensorHub
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorReading
import com.example.batterystorage.practice5.sensors.ThresholdStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Заплановане сповіщення (середній рівень), відновлене з тегів WorkManager. */
data class ScheduledItem(
    val id: String,
    val category: NotifCategory,
    val fireAt: Long,
    val state: WorkInfo.State
) {
    val fireAtText: String get() = SimpleDateFormat("HH:mm:ss", Locale("uk", "UA")).format(Date(fireAt))
    val stateLabel: String
        get() = when (state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> "очікує"
            WorkInfo.State.RUNNING -> "виконується"
            WorkInfo.State.SUCCEEDED -> "виконано"
            WorkInfo.State.FAILED -> "помилка"
            WorkInfo.State.CANCELLED -> "скасовано"
        }
}

/** Заготовлені події для демонстрації тривог на емуляторі. */
enum class SimulatedEvent(val sensor: SensorKind, val title: String, val message: String) {
    OVERHEAT(SensorKind.BATTERY_TEMPERATURE, "Перегрів модуля №3: 47,5 °C",
        "Температура батарейного модуля №3 перевищила поріг. Рекомендується знизити струм заряджання."),
    DEEP_DISCHARGE(SensorKind.BATTERY_LEVEL, "Глибокий розряд: 12 %",
        "Рівень заряду накопичувача нижче мінімально допустимого. Перейдіть на заряджання від мережі."),
    OVERVOLTAGE(SensorKind.BATTERY_VOLTAGE, "Перенапруга комірки: 4,41 В",
        "Напруга комірки перевищує 4,30 В. BMS обмежила заряджання.")
}

/** ViewModel практичного заняття №18 (локальні сповіщення). */
class NotificationsViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx get() = getApplication<Application>()
    private val workManager = WorkManager.getInstance(app)

    init { NotificationHelper.createChannels(app) }

    private val _permission = MutableStateFlow(NotificationHelper.hasPermission(app))
    val permission: StateFlow<Boolean> = _permission.asStateFlow()
    fun refreshPermission() { _permission.value = NotificationHelper.hasPermission(ctx) }

    /** Актуальні показники сенсорів (спільний потік із №17). */
    val latest: StateFlow<Map<SensorKind, SensorReading>> = SensorHub.latest(app)

    // ---------------- Базовий рівень ----------------
    private val _sentCount = MutableStateFlow(0)
    val sentCount: StateFlow<Int> = _sentCount.asStateFlow()

    private val _timerLeft = MutableStateFlow<Int?>(null)
    val timerLeft: StateFlow<Int?> = _timerLeft.asStateFlow()
    private var timerJob: Job? = null

    private fun statusText(): String {
        val m = latest.value
        val level = m[SensorKind.BATTERY_LEVEL]?.let { SensorKind.BATTERY_LEVEL.formatWithUnit(it.value) } ?: "—"
        val temp = m[SensorKind.BATTERY_TEMPERATURE]?.let { SensorKind.BATTERY_TEMPERATURE.formatWithUnit(it.value) } ?: "—"
        return "Рівень заряду: $level, температура: $temp"
    }

    fun sendNow() {
        val ok = NotificationHelper.show(
            ctx, NotificationHelper.BASIC_ID, NotifCategory.GENERAL,
            "Battery Storage: стан накопичувача", statusText()
        )
        if (ok) _sentCount.value++
        NotificationLog.add(LogEntry(System.currentTimeMillis(), NotifCategory.GENERAL,
            "Стан накопичувача (кнопка)", ok))
    }

    /** Таймер: зворотний відлік у корутині, після завершення — сповіщення. */
    fun startTimer(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (s in seconds downTo 1) { _timerLeft.value = s; delay(1000) }
            _timerLeft.value = null
            val ok = NotificationHelper.show(
                ctx, NotificationHelper.BASIC_ID + 1, NotifCategory.GENERAL,
                "Таймер перевірки завершено", "Плановий цикл контролю ($seconds с) виконано. ${statusText()}"
            )
            if (ok) _sentCount.value++
            NotificationLog.add(LogEntry(System.currentTimeMillis(), NotifCategory.GENERAL,
                "Таймер перевірки завершено", ok))
        }
    }

    fun cancelTimer() { timerJob?.cancel(); _timerLeft.value = null }

    // ---------------- Середній рівень ----------------
    val enabledCategories: StateFlow<Set<NotifCategory>?> = NotificationPrefs.enabled(app)
    fun toggleCategory(c: NotifCategory) = NotificationPrefs.toggle(ctx, c)

    /** Список запланованих задач: WorkManager сам віддає Flow зі станами. */
    val scheduled: StateFlow<List<ScheduledItem>> =
        workManager.getWorkInfosByTagFlow(ScheduledNotificationWorker.TAG)
            .map { infos -> infos.mapNotNull { it.toItem() }.sortedBy { it.fireAt } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val log: StateFlow<List<LogEntry>> = NotificationLog.entries

    private fun WorkInfo.toItem(): ScheduledItem? {
        val cat = tags.firstOrNull { it.startsWith("cat:") }?.removePrefix("cat:")
            ?.let { n -> NotifCategory.entries.firstOrNull { it.name == n } } ?: return null
        val at = tags.firstOrNull { it.startsWith("at:") }?.removePrefix("at:")?.toLongOrNull() ?: 0L
        return ScheduledItem(id.toString(), cat, at, state)
    }

    fun schedule(category: NotifCategory, delaySeconds: Long) {
        val (title, text) = when (category) {
            NotifCategory.TEMPERATURE -> "Повідомлення про температуру" to
                "Температура стелажа №2 досягла 41 °C. Перевірте систему охолодження."
            NotifCategory.CHARGE -> "Заряд накопичувача" to
                "Заряджання завершено: 100 %. Напруга модулів 4,18 В."
            else -> "Нагадування про обслуговування" to
                "Сьогодні плановий огляд BMS та калібрування датчиків струму."
        }
        val fireAt = System.currentTimeMillis() + delaySeconds * 1000
        val request = OneTimeWorkRequestBuilder<ScheduledNotificationWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setInputData(workDataOf(
                ScheduledNotificationWorker.KEY_CATEGORY to category.name,
                ScheduledNotificationWorker.KEY_TITLE to title,
                ScheduledNotificationWorker.KEY_TEXT to text
            ))
            .addTag(ScheduledNotificationWorker.TAG)
            .addTag("cat:${category.name}")
            .addTag("at:$fireAt")
            .build()
        workManager.enqueue(request)
    }

    /** Планує по одному сповіщенню для кожної вибраної категорії (через 10, 20, 30 с). */
    fun scheduleBatch() {
        val enabled = enabledCategories.value ?: return
        NotifCategory.schedulable.filter { it in enabled }
            .forEachIndexed { i, c -> schedule(c, 10L * (i + 1)) }
    }

    fun cancelScheduled() {
        workManager.cancelAllWorkByTag(ScheduledNotificationWorker.TAG)
        workManager.pruneWork()
    }

    // ---------------- Просунутий рівень ----------------
    val alerts: StateFlow<List<AlertItem>> = AlertStore.alerts
    val thresholds: StateFlow<Map<SensorKind, Float>> = ThresholdStore.thresholds

    private val _autoMonitor = MutableStateFlow(false)
    val autoMonitor: StateFlow<Boolean> = _autoMonitor.asStateFlow()
    private var autoJob: Job? = null

    private val _monitorNotification = MutableStateFlow(false)
    val monitorNotification: StateFlow<Boolean> = _monitorNotification.asStateFlow()
    private var monitorJob: Job? = null

    private fun liveSuffix(): String = "\nПоточні показники — ${statusText()}"

    fun simulate(event: SimulatedEvent) {
        val alert = AlertStore.create(event.sensor, event.title, event.message + liveSuffix())
        NotificationHelper.showAlert(ctx, alert)
    }

    /**
     * Автоматичний моніторинг: при кожному новому показнику порівнюємо його
     * з порогом; якщо поріг порушено і відкритої тривоги ще немає — створюємо.
     */
    fun toggleAutoMonitor() {
        if (autoJob?.isActive == true) {
            autoJob?.cancel(); _autoMonitor.value = false; return
        }
        _autoMonitor.value = true
        autoJob = viewModelScope.launch {
            combine(latest, thresholds) { l, t -> l to t }.collect { (readings, limits) ->
                readings.values.forEach { r ->
                    val limit = limits.getValue(r.kind)
                    if (r.kind.exceeds(r.value, limit) && !AlertStore.hasOpenAlertFor(r.kind)) {
                        val dir = if (r.kind.alertBelow) "нижче" else "вище"
                        val alert = AlertStore.create(
                            r.kind, "${r.kind.title}: ${r.kind.formatWithUnit(r.value)}",
                            "Значення $dir порогу ${r.kind.formatWithUnit(limit)}." + liveSuffix()
                        )
                        NotificationHelper.showAlert(ctx, alert)
                    }
                }
            }
        }
    }

    /** Постійне сповіщення з показниками, що оновлюється кожні 2 с. */
    fun toggleMonitorNotification() {
        if (monitorJob?.isActive == true) {
            monitorJob?.cancel(); _monitorNotification.value = false
            NotificationHelper.cancelMonitor(ctx); return
        }
        _monitorNotification.value = true
        monitorJob = viewModelScope.launch {
            NotificationHelper.showMonitor(ctx, latest.value)
            latest.sample(2000).collect { NotificationHelper.showMonitor(ctx, it) }
        }
    }

    fun acknowledge(id: Int) = AlertActions.acknowledge(ctx, id)
    fun snooze(id: Int) = AlertActions.snooze(ctx, id)
    fun markViewed(id: Int) = AlertActions.markViewed(ctx, id)
    fun clearClosed() = AlertStore.clearClosed()

    override fun onCleared() {
        NotificationHelper.cancelMonitor(ctx)
        super.onCleared()
    }
}
