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
 * Середній рівень: список карток (Card) з назвою, типом і коротким описом.
 * Натискання на картку відкриває окремий екран з детальною інформацією.
 */
@Composable
fun StationListScreen(
    viewModel: StationsViewModel,
    onOpenDetails: (Int) -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Станції (картки)", style = MaterialTheme.typography.headlineSmall)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.stations, key = { it.id }) { station ->
                        StationCard(
                            station = station,
                            selected = station.id == selectedId,
                            onClick = {
                                viewModel.select(station.id)
                                onOpenDetails(station.id)   // перехід на екран деталей
                            }
                        )
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}
