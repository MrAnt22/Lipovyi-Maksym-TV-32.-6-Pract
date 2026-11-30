package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice4.data.BatteryStation
import com.example.batterystorage.practice4.viewmodel.SortOption
import com.example.batterystorage.practice4.viewmodel.StationFilterViewModel

/**
 * Просунутий рівень: розширена інтерактивність списку.
 *  - вибір станції (повторне натискання знімає вибір);
 *  - вибрана картка розгортається й показує додаткові параметри
 *    (потужність, статус, заряд, координати, час оновлення);
 *  - багаторівнева фільтрація (пошук + тип + статус + потужність)
 *    і сортування за п'ятьма параметрами.
 */
@Composable
fun StationAdvancedScreen(
    onBack: () -> Unit,
    viewModel: StationFilterViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()
    val selectedStation = state.stations.firstOrNull { it.id == selectedId }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Розширений список", style = MaterialTheme.typography.headlineSmall)

        SearchField(viewModel)
        TypeChips(viewModel)
        StatusChips(viewModel)
        PowerChips(viewModel)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SortMenu(viewModel, SortOption.values().toList())
            OutlinedButton(onClick = viewModel::resetFilters) { Text("Скинути") }
        }

        ResultCounter(state.stations.size, state.totalCount)
        Text(
            text = selectedStation?.let { "Вибрано: ${it.name}" } ?: "Станцію не вибрано",
            style = MaterialTheme.typography.labelLarge
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.stations.isEmpty() -> Text(
                    "За вибраними умовами станцій не знайдено",
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.stations, key = { it.id }) { station ->
                        SelectableStationCard(
                            station = station,
                            selected = station.id == selectedId,
                            onClick = { viewModel.toggleSelect(station.id) }
                        )
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}

/** Картка з вибором: коли вибрана — показує додаткові параметри. */
@Composable
private fun SelectableStationCard(
    station: BatteryStation,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 6.dp else 2.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(station.name, style = MaterialTheme.typography.titleMedium)
            Text("${station.type} • ${station.status.label}", style = MaterialTheme.typography.bodyMedium)

            if (selected) {
                Text(station.description, style = MaterialTheme.typography.bodySmall)
                Text("Потужність: ${station.powerKw} кВт", style = MaterialTheme.typography.bodySmall)
                Text("Рівень заряду: ${station.chargePercent}%", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Координати: ${"%.4f".format(station.latitude)}, ${"%.4f".format(station.longitude)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Оновлено: ${station.lastUpdateText}", style = MaterialTheme.typography.labelSmall)
            } else {
                Text("Потужність: ${station.powerKw} кВт", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
