package com.example.batterystorage.rgr.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.batterystorage.rgr.ui.components.ChartLimit
import com.example.batterystorage.rgr.ui.components.ChartSeries
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.LevelBar
import com.example.batterystorage.rgr.ui.components.LineChart
import com.example.batterystorage.rgr.ui.components.MetricTile
import com.example.batterystorage.rgr.ui.components.fmt
import com.example.batterystorage.rgr.ui.components.timeLabel

@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel, settings: ControlSettings) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsContent(state, settings, viewModel::selectPeriod, viewModel::toggleLoad, viewModel::toggleGrid, viewModel::toggleEss)
}

@Composable
fun AnalyticsContent(
    state: AnalyticsUiState,
    settings: ControlSettings,
    onPeriod: (AnalyticsPeriod) -> Unit = {},
    onToggleLoad: () -> Unit = {},
    onToggleGrid: () -> Unit = {},
    onToggleEss: () -> Unit = {}
) {
    val k = state.kpi
    val pattern = if (state.period == AnalyticsPeriod.D7) "dd.MM" else "HH:mm"
    val labels = state.chart.map { it.timestamp.timeLabel(pattern) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("analytics"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AnalyticsPeriod.entries.forEachIndexed { i, p ->
                    SegmentedButton(state.period == p, { onPeriod(p) }, SegmentedButtonDefaults.itemShape(i, AnalyticsPeriod.entries.size)) {
                        Text(p.title)
                    }
                }
            }
        }
        item {
            EssSection("Показники ефективності") {
                KpiRow(
                    Triple("Заряджено", k.energyChargedKwh.fmt(0), "кВт·год"),
                    Triple("Віддано", k.energyDischargedKwh.fmt(0), "кВт·год")
                )
                KpiRow(
                    Triple("ККД циклу", k.roundTripEfficiency?.fmt(1) ?: "—", "%"),
                    Triple("Еквів. цикли", k.equivalentFullCycles.fmt(2), "")
                )
                KpiRow(
                    Triple("Пік навантаження", k.peakLoadKw.fmt(0), "кВт"),
                    Triple("Пік з мережі", k.peakGridKw.fmt(0), "кВт")
                )
                KpiRow(
                    Triple("Зниження піку", k.peakReductionPercent.fmt(1), "%"),
                    Triple("Коеф. заповнення", k.loadFactor.fmt(2), "")
                )
            }
        }
        item {
            EssSection("Баланс потужностей") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(state.showLoad, onToggleLoad, label = { Text("Навантаження") })
                    FilterChip(state.showGrid, onToggleGrid, label = { Text("Мережа") })
                    FilterChip(state.showEss, onToggleEss, label = { Text("СНЕ") })
                }
                val series = buildList {
                    if (state.showLoad) add(ChartSeries("Навантаження", state.chart.map { it.loadKw.toFloat() }, EssColors.Load, dashed = true))
                    if (state.showGrid) add(ChartSeries("Мережа", state.chart.map { it.gridKw.toFloat() }, EssColors.Grid))
                    if (state.showEss) add(ChartSeries("СНЕ (+заряд)", state.chart.map { it.essKw.toFloat() }, EssColors.Discharge))
                }
                if (series.isEmpty() || state.chart.size < 2) Text("Немає даних для графіка")
                else LineChart(
                    series, labels, height = 210.dp,
                    limits = listOf(ChartLimit(settings.peakThresholdKw.toFloat(), "поріг ${settings.peakThresholdKw.fmt(0)}", EssColors.Critical))
                )
            }
        }
        item {
            EssSection("Рівень заряду") {
                if (state.chart.size >= 2) LineChart(
                    listOf(ChartSeries("SoC, %", state.chart.map { it.averageSoc.toFloat() }, EssColors.Soc)),
                    labels, yUnit = "%", height = 150.dp, yMin = 0f, yMax = 100f,
                    limits = listOf(
                        ChartLimit(settings.socMin.toFloat(), "SoCmin", EssColors.Critical),
                        ChartLimit(settings.socMax.toFloat(), "SoCmax", EssColors.Charge)
                    )
                )
                Text("Середній SoC за період: ${k.averageSoc.fmt(1)} %; Tmax: ${k.maxTemperature.fmt(1)} °C",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            EssSection("Стан здоров'я стійок (SoH)") {
                state.health.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.unit.name, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium)
                        LevelBar(((h.unit.stateOfHealth - 70) / 30).toFloat(),
                            if (h.unit.stateOfHealth < 93) EssColors.Warning else EssColors.Ok, Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text("${h.unit.stateOfHealth.fmt(1)} %", fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
                        Text("≈${h.cyclesToEol} цикл.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(82.dp))
                    }
                }
                Text("Прогноз — кількість еквівалентних циклів до SoH = 80 % за лінійної деградації 0,0035 п. п./цикл.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun KpiRow(a: Triple<String, String, String>, b: Triple<String, String, String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(a.first, a.second, a.third, Modifier.weight(1f))
        MetricTile(b.first, b.second, b.third, Modifier.weight(1f))
    }
}
