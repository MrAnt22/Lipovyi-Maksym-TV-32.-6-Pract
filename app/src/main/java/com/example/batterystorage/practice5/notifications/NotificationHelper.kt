package com.example.batterystorage.practice5.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.batterystorage.MainActivity
import com.example.batterystorage.R
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorReading

/**
 * Категорії сповіщень. Кожна категорія — окремий канал (NotificationChannel)
 * зі своєю важливістю (пріоритетом) і звуком. Починаючи з Android 8.0
 * важливість і звук задаються саме каналом, а користувач може змінити їх
 * у системних налаштуваннях.
 */
enum class NotifCategory(
    val channelId: String,
    val label: String,
    val description: String,
    val importance: Int,
    val sound: Sound
) {
    GENERAL("p5_general", "Загальні повідомлення",
        "Прості повідомлення про стан накопичувача", NotificationManager.IMPORTANCE_DEFAULT, Sound.DEFAULT),
    TEMPERATURE("p5_temperature", "Повідомлення про температуру",
        "Перегрів або переохолодження батарейних модулів", NotificationManager.IMPORTANCE_HIGH, Sound.ALARM),
    CHARGE("p5_charge", "Заряд і напруга",
        "Низький рівень заряду, перенапруга, завершення заряджання", NotificationManager.IMPORTANCE_DEFAULT, Sound.DEFAULT),
    MAINTENANCE("p5_maintenance", "Нагадування про обслуговування",
        "Планові огляди та калібрування BMS", NotificationManager.IMPORTANCE_LOW, Sound.SILENT),
    ALERTS("p5_alerts", "Інтерактивні тривоги",
        "Тривоги з кнопками «Підтвердити», «Відкласти», «Деталі»", NotificationManager.IMPORTANCE_HIGH, Sound.ALARM),
    MONITOR("p5_monitor", "Моніторинг у реальному часі",
        "Постійне сповіщення з актуальними показниками сенсорів", NotificationManager.IMPORTANCE_LOW, Sound.SILENT);

    enum class Sound(val label: String) { DEFAULT("стандартний"), ALARM("сигнал тривоги"), SILENT("без звуку") }

    val importanceLabel: String
        get() = when (importance) {
            NotificationManager.IMPORTANCE_HIGH -> "високий"
            NotificationManager.IMPORTANCE_DEFAULT -> "звичайний"
            else -> "низький"
        }

    companion object {
        /** Категорії, які користувач може вмикати/вимикати на середньому рівні. */
        val schedulable = listOf(TEMPERATURE, CHARGE, MAINTENANCE)
    }
}

object NotificationHelper {

    const val GROUP_ALERTS = "p5_alerts_group"
    private const val SUMMARY_ID = 4999
    const val MONITOR_ID = 4998
    const val BASIC_ID = 4001
    const val EXTRA_ALERT_ID = "p5_alert_id"

