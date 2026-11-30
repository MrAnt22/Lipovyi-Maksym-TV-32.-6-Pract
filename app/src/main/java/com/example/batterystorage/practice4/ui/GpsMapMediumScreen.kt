package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.viewmodel.StationsViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng

/**
 * Середній рівень: InfoWindow (назва, тип, опис) + двостороння синхронізація.
 *  - вибір картки у списку → підсвічується маркер, відкривається InfoWindow;
 *  - натискання на маркер → виділяється картка, список прокручується до неї.
 */
@Composable
fun GpsMapMediumScreen(viewModel: StationsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()
    val userLocation = rememberUserLocation()
    val cameraPositionState = rememberStationCamera()
    val listState = rememberLazyListState()

    LaunchedEffect(selectedId, state.stations) {
        val station = state.stations.firstOrNull { it.id == selectedId } ?: return@LaunchedEffect
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(LatLng(station.latitude, station.longitude), 12f)
        )
    }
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
        StationMap(
            modifier = Modifier.weight(0.45f).fillMaxWidth(),
            stations = state.stations,
            selectedId = selectedId,
            cameraPositionState = cameraPositionState,
            hasPermission = userLocation.hasPermission,
            onMarkerClick = { viewModel.select(it.id) }
        )

        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            LocationStatus(userLocation, distanceText)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(0.55f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.stations, key = { it.id }) { station ->
                StationCard(
                    station = station,
                    selected = station.id == selectedId,
                    onClick = { viewModel.select(station.id) }
                )
            }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.padding(12.dp)) { Text("Назад") }
    }
}
