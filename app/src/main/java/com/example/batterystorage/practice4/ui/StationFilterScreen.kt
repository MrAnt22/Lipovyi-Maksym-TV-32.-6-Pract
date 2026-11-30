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
 * Середній рівень: комбінована фільтрація (тип + потужність)
 * та сортування за кількома критеріями. Станції — у вигляді карток.
 * Список реагує на кожну зміну фільтра в реальному часі.
 */
@Composable
fun StationFilterScreen(
    onBack: () -> Unit,
    viewModel: StationFilterViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Фільтри та сортування", style = MaterialTheme.typography.headlineSmall)

        TypeChips(viewModel)
        PowerChips(viewModel)
        SortChips(
            viewModel,
            listOf(SortOption.NAME, SortOption.POWER, SortOption.CHARGE)
        )
        ResultCounter(state.stations.size, state.totalCount)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.stations.isEmpty() -> Text(
                    "За вибраними фільтрами станцій не знайдено",
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.stations, key = { it.id }) { station ->
                        StationCard(
                            station = station,
                            selected = false,
                            onClick = { }
                        )
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}
