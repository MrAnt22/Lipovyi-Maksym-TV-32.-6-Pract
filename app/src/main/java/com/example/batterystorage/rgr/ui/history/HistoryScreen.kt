package com.example.batterystorage.rgr.ui.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.domain.UnitTelemetry
import com.example.batterystorage.rgr.ui.components.EssColors
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.countUk
import com.example.batterystorage.rgr.ui.components.fmt
import com.example.batterystorage.rgr.ui.components.timeLabel

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryContent(state, viewModel::selectUnit, viewModel::selectPeriod, viewModel::selectRecords, viewModel::refresh)
}

@Composable
fun HistoryContent(
    state: HistoryUiState,
    onUnit: (Int?) -> Unit = {},
    onPeriod: (HistoryPeriod) -> Unit = {},
    onRecords: (RecordFilter) -> Unit = {},
    onRefresh: () -> Unit = {}
) {
    val f = state.filter
    LazyColumn(
        Modifier.fillMaxSize().testTag("history"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(f.unitId == null, { onUnit(null) }, label = { Text("Усі стійки") })
                (state.units.ifEmpty { null }?.map { it.id } ?: listOf(1, 2, 3, 4)).forEach { id ->
                    FilterChip(f.unitId == id, { onUnit(id) }, label = { Text("Стійка $id") })
                }
            }
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                HistoryPeriod.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = f.period == p, onClick = { onPeriod(p) },
                        shape = SegmentedButtonDefaults.itemShape(i, HistoryPeriod.entries.size)
                    ) { Text(p.title) }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RecordFilter.entries.forEach { r -> FilterChip(f.records == r, { onRecords(r) }, label = { Text(r.title) }) }
                Box(Modifier.weight(1f))
                TextButton(onClick = onRefresh) { Text("Оновити") }
            }
        }
        state.error?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error) } }
        state.stats?.let { s ->
            item {
                EssSection("Статистика за ${f.period.title} (${countUk(s.count, "запис", "записи", "записів")})") {
                    if (s.count == 0) Text("Немає даних за вибраний період")
                    else {
                        StatRow("SoC, %", s.minSoc, s.avgSoc, s.maxSoc)
                        StatRow("Температура, °C", s.minTemp, s.avgTemp, s.maxTemp)
                        Text("Найбільший розкид напруг комірок: ${(s.maxSpreadMv ?: 0.0).fmt(0)} мВ", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (state.loading) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            item { HeaderRow() }
            if (state.rows.isEmpty()) item { Text("Записів, що відповідають фільтру, немає", Modifier.padding(8.dp)) }
            items(state.rows, key = { "${it.unitId}_${it.timestamp}" }) { r -> RecordRow(r) }
        }
    }
}

@Composable
private fun StatRow(title: String, min: Double?, avg: Double?, max: Double?) {
    Row(Modifier.fillMaxWidth()) {
        Text(title, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
        Text("мін ${(min ?: 0.0).fmt(1)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("сер ${(avg ?: 0.0).fmt(1)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("макс ${(max ?: 0.0).fmt(1)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

private val COLS = listOf("Час" to 1.1f, "Ст." to 0.5f, "SoC" to 0.8f, "P, кВт" to 1f, "U, В" to 0.8f, "T, °C" to 0.8f, "ΔU, мВ" to 0.9f)

@Composable
private fun HeaderRow() {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            COLS.forEach { (t, w) ->
                Text(t, Modifier.weight(w), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun RecordRow(r: UnitTelemetry) {
    val hot = r.temperature >= HistoryViewModel.ANOMALY_TEMP
    val spread = r.cellSpreadMv >= HistoryViewModel.ANOMALY_SPREAD_MV
    val values = listOf(
        r.timestamp.timeLabel("dd.MM HH:mm"), r.unitId.toString(), r.soc.fmt(1), r.powerKw.fmt(1),
        r.voltage.fmt(0), r.temperature.fmt(1), r.cellSpreadMv.fmt(0)
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        values.forEachIndexed { i, v ->
            val color = when {
                i == 5 && hot -> EssColors.Critical
                i == 6 && spread -> EssColors.Discharge
                i == 3 -> if (r.powerKw >= 0) EssColors.Charge else EssColors.Discharge
                else -> Color.Unspecified
            }
            Text(
                v, Modifier.weight(COLS[i].second), style = MaterialTheme.typography.bodySmall, color = color,
                fontWeight = if ((i == 5 && hot) || (i == 6 && spread)) FontWeight.Bold else FontWeight.Normal, maxLines = 1
            )
        }
    }
}
