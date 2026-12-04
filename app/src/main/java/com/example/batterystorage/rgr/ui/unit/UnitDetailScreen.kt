package com.example.batterystorage.rgr.ui.unit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.ui.components.ChartLimit
import com.example.batterystorage.rgr.ui.components.ChartSeries
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.LineChart
import com.example.batterystorage.rgr.ui.components.MetricTile
import com.example.batterystorage.rgr.ui.components.SocGauge
import com.example.batterystorage.rgr.ui.components.fmt
import com.example.batterystorage.rgr.ui.components.timeLabel

@Composable
fun UnitDetailScreen(viewModel: UnitDetailViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UnitDetailContent(state)
}

@Composable
fun UnitDetailContent(state: UnitDetailUiState) {
    val unit = state.unit
    val t = state.latest
    if (unit == null || t == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val labels = state.history.map { it.timestamp.timeLabel() }
    LazyColumn(
        Modifier.fillMaxSize().testTag("unit_detail"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            EssSection("${unit.name} · ${unit.chemistry} · ${unit.cellsInSeries}S, ${unit.capacityAh.fmt(0)} А·год") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SocGauge(t.soc, 10.0, 95.0, diameter = 130.dp)
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricTile("Потужність", t.powerKw.fmt(1), "кВт", Modifier.fillMaxWidth(),
                            if (t.powerKw >= 0) EssColors.Charge else EssColors.Discharge)
                        MetricTile("C-rate", state.cRate.fmt(2), "1/год", Modifier.fillMaxWidth())
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Напруга", t.voltage.fmt(1), "В", Modifier.weight(1f))
                    MetricTile("Струм", t.current.fmt(1), "А", Modifier.weight(1f))
                    MetricTile("Темп.", t.temperature.fmt(1), "°C", Modifier.weight(1f),
                        if (t.temperature >= 40) EssColors.Critical else MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Umax / Umin комірки", "${t.cellMaxV.fmt(3)} / ${t.cellMinV.fmt(3)}", "В", Modifier.weight(1.6f))
                    MetricTile("ΔU", t.cellSpreadMv.fmt(0), "мВ", Modifier.weight(1f))
                }
                Text(
                    "SoH ${unit.stateOfHealth.fmt(1)} % (доступно ${unit.usableCapacityKwh.fmt(1)} з ${unit.nominalCapacityKwh.fmt(0)} кВт·год), " +
                        "R = ${(unit.internalResistanceOhm * 1000).fmt(0)} мОм, OCV комірки ${state.ocvCell.fmt(3)} В, " +
                        "ресурс ≈ ${state.cyclesToEol} еквівалентних циклів",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            EssSection("SoC і потужність за 24 год") {
                LineChart(listOf(ChartSeries("SoC, %", state.history.map { it.soc.toFloat() }, EssColors.Soc)),
                    labels, yUnit = "%", height = 140.dp, yMin = 0f, yMax = 100f)
                LineChart(listOf(ChartSeries("P, кВт", state.history.map { it.powerKw.toFloat() }, EssColors.Discharge)),
                    labels, height = 140.dp)
            }
        }
        item {
            EssSection("Температура за 24 год") {
                LineChart(
                    listOf(ChartSeries("T, °C", state.history.map { it.temperature.toFloat() }, EssColors.Temperature)),
                    labels, yUnit = "°", height = 140.dp,
                    limits = listOf(ChartLimit(40f, "поріг 40 °C", EssColors.Critical))
                )
                state.stats?.let { s ->
                    Text("Tmin ${(s.minTemp ?: 0.0).fmt(1)} · Tсер ${(s.avgTemp ?: 0.0).fmt(1)} · Tmax ${(s.maxTemp ?: 0.0).fmt(1)} °C",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
