package com.example.batterystorage.rgr.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.UnitState
import com.example.batterystorage.rgr.ui.components.ChartSeries
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.LevelBar
import com.example.batterystorage.rgr.ui.components.LineChart
import com.example.batterystorage.rgr.ui.components.MetricTile
import com.example.batterystorage.rgr.ui.components.PowerFlow
import com.example.batterystorage.rgr.ui.components.SocGauge
import com.example.batterystorage.rgr.ui.components.StatusPill
import com.example.batterystorage.rgr.ui.components.fmt
import com.example.batterystorage.rgr.ui.components.formatHours
import com.example.batterystorage.rgr.ui.components.timeLabel

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    settings: ControlSettings,
    onUnitClick: (Int) -> Unit,
    onAlarmsClick: () -> Unit,
    onToggleRunning: (Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardContent(state, settings, onUnitClick, onAlarmsClick, onToggleRunning)
}

/** Безстанова частина екрана: малює [DashboardUiState]; використовується і в тестах. */
@Composable
fun DashboardContent(
    state: DashboardUiState,
    settings: ControlSettings,
    onUnitClick: (Int) -> Unit = {},
    onAlarmsClick: () -> Unit = {},
    onToggleRunning: (Boolean) -> Unit = {}
) {
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.padding(6.dp))
                Text("Підключення до накопичувача…")
            }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("dashboard"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill("Режим: ${state.mode.title}", MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                Text(state.timestamp.timeLabel("dd.MM HH:mm"), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = { onToggleRunning(!state.running) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (state.running) "Пауза" else "Пуск")
                }
            }
        }
        if (state.activeAlarms > 0) item {
            Card(
                Modifier.fillMaxWidth().clickable(onClick = onAlarmsClick),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.criticalAlarms > 0) MaterialTheme.colorScheme.errorContainer
                    else EssColors.Warning.copy(alpha = 0.18f)
                )
            ) {
                Text(
                    "Тривог, що потребують уваги: ${state.activeAlarms}" +
                        (if (state.criticalAlarms > 0) " (аварійних: ${state.criticalAlarms})" else "") + " — переглянути",
                    Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold
                )
            }
        }
        item {
            EssSection("Стан накопичувача") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SocGauge(state.averageSoc, settings.socMin, settings.socMax, caption = "середній SoC")
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricTile("Запасено", state.storedKwh.fmt(0), "/ ${state.totalCapacityKwh.fmt(0)} кВт·год", Modifier.fillMaxWidth())
                        MetricTile(
                            if (state.essKw >= 0) "Потужність заряду" else "Потужність розряду",
                            kotlin.math.abs(state.essKw).fmt(1), "кВт", Modifier.fillMaxWidth(),
                            if (state.essKw >= 0) EssColors.Charge else EssColors.Discharge
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Tmax стійок", state.maxTemperature.fmt(1), "°C", Modifier.weight(1f),
                        if (state.maxTemperature >= settings.tempDerateStart) EssColors.Critical else MaterialTheme.colorScheme.primary)
                    MetricTile(
                        when {
                            state.essKw > 0.5 -> "До SoCmax"
                            state.essKw < -0.5 -> "До SoCmin"
                            else -> "Прогноз"
                        },
                        state.hoursToLimit?.let { formatHours(it) } ?: "—", "", Modifier.weight(1f)
                    )
                }
            }
        }
        item {
            EssSection("Потоки потужності") {
                PowerFlow(state.gridKw, state.essKw, state.loadKw)
                Text(
                    "Уставка перетворювача: ${state.setpointKw.fmt(1)} кВт",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (state.socTrend.size >= 2) item {
            EssSection("Остання година (модельний час)") {
                LineChart(
                    listOf(ChartSeries("SoC, %", state.socTrend, EssColors.Soc)),
                    xLabels = emptyList(), yUnit = "%", height = 90.dp, minSpan = 2f
                )
                LineChart(
                    listOf(ChartSeries("Мережа, кВт", state.gridTrend, EssColors.Grid)),
                    xLabels = emptyList(), height = 90.dp, minSpan = 40f
                )
            }
        }
        item { Text("Батарейні стійки", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
        items(state.units, key = { it.unit.id }) { card -> UnitCard(card, onClick = { onUnitClick(card.unit.id) }) }
    }
}

@Composable
private fun UnitCard(card: UnitCardState, onClick: () -> Unit) {
    val t = card.telemetry
    val st = if (!card.unit.enabled) UnitState.OFFLINE else t?.state ?: UnitState.IDLE
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("unit_${card.unit.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.unit.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text("SoH ${card.unit.stateOfHealth.fmt(1)} %", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                StatusPill(st.title, EssColors.forState(st))
            }
            if (t != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelBar((t.soc / 100).toFloat(), EssColors.forSoc(t.soc), Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text("${t.soc.fmt(1)} %", fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Value("P", "${t.powerKw.fmt(1)} кВт")
                    Value("U", "${t.voltage.fmt(0)} В")
                    Value("I", "${t.current.fmt(0)} А")
                    Value("T", "${t.temperature.fmt(1)} °C", if (t.temperature >= 40) EssColors.Critical else null)
                    Value("C", card.cRate.fmt(2))
                }
            }
        }
    }
}

@Composable
private fun Value(label: String, value: String, color: androidx.compose.ui.graphics.Color? = null) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = color ?: MaterialTheme.colorScheme.onSurface)
    }
}
