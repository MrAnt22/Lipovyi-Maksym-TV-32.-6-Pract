package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice4.viewmodel.SortOption
import com.example.batterystorage.practice4.viewmodel.StationFilterViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng

/**
 * Просунутий рівень: мапа + список з багаторівневою фільтрацією
 * (пошук, тип, статус, потужність) та сортуванням. Картка показує
 * потужність, статус і заряд. Вибір картки фокусує мапу на маркері,
 * натискання маркера підсвічує картку.
 */
@Composable
fun GpsMapAdvancedScreen(
    onBack: () -> Unit,
    viewModel: StationFilterViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()
    val userLocation = rememberUserLocation()
    val cameraPositionState = rememberStationCamera()
    val listState = rememberLazyListState()
    var showFilters by remember { mutableStateOf(false) }

    // список → мапа: фокус камери на вибраній станції
    LaunchedEffect(selectedId, state.stations) {
        val station = state.stations.firstOrNull { it.id == selectedId } ?: return@LaunchedEffect
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(LatLng(station.latitude, station.longitude), 12f)
        )
    }
    // мапа → список: прокрутка до вибраної картки
    LaunchedEffect(selectedId, state.stations) {
        val index = state.stations.indexOfFirst { it.id == selectedId }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    val distanceText = remember(userLocation.position, selectedId, state.stations) {
        val user = userLocation.position
        val station = state.stations.firstOrNull { it.id == selectedId }
        if (user != null && station != null)
            "Відстань до вибраної станції: %.1f км".format(distanceKm(user, station))
        else null
    }

    Column(Modifier.fillMaxSize()) {
        // на мапі лише станції, що пройшли фільтри
        StationMap(
            modifier = Modifier.weight(0.35f).fillMaxWidth(),
            stations = state.stations,
            selectedId = selectedId,
            cameraPositionState = cameraPositionState,
            hasPermission = userLocation.hasPermission,
            onMarkerClick = { station ->
                // marker click лише вибирає (не знімає вибір повторним натисканням)
                if (selectedId != station.id) viewModel.toggleSelect(station.id)
            }
        )

        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LocationStatus(userLocation, distanceText)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { showFilters = !showFilters }) {
                    Text(if (showFilters) "Сховати фільтри" else "Фільтри")
                }
                SortMenu(viewModel, SortOption.values().toList())
            }

            if (showFilters) {
                SearchField(viewModel)
                TypeChips(viewModel)
                StatusChips(viewModel)
                PowerChips(viewModel)
                OutlinedButton(onClick = viewModel::resetFilters) { Text("Скинути фільтри") }
            }

            ResultCounter(state.stations.size, state.totalCount)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(0.65f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.stations.isEmpty() && !state.isLoading) {
                item { Text("За вибраними умовами станцій не знайдено") }
            }
            items(state.stations, key = { it.id }) { station ->
                StationCard(
                    station = station,
                    selected = station.id == selectedId,
                    onClick = { viewModel.toggleSelect(station.id) }
                )
            }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.padding(12.dp)) { Text("Назад") }
    }
}
