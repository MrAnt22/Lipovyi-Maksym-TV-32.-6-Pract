package com.example.batterystorage.practice5.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Логіка дій над тривогою. Викликається і з BroadcastReceiver (кнопки
 * у сповіщенні — без відкриття застосунку), і з UI. Обидва шляхи
 * змінюють AlertStore, тому інтерфейс оновлюється автоматично.
 */
object AlertActions {
    const val SNOOZE_MINUTES = 1L

    fun acknowledge(context: Context, id: Int) {
        val alert = AlertStore.get(id) ?: return
        AlertStore.setStatus(id, AlertStatus.ACKNOWLEDGED)
        WorkManager.getInstance(context).cancelUniqueWork("p5_snooze_$id")
        NotificationHelper.cancelAlert(context, alert)
    }

    fun snooze(context: Context, id: Int) {
        val alert = AlertStore.get(id) ?: return
        val until = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(SNOOZE_MINUTES)
        AlertStore.setStatus(id, AlertStatus.SNOOZED, snoozedUntil = until)
        NotificationHelper.cancelAlert(context, alert)
        // Через хвилину WorkManager знову покаже сповіщення
        val request = OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInitialDelay(SNOOZE_MINUTES, TimeUnit.MINUTES)
            .setInputData(workDataOf(NotificationHelper.EXTRA_ALERT_ID to id))
            .addTag(SnoozeWorker.TAG)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("p5_snooze_$id", ExistingWorkPolicy.REPLACE, request)
    }

    fun markViewed(context: Context, id: Int) {
        val alert = AlertStore.get(id) ?: return
        if (alert.status == AlertStatus.ACTIVE || alert.status == AlertStatus.SNOOZED) {
            AlertStore.setStatus(id, AlertStatus.VIEWED)
            WorkManager.getInstance(context).cancelUniqueWork("p5_snooze_$id")
            NotificationHelper.cancelAlert(context, alert)
        }
    }

    /** Повторний показ відкладеної тривоги. */
    fun reactivate(context: Context, id: Int) {
        val alert = AlertStore.get(id) ?: return
        if (alert.status != AlertStatus.SNOOZED) return   // уже підтверджено — не показуємо
        AlertStore.setStatus(id, AlertStatus.ACTIVE)
        AlertStore.get(id)?.let { NotificationHelper.showAlert(context, it) }
    }
}

/** Приймає натискання кнопок дій у сповіщенні тривоги. */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(NotificationHelper.EXTRA_ALERT_ID, -1)
        if (id < 0) return
        when (intent.action) {
            ACTION_ACK -> AlertActions.acknowledge(context, id)
            ACTION_SNOOZE -> AlertActions.snooze(context, id)
        }
    }

    companion object {
        const val ACTION_ACK = "com.example.batterystorage.p5.ACK"
        const val ACTION_SNOOZE = "com.example.batterystorage.p5.SNOOZE"
    }
}

/** Worker, що повертає відкладену тривогу. */
class SnoozeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getInt(NotificationHelper.EXTRA_ALERT_ID, -1)
        if (id >= 0) AlertActions.reactivate(applicationContext, id)
        return Result.success()
    }

    companion object { const val TAG = "p5_snooze" }
}

/**
 * Worker середнього рівня: показує заплановане сповіщення певної категорії.
 * Перед показом перевіряє, чи категорія ще увімкнена (фільтрація).
 */
class ScheduledNotificationWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val category = NotifCategory.valueOf(inputData.getString(KEY_CATEGORY) ?: return Result.failure())
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val text = inputData.getString(KEY_TEXT).orEmpty()
        val enabled = NotificationPrefs.isEnabled(applicationContext, category)
        val shown = enabled && NotificationHelper.show(
            applicationContext, 4100 + category.ordinal * 100 + (id.hashCode() and 0x3F),
            category, title, text
        )
        NotificationLog.add(LogEntry(System.currentTimeMillis(), category, title, delivered = shown))
        return Result.success()
    }

    companion object {
        const val TAG = "p5_scheduled"
        const val KEY_CATEGORY = "category"
        const val KEY_TITLE = "title"
        const val KEY_TEXT = "text"
        const val KEY_DELAY = "delay"
    }
}
