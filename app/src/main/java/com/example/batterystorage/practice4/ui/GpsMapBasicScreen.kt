package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.viewmodel.StationsViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import kotlinx.coroutines.launch

/**
 * Базовий рівень: усі станції на мапі маркерами (дані з тестового джерела)
 * + поточна геолокація користувача (синя точка та координати).
 */
@Composable
fun GpsMapBasicScreen(viewModel: StationsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val userLocation = rememberUserLocation()
    val cameraPositionState = rememberStationCamera()
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        StationMap(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            stations = state.stations,
            selectedId = null,
            cameraPositionState = cameraPositionState,
            hasPermission = userLocation.hasPermission
        )

        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Станцій на мапі: ${state.stations.size}", style = MaterialTheme.typography.titleMedium)
            LocationStatus(userLocation)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = userLocation.position != null,
                    onClick = {
                        // камера летить до поточної позиції користувача
                        userLocation.position?.let {
                            scope.launch {
                                cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(it, 12f))
                            }
                        }
                    }
                ) { Text("Моя позиція") }
                OutlinedButton(onClick = onBack) { Text("Назад") }
            }
        }
    }
}
