package com.example.batterystorage.practice4.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.batterystorage.practice4.data.BatteryStation
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng

/** Поточний стан геолокації користувача. */
class UserLocation(
    val hasPermission: Boolean,
    val position: LatLng?,
    val requestPermission: () -> Unit
)

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

/**
 * Запитує дозвіл на геолокацію та отримує поточну позицію через
 * FusedLocationProviderClient. Оновлення позиції автоматично припиняються,
 * коли екран закривається (onDispose) — це економить батарею.
 */
@SuppressLint("MissingPermission") // дозвіл перевіряється через hasPermission
@Composable
fun rememberUserLocation(): UserLocation {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    var position by remember { mutableStateOf<LatLng?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> hasPermission = result.values.any { it } }

    val requestPermission: () -> Unit = {
        launcher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    // при першому відкритті екрана одразу просимо дозвіл
    LaunchedEffect(Unit) { if (!hasPermission) requestPermission() }

    DisposableEffect(hasPermission) {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { position = LatLng(it.latitude, it.longitude) }
            }
        }
        if (hasPermission) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L).build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
        onDispose { client.removeLocationUpdates(callback) }
    }

    return UserLocation(hasPermission, position, requestPermission)
}

/** Відстань від користувача до станції, км. */
fun distanceKm(from: LatLng, station: BatteryStation): Float {
    val out = FloatArray(1)
    Location.distanceBetween(
        from.latitude, from.longitude, station.latitude, station.longitude, out
    )
    return out[0] / 1000f
}

/** Текстовий блок зі станом геолокації та (за потреби) відстанню. */
@Composable
fun LocationStatus(userLocation: UserLocation, distanceText: String? = null) {
    Column {
        when {
            !userLocation.hasPermission -> {
                // обробка відсутності дозволу
                Text(
                    "Дозвіл на геолокацію не надано — ваша позиція недоступна.",
                    color = MaterialTheme.colorScheme.error
                )
                Button(onClick = userLocation.requestPermission) { Text("Надати дозвіл") }
            }
            userLocation.position == null -> Text("Визначаємо вашу позицію…")
            else -> Text(
                "Ви тут: %.5f, %.5f".format(
                    userLocation.position.latitude, userLocation.position.longitude
                )
            )
        }
        distanceText?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
    }
}
