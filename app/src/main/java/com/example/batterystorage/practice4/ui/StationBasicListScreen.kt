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
import com.example.batterystorage.practice4.viewmodel.StationsViewModel

/**
 * Базовий рівень: простий динамічний список у LazyColumn.
 * Кожен елемент показує назву, стан та тип станції.
 * Список будується з колекції, тому легко оновлюється.
 */
@Composable
fun StationBasicListScreen(viewModel: StationsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Станції накопичення енергії", style = MaterialTheme.typography.headlineSmall)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                // LazyColumn створює лише видимі елементи; key = id зберігає стан елементів
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.stations, key = { it.id }) { station ->
                        Column {
                            Text(station.name, style = MaterialTheme.typography.titleMedium)
                            Text("Стан: ${station.status.label}")
                            Text("Тип: ${station.type}")
                        }
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}