    /** Створення всіх каналів. Повторний виклик безпечний (канал не дублюється). */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        NotifCategory.entries.forEach { c ->
            val channel = NotificationChannel(c.channelId, c.label, c.importance).apply {
                description = c.description
                when (c.sound) {
                    NotifCategory.Sound.ALARM -> {
                        setSound(
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                        )
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 400, 200, 400)
                    }
                    NotifCategory.Sound.SILENT -> setSound(null, null)
                    NotifCategory.Sound.DEFAULT -> Unit
                }
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** Android 13+ вимагає дозволу POST_NOTIFICATIONS під час виконання. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** PendingIntent, що відкриває застосунок (натискання на сповіщення). */
    private fun openAppIntent(context: Context, alertId: Int? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            alertId?.let { putExtra(EXTRA_ALERT_ID, it) }
        }
        return PendingIntent.getActivity(
            context, alertId ?: 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Спільний метод показу простого сповіщення в каналі категорії. */
    fun show(context: Context, id: Int, category: NotifCategory, title: String, text: String): Boolean {
        createChannels(context)
        if (!hasPermission(context)) return false
        val builder = NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // priority — для Android 7.1 і нижче; на новіших версіях діє важливість каналу
            .setPriority(
                when (category.importance) {
                    NotificationManager.IMPORTANCE_HIGH -> NotificationCompat.PRIORITY_HIGH
                    NotificationManager.IMPORTANCE_LOW -> NotificationCompat.PRIORITY_LOW
                    else -> NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setCategory(
                if (category == NotifCategory.MAINTENANCE) NotificationCompat.CATEGORY_REMINDER
                else NotificationCompat.CATEGORY_STATUS
            )
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, builder.build())
        return true
    }

    // ------------------------------------------------------------------
    // Просунутий рівень: інтерактивні сповіщення з кнопками дій
    // ------------------------------------------------------------------

    private fun actionIntent(context: Context, action: String, alertId: Int): PendingIntent {
        val intent = Intent(context, AlertActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ALERT_ID, alertId)
        }
        // requestCode унікальний для пари (тривога, дія), інакше PendingIntent перезапишуться
        return PendingIntent.getBroadcast(
            context, alertId * 10 + if (action == AlertActionReceiver.ACTION_ACK) 1 else 2, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Будує сповіщення тривоги з трьома діями. Винесено окремо — використовується в тестах. */
    fun buildAlert(context: Context, alert: AlertItem): NotificationCompat.Builder =
        NotificationCompat.Builder(context, NotifCategory.ALERTS.channelId)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle(alert.title)
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setGroup(GROUP_ALERTS)
            .setWhen(alert.createdAt)
            .setShowWhen(true)
            .setContentIntent(openAppIntent(context, alert.id))
            .setAutoCancel(true)
            .addAction(0, "Підтвердити", actionIntent(context, AlertActionReceiver.ACTION_ACK, alert.id))
            .addAction(0, "Відкласти 1 хв", actionIntent(context, AlertActionReceiver.ACTION_SNOOZE, alert.id))
            .addAction(0, "Деталі", openAppIntent(context, alert.id))

    fun showAlert(context: Context, alert: AlertItem): Boolean {
        createChannels(context)
        if (!hasPermission(context)) return false
        val nm = NotificationManagerCompat.from(context)
        @Suppress("MissingPermission")
        nm.notify(alert.notificationId, buildAlert(context, alert).build())
        updateSummary(context)
        return true
    }

    fun cancelAlert(context: Context, alert: AlertItem) {
        NotificationManagerCompat.from(context).cancel(alert.notificationId)
        updateSummary(context)
    }

    /** Підсумкове сповіщення групи: кілька тривог згортаються в одну «пачку». */
    private fun updateSummary(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        val active = AlertStore.alerts.value.filter { it.status == AlertStatus.ACTIVE }
        if (active.size < 2 || !hasPermission(context)) {
            nm.cancel(SUMMARY_ID); return
        }
        val style = NotificationCompat.InboxStyle().setSummaryText("Активних тривог: ${active.size}")
        active.take(5).forEach { style.addLine(it.title) }
        val summary = NotificationCompat.Builder(context, NotifCategory.ALERTS.channelId)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle("Battery Storage: ${active.size} тривоги")
            .setStyle(style)
            .setGroup(GROUP_ALERTS)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        nm.notify(SUMMARY_ID, summary)
    }

    /** Постійне сповіщення з актуальними показниками (оновлюється без звуку). */
    fun showMonitor(context: Context, readings: Map<SensorKind, SensorReading>) {
        createChannels(context)
        if (!hasPermission(context)) return
        val lines = listOf(
            SensorKind.BATTERY_LEVEL, SensorKind.BATTERY_TEMPERATURE,
            SensorKind.BATTERY_VOLTAGE, SensorKind.BATTERY_CURRENT
        ).mapNotNull { k -> readings[k]?.let { "${k.title}: ${k.formatWithUnit(it.value)}" } }
        val text = lines.joinToString("\n").ifEmpty { "Очікування даних сенсорів…" }
        val n = NotificationCompat.Builder(context, NotifCategory.MONITOR.channelId)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle("Моніторинг накопичувача")
            .setContentText(lines.firstOrNull() ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)      // оновлення без повторного звуку/вібрації
            .setContentIntent(openAppIntent(context))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(MONITOR_ID, n)
    }

    fun cancelMonitor(context: Context) = NotificationManagerCompat.from(context).cancel(MONITOR_ID)
}
