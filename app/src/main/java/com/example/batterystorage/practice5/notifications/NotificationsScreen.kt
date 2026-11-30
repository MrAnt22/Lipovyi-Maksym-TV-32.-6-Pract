package com.example.batterystorage.practice5.notifications

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorReading
import com.example.batterystorage.practice5.ui.LevelScaffold
import com.example.batterystorage.practice5.ui.SectionCard

/** Практичне заняття №18: локальні сповіщення. */
@Composable
fun NotificationsScreen(onBack: () -> Unit, viewModel: NotificationsViewModel = viewModel()) {
    val context = LocalContext.current
    val permission by viewModel.permission.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()

    // Запит дозволу POST_NOTIFICATIONS (Android 13+)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshPermission()
    }
    LaunchedEffect(Unit) {
        if (!permission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LevelScaffold("ПЗ №18 · Сповіщення", onBack) { level ->
        Column(Modifier.fillMaxSize()) {
            if (!permission) PermissionBanner {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            when (level) {
                0 -> {
                    val sent by viewModel.sentCount.collectAsStateWithLifecycle()
                    val left by viewModel.timerLeft.collectAsStateWithLifecycle()
                    BasicNotificationsContent(sent, left, latest, viewModel::sendNow,
                        viewModel::startTimer, viewModel::cancelTimer)
                }
                1 -> {
                    val enabled by viewModel.enabledCategories.collectAsStateWithLifecycle()
                    val scheduled by viewModel.scheduled.collectAsStateWithLifecycle()
                    val log by viewModel.log.collectAsStateWithLifecycle()
                    MediumNotificationsContent(
                        enabled = enabled.orEmpty(), scheduled = scheduled, log = log,
                        onToggle = viewModel::toggleCategory,
                        onSchedule = viewModel::schedule,
                        onBatch = viewModel::scheduleBatch,
                        onCancel = viewModel::cancelScheduled,
                        onOpenChannel = { c ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .putExtra(Settings.EXTRA_CHANNEL_ID, c.channelId))
                            }
                        }
                    )
                }
                else -> {
                    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
                    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
                    val auto by viewModel.autoMonitor.collectAsStateWithLifecycle()
                    val monitor by viewModel.monitorNotification.collectAsStateWithLifecycle()
                    AdvancedNotificationsContent(
                        alerts, latest, thresholds, auto, monitor,
                        onSimulate = viewModel::simulate,
                        onAuto = viewModel::toggleAutoMonitor,
                        onMonitor = viewModel::toggleMonitorNotification,
                        onAck = viewModel::acknowledge,
                        onSnooze = viewModel::snooze,
                        onView = viewModel::markViewed,
                        onClear = viewModel::clearClosed
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(onRequest: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Сповіщення заборонені — система не покаже їх.", Modifier.weight(1f))
            TextButton(onClick = onRequest) { Text("Дозволити") }
        }
    }
}

// =====================================================================
// Базовий: сповіщення за кнопкою або після таймера
// =====================================================================
@Composable
fun BasicNotificationsContent(
    sentCount: Int,
    timerLeft: Int?,
    latest: Map<SensorKind, SensorReading>,
    onSend: () -> Unit,
    onTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Миттєве сповіщення (NotificationManager)") {
            Text("Заголовок: «Battery Storage: стан накопичувача»", style = MaterialTheme.typography.bodySmall)
            Text("Текст: рівень заряду ${fmt(latest, SensorKind.BATTERY_LEVEL)}, " +
                "температура ${fmt(latest, SensorKind.BATTERY_TEMPERATURE)}",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = onSend) { Text("Надіслати сповіщення") }
        }
        SectionCard("Сповіщення після завершення таймера") {
            if (timerLeft != null) {
                Text("До сповіщення: $timerLeft с", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onCancelTimer) { Text("Скасувати таймер") }
            } else {
                Text("Оберіть тривалість циклу перевірки:", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 30).forEach { s ->
                        FilledTonalButton(onClick = { onTimer(s) }) { Text("$s с") }
                    }
                }
            }
        }
        Text("Надіслано сповіщень: $sentCount", style = MaterialTheme.typography.titleSmall)
    }
}

private fun fmt(m: Map<SensorKind, SensorReading>, k: SensorKind) =
    m[k]?.let { k.formatWithUnit(it.value) } ?: "—"

// =====================================================================
// Середній: планування, категорії й канали
// =====================================================================
@Composable
fun MediumNotificationsContent(
    enabled: Set<NotifCategory>,
    scheduled: List<ScheduledItem>,
    log: List<LogEntry>,
    onToggle: (NotifCategory) -> Unit,
    onSchedule: (NotifCategory, Long) -> Unit,
    onBatch: () -> Unit,
    onCancel: () -> Unit,
    onOpenChannel: (NotifCategory) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Spacer(Modifier.height(4.dp)); Text("Категорії подій (канали)", style = MaterialTheme.typography.titleSmall) }
        items(NotifCategory.schedulable, key = { it.name }) { c ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = c in enabled, onCheckedChange = { onToggle(c) })
                    Column(Modifier.weight(1f)) {
                        Text(c.label, fontWeight = FontWeight.SemiBold)
                        Text("Пріоритет: ${c.importanceLabel} · звук: ${c.sound.label}",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onSchedule(c, 15) }, enabled = c in enabled) { Text("через 15 с") }
                            TextButton(onClick = { onOpenChannel(c) }) { Text("Канал…") }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onBatch, enabled = enabled.isNotEmpty()) { Text("Пакет: 10/20/30 с") }
                OutlinedButton(onClick = onCancel) { Text("Скасувати") }
            }
        }
        item { Text("Заплановано WorkManager: ${scheduled.count { !it.state.isFinished }}",
            style = MaterialTheme.typography.titleSmall) }
        items(scheduled.takeLast(8), key = { it.id }) { s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(s.fireAtText, Modifier.width(72.dp), fontSize = 13.sp)
                Text(s.category.label, Modifier.weight(1f), fontSize = 13.sp)
                AssistChip(onClick = {}, label = { Text(s.stateLabel, fontSize = 12.sp) })
            }
        }
        item { HorizontalDivider(); Text("Журнал подій", style = MaterialTheme.typography.titleSmall) }
        if (log.isEmpty()) item { Text("Подій ще не було", style = MaterialTheme.typography.bodySmall) }
        items(log.take(10), key = { "${it.time}_${it.title}" }) { e ->
            Row {
                Text(e.timeText, Modifier.width(72.dp), fontSize = 13.sp)
                Column(Modifier.weight(1f)) {
                    Text(e.title, fontSize = 13.sp)
                    Text(if (e.delivered) "показано · ${e.category.label}" else "відфільтровано (категорію вимкнено)",
                        fontSize = 11.sp, color = if (e.delivered) Color(0xFF2E7D32) else Color.Gray)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

// =====================================================================
// Просунутий: інтерактивні тривоги, синхронізовані з UI
// =====================================================================
@Composable
fun AdvancedNotificationsContent(
    alerts: List<AlertItem>,
    latest: Map<SensorKind, SensorReading>,
    thresholds: Map<SensorKind, Float>,
    autoMonitor: Boolean,
    monitorNotification: Boolean,
    onSimulate: (SimulatedEvent) -> Unit,
    onAuto: () -> Unit,
    onMonitor: () -> Unit,
    onAck: (Int) -> Unit,
    onSnooze: (Int) -> Unit,
    onView: (Int) -> Unit,
    onClear: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Spacer(Modifier.height(4.dp))
            SectionCard("Показники сенсорів у реальному часі") {
                listOf(SensorKind.BATTERY_LEVEL, SensorKind.BATTERY_TEMPERATURE,
                    SensorKind.BATTERY_VOLTAGE, SensorKind.BATTERY_CURRENT).forEach { k ->
                    val r = latest[k]
                    val bad = r != null && k.exceeds(r.value, thresholds.getValue(k))
                    Row(Modifier.fillMaxWidth()) {
                        Text(k.title, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(r?.let { k.formatWithUnit(it.value) } ?: "—", fontWeight = FontWeight.SemiBold,
                            color = if (bad) Color(0xFFC62828) else Color.Unspecified,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Автотривоги за порогами", Modifier.weight(1f))
                    Switch(checked = autoMonitor, onCheckedChange = { onAuto() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Показники у шторці сповіщень", Modifier.weight(1f))
                    Switch(checked = monitorNotification, onCheckedChange = { onMonitor() })
                }
            }
        }
        item {
            Text("Імітувати подію накопичувача:", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SimulatedEvent.entries.forEach { e ->
                    FilledTonalButton(onClick = { onSimulate(e) }) {
                        Text(e.title.substringBefore(":"), fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            val open = alerts.count { it.isOpen }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Тривоги: відкрито $open з ${alerts.size}", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onClear, enabled = alerts.any { !it.isOpen }) { Text("Очистити закриті") }
            }
        }
        if (alerts.isEmpty()) item { Text("Тривог немає", style = MaterialTheme.typography.bodySmall) }
        items(alerts, key = { it.id }) { a -> AlertCard(a, onAck, onSnooze, onView) }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AlertCard(a: AlertItem, onAck: (Int) -> Unit, onSnooze: (Int) -> Unit, onView: (Int) -> Unit) {
    val color = when (a.status) {
        AlertStatus.ACTIVE -> Color(0xFFFFEBEE)
        AlertStatus.SNOOZED -> Color(0xFFFFF8E1)
        AlertStatus.ACKNOWLEDGED -> Color(0xFFE8F5E9)
        AlertStatus.VIEWED -> Color(0xFFE3F2FD)
    }
    Card(colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#${a.id} ${a.title}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(a.status.label, style = MaterialTheme.typography.labelMedium)
            }
            Text(a.message, style = MaterialTheme.typography.bodySmall)
            Text("створено ${a.timeText} · змінено ${a.updatedText}", fontSize = 11.sp, color = Color.Gray)
            if (a.isOpen) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onAck(a.id) }) { Text("Підтвердити") }
                TextButton(onClick = { onSnooze(a.id) }, enabled = a.status == AlertStatus.ACTIVE) { Text("Відкласти") }
                TextButton(onClick = { onView(a.id) }) { Text("Переглянуто") }
            }
        }
    }
}
