package com.example.batterystorage.practice5.sensors

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice5.ui.LevelScaffold
import com.example.batterystorage.practice5.ui.SectionCard
import com.example.batterystorage.practice5.ui.Sparkline

private val Ok = Color(0xFF2E7D32)
private val Alarm = Color(0xFFC62828)

/** Практичне заняття №17: сенсори температури, струму та напруги. */
@Composable
fun SensorScreen(onBack: () -> Unit, viewModel: SensorMonitorViewModel = viewModel()) {
    // collectAsStateWithLifecycle зупиняє збір, коли екран не видно,
    // тому сенсори не працюють у фоні
    val basic by viewModel.basic.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val panel by viewModel.panel.collectAsStateWithLifecycle()

    LevelScaffold("ПЗ №17 · Сенсори накопичувача", onBack) { level ->
        when (level) {
            0 -> BasicSensorContent(basic, viewModel::toggleBasic)
            1 -> MediumSensorContent(panel.available, latest, history)
            else -> AdvancedPanelContent(
                state = panel,
                onToggleSensor = viewModel::toggleSensor,
                onThreshold = viewModel::setThreshold,
                onGroup = viewModel::setGroup,
                onRange = viewModel::setRange,
                onSort = viewModel::setSort,
                onReset = viewModel::resetPanel
            )
        }
    }
}

