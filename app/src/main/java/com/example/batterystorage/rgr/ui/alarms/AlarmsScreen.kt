package com.example.batterystorage.rgr.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.ui.components.Dot
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.StatusPill
import com.example.batterystorage.rgr.ui.components.countUk
import com.example.batterystorage.rgr.ui.components.timeLabel
import com.example.batterystorage.rgr.ui.components.timeLabelRelative

@Composable
fun AlarmsScreen(viewModel: AlarmsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AlarmsContent(
        state, viewModel::selectTab, viewModel::selectSeverity,
        { viewModel.acknowledge(it) }, { viewModel.acknowledgeAll() }, viewModel::syncNow
    )
}

@Composable
fun AlarmsContent(
    state: AlarmsUiState,
    onTab: (AlarmTab) -> Unit = {},
    onSeverity: (Severity) -> Unit = {},
    onAcknowledge: (Long) -> Unit = {},
    onAcknowledgeAll: () -> Unit = {},
    onSync: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize().testTag("alarms")) {
        PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
            AlarmTab.entries.forEach { t ->
                Tab(state.tab == t, { onTab(t) }, text = {
                    Text(if (t == AlarmTab.ACTIVE && state.unacknowledged > 0) "${t.title} (${state.unacknowledged})" else t.title)
                })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { SyncCard(state.sync, onSync) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Severity.entries.forEach { s ->
                        FilterChip(state.minSeverity == s, { onSeverity(s) }, label = { Text(if (s == Severity.INFO) "Усі" else "≥ ${s.title}") })
                    }
                }
            }
            if (state.tab == AlarmTab.ACTIVE && state.unacknowledged > 0) item {
                TextButton(onClick = onAcknowledgeAll, modifier = Modifier.testTag("ack_all")) { Text("Підтвердити всі (${state.unacknowledged})") }
            }
            if (state.alarms.isEmpty()) item {
                Text(
                    if (state.tab == AlarmTab.ACTIVE) "Активних тривог немає — система працює в межах норми" else "Журнал порожній",
                    Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.alarms, key = { it.id }) { a -> AlarmCard(a, onAcknowledge) }
        }
    }
}

@Composable
private fun SyncCard(s: SyncUiState, onSync: () -> Unit) {
    EssSection("Обмін із сервером моніторингу") {
        Text("Очікують вивантаження: ${countUk(s.pending, "запис", "записи", "записів")} телеметрії", style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onSync, enabled = !s.inProgress, modifier = Modifier.testTag("sync")) { Text("Синхронізувати") }
            Spacer(Modifier.width(12.dp))
            if (s.inProgress) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        s.lastMessage?.let {
            Text(it, color = if (s.lastError) MaterialTheme.colorScheme.error else EssColors.Ok, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AlarmCard(a: Alarm, onAcknowledge: (Long) -> Unit) {
    val color = EssColors.forSeverity(a.severity)
    Card(
        Modifier.fillMaxWidth().testTag("alarm_${a.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (a.isActive) color.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(color)
                Spacer(Modifier.width(8.dp))
                Text(a.type.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StatusPill(a.severity.title, color)
            }
            Text(a.message, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Виникла: ${a.raisedAt.timeLabel("dd.MM HH:mm")}" +
                        (a.clearedAt?.let { " · зникла: ${it.timeLabelRelative(a.raisedAt)}" } ?: " · триває"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    a.acknowledgedAt?.let {
                        Text("Підтверджено: ${it.timeLabel("dd.MM HH:mm")}", style = MaterialTheme.typography.bodySmall, color = EssColors.Ok)
                    }
                }
                if (!a.isAcknowledged) TextButton(onClick = { onAcknowledge(a.id) }, modifier = Modifier.testTag("ack_${a.id}")) {
                    Text("Підтвердити")
                }
            }
        }
    }
}
