package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.batterystorage.practice4.viewmodel.SortOption
import com.example.batterystorage.practice4.viewmodel.StationFilterViewModel

/**
 * Базовий рівень: пошук за назвою (список оновлюється автоматично)
 * та сортування за назвою або типом.
 */
@Composable
fun StationSearchScreen(
    onBack: () -> Unit,
    viewModel: StationFilterViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Пошук станцій", style = MaterialTheme.typography.headlineSmall)

        SearchField(viewModel)
        SortChips(viewModel, listOf(SortOption.NAME, SortOption.TYPE))
        ResultCounter(state.stations.size, state.totalCount)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.stations.isEmpty() -> Text(
                    "Станцій за вказаним запитом не знайдено",
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.stations, key = { it.id }) { station ->
                        Column {
                            Text(station.name, style = MaterialTheme.typography.titleMedium)
                            Text("Тип: ${station.type}")
                            Text("Стан: ${station.status.label}")
                        }
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}
