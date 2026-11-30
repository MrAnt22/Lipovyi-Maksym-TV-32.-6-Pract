package com.example.batterystorage.practice4.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.example.batterystorage.practice4.data.BatteryStation
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState

/** Початкова позиція камери — центр Київської області. */
fun defaultCameraPosition() = CameraPosition.fromLatLngZoom(LatLng(50.2500, 30.4000), 8.5f)

@Composable
fun rememberStationCamera(): CameraPositionState =
    rememberCameraPositionState { position = defaultCameraPosition() }

/**
 * Мапа з маркерами станцій, спільна для всіх рівнів заняття №16.
 *  - isMyLocationEnabled показує синю точку поточної позиції користувача;
 *  - вибраний маркер (selectedId) має інший колір і відкриту InfoWindow;
 *  - onMarkerClick повідомляє екран про вибір станції.
 */
@Composable
fun StationMap(
    modifier: Modifier,
    stations: List<BatteryStation>,
    selectedId: Int?,
    cameraPositionState: CameraPositionState,
    hasPermission: Boolean,
    onMarkerClick: (BatteryStation) -> Unit = {}
) {
    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraPositionState,
        properties = MapProperties(isMyLocationEnabled = hasPermission),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = true,
            myLocationButtonEnabled = hasPermission
        )
    ) {
        stations.forEach { station ->
            val markerState = rememberMarkerState(
                key = station.id.toString(),
                position = LatLng(station.latitude, station.longitude)
            )
            val isSelected = station.id == selectedId

            // InfoWindow відкривається автоматично у вибраного маркера
            LaunchedEffect(isSelected) { if (isSelected) markerState.showInfoWindow() }

            Marker(
                state = markerState,
                title = station.name,
                snippet = "${station.type} • ${station.status.label} • ${station.powerKw} кВт",
                icon = BitmapDescriptorFactory.defaultMarker(
                    if (isSelected) BitmapDescriptorFactory.HUE_AZURE
                    else BitmapDescriptorFactory.HUE_RED
                ),
                onClick = {
                    onMarkerClick(station)
                    false // false → показати стандартну InfoWindow
                }
            )
        }
    }
}