// =====================================================================
// Базовий рівень: один сенсор, список показників у реальному часі
// =====================================================================
@Composable
fun BasicSensorContent(state: BasicSensorState, onToggle: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Датчик температури акумулятора (BatteryManager)") {
            Text(
                state.current?.let { state.kind.formatWithUnit(it.value) } ?: "—",
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold
            )
            Text("Оновлення щосекунди; значення поза ${state.kind.validRange.start.toInt()}…" +
                "${state.kind.validRange.endInclusive.toInt()} °C відкидаються як збій",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Stat("мін", state.min, state.kind)
                Stat("сер", state.avg, state.kind)
                Stat("макс", state.max, state.kind)
                Column {
                    Text("відкинуто", style = MaterialTheme.typography.labelSmall)
                    Text("${state.rejected}", fontWeight = FontWeight.SemiBold)
                }
            }
            Button(onClick = onToggle) { Text(if (state.running) "Зупинити зчитування" else "Почати зчитування") }
        }
        Text("Останні вимірювання (${state.history.size}/15)", style = MaterialTheme.typography.titleSmall)
        if (state.history.isEmpty()) Text("Зчитування не запущено")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(state.history, key = { it.timestamp }) { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(r.timeText, Modifier.width(90.dp), fontFamily = FontFamily.Monospace)
                    Text(r.kind.formatWithUnit(r.value), fontWeight = FontWeight.Medium)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun Stat(label: String, v: Float?, kind: SensorKind) = Column {
    Text(label, style = MaterialTheme.typography.labelSmall)
    Text(v?.let { kind.format(it) } ?: "—", fontWeight = FontWeight.SemiBold)
}

// =====================================================================
// Середній рівень: кілька сенсорів у картках з міні-графіками
// =====================================================================
@Composable
fun MediumSensorContent(
    available: List<SensorKind>,
    latest: Map<SensorKind, SensorReading>,
    history: Map<SensorKind, List<Float>>
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        items(available, key = { it.name }) { kind ->
            SensorCard(kind, latest[kind], history[kind].orEmpty())
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
fun SensorCard(kind: SensorKind, reading: SensorReading?, history: List<Float>, threshold: Float? = null) {
    val alarm = reading != null && threshold != null && kind.exceeds(reading.value, threshold)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (alarm) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(if (alarm) Alarm else Ok, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(kind.title, style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    reading?.let { kind.formatWithUnit(it.value) } ?: "очікування даних…",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
                )
                Text(kind.description, style = MaterialTheme.typography.bodySmall, lineHeight = 14.sp)
                reading?.let { Text("оновлено ${it.timeText}", style = MaterialTheme.typography.labelSmall) }
            }
            Sparkline(
                history, Modifier.width(96.dp).height(48.dp),
                color = if (alarm) Alarm else MaterialTheme.colorScheme.primary,
                threshold = threshold
            )
        }
    }
}

// =====================================================================
// Просунутий рівень: інтерактивна панель моніторингу
// =====================================================================
@Composable
fun AdvancedPanelContent(
    state: PanelState,
    onToggleSensor: (SensorKind) -> Unit,
    onThreshold: (SensorKind, Float) -> Unit,
    onGroup: (SensorGroup?) -> Unit,
    onRange: (RangeFilter) -> Unit,
    onSort: (SortMode) -> Unit,
    onReset: () -> Unit,
    initiallyShowThresholds: Boolean = false
) {
    var showThresholds by rememberSaveable { mutableStateOf(initiallyShowThresholds) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Сенсори для відображення", style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp))
            ChipRow {
                state.available.forEach { k ->
                    FilterChip(selected = k in state.enabled, onClick = { onToggleSensor(k) },
                        label = { Text(k.shortTitle) })
                }
            }
        }

        // Банер тривог: сенсори, що зараз порушують поріг
        item {
            val alerts = state.alerts
            Card(colors = CardDefaults.cardColors(
                containerColor = if (alerts.isEmpty()) Color(0xFFE8F5E9) else Color(0xFFFFEBEE))) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    if (alerts.isEmpty()) Text("✓ Усі вибрані сенсори в межах порогів", color = Ok)
                    else alerts.forEach {
                        val t = state.thresholds.getValue(it.kind)
                        Text("⚠ ${it.kind.title}: ${it.kind.formatWithUnit(it.value)} " +
                            "(${if (it.kind.alertBelow) "нижче" else "вище"} порогу ${it.kind.format(t)})",
                            color = Alarm, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Таблиця поточних значень і порогів
        item {
            SectionCard("Поточні значення") {
                TableHeader(listOf("Сенсор" to 1.6f, "Значення" to 1f, "Поріг" to 0.8f))
                state.enabled.sortedBy { it.ordinal }.filter { it in state.available }.forEach { k ->
                    val r = state.latest[k]
                    val t = state.thresholds.getValue(k)
                    val bad = r != null && k.exceeds(r.value, t)
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(k.shortTitle, Modifier.weight(1.6f), style = MaterialTheme.typography.bodySmall)
                        Text(r?.let { k.formatWithUnit(it.value) } ?: "—", Modifier.weight(1f),
                            color = if (bad) Alarm else Color.Unspecified, fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall)
                        Text((if (k.alertBelow) "< " else "> ") + k.format(t), Modifier.weight(0.8f),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = { showThresholds = !showThresholds }) {
                    Text(if (showThresholds) "Сховати налаштування порогів" else "Налаштувати пороги")
                }
            }
        }

        if (showThresholds) {
            items(state.enabled.sortedBy { it.ordinal }.filter { it in state.available }, key = { "t_${it.name}" }) { k ->
                val t = state.thresholds.getValue(k)
                Column(Modifier.padding(horizontal = 6.dp)) {
                    Text("${k.title}: ${if (k.alertBelow) "нижче" else "вище"} ${k.formatWithUnit(t)}",
                        style = MaterialTheme.typography.bodySmall)
                    Slider(value = t, onValueChange = { onThreshold(k, it) }, valueRange = k.thresholdRange)
                }
            }
        }

        // Фільтри та сортування журналу
        item {
            Text("Журнал вимірювань: ${state.rows.size} з ${state.totalLogged}",
                style = MaterialTheme.typography.labelLarge)
            ChipRow {
                FilterChip(state.group == null, { onGroup(null) }, { Text("Усі типи") })
                SensorGroup.entries.forEach { g ->
                    FilterChip(state.group == g, { onGroup(g) }, { Text(g.label) })
                }
            }
            ChipRow {
                RangeFilter.entries.forEach { r -> FilterChip(state.range == r, { onRange(r) }, { Text(r.label) }) }
                Spacer(Modifier.width(8.dp))
                SortMode.entries.forEach { s -> FilterChip(state.sort == s, { onSort(s) }, { Text(s.label) }) }
            }
            OutlinedButton(onClick = onReset) { Text("Скинути фільтри та пороги") }
            Spacer(Modifier.height(4.dp))
            TableHeader(listOf("Час" to 0.9f, "Сенсор" to 1.6f, "Значення" to 1f, "Стан" to 0.7f))
        }
        items(state.rows.take(60), key = { "${it.reading.kind}_${it.reading.timestamp}" }) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(row.reading.timeText, Modifier.weight(0.9f), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                Text(row.reading.kind.shortTitle, Modifier.weight(1.6f), fontSize = 12.sp)
                Text(row.reading.kind.formatWithUnit(row.reading.value), Modifier.weight(1f), fontSize = 12.sp)
                Text(if (row.exceeded) "⚠" else "✓", Modifier.weight(0.7f),
                    color = if (row.exceeded) Alarm else Ok, fontSize = 12.sp)
            }
            HorizontalDivider()
        }
        if (state.rows.isEmpty()) item { Text("Немає записів, що відповідають фільтрам") }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    // FlowRow переносить чипи на новий рядок, якщо вони не вміщуються
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
private fun TableHeader(cols: List<Pair<String, Float>>) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(4.dp)) {
        cols.forEach { (t, w) ->
            Text(t, Modifier.weight(w), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

