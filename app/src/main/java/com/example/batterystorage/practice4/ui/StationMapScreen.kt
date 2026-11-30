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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.viewmodel.StationsViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState

/**
 * Просунутий рівень: двостороння синхронізація списку та мапи.
 *  - вибір картки у списку → камера фокусується на станції, її маркер виділяється;
 *  - натискання на маркер → відповідна картка підсвічується, список прокручується до неї.
 * Єдине джерело правди — selectedId у StationsViewModel.
 */
@Composable
fun StationMapScreen(viewModel: StationsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(50.2500, 30.4000), 8.5f)
    }
    val listState = rememberLazyListState()

    // список → мапа: плавний переліт камери до вибраної станції
    LaunchedEffect(selectedId, state.stations) {
        val station = state.stations.firstOrNull { it.id == selectedId }
            ?: return@LaunchedEffect
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(LatLng(station.latitude, station.longitude), 12f)
        )
    }

    // мапа → список: прокручуємо до вибраної картки
    LaunchedEffect(selectedId, state.stations) {
        val index = state.stations.indexOfFirst { it.id == selectedId }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    Column(Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.weight(0.5f).fillMaxWidth(),
            cameraPositionState = cameraPositionState,
            uiSettings = MapUiSettings(zoomControlsEnabled = true)
        ) {
            state.stations.forEach { station ->
                val markerState = rememberMarkerState(
                    key = station.id.toString(),
                    position = LatLng(station.latitude, station.longitude)
                )
                val isSelected = station.id == selectedId

                // відкриваємо InfoWindow у вибраного маркера
                LaunchedEffect(isSelected) { if (isSelected) markerState.showInfoWindow() }

                Marker(
                    state = markerState,
                    title = station.name,
                    snippet = "${station.type} • ${station.status.label} • ${station.powerKw} кВт",
                    // вибраний маркер виділяється кольором
                    icon = BitmapDescriptorFactory.defaultMarker(
                        if (isSelected) BitmapDescriptorFactory.HUE_AZURE
                        else BitmapDescriptorFactory.HUE_RED
                    ),
                    onClick = {
                        viewModel.select(station.id)
                        false // false → показати стандартний InfoWindow
                    }
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(0.5f).padding(horizontal = 12.dp, vertical = 8.dp),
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
