package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.data.StationRepository

/** Екран детальної інформації про станцію (середній рівень заняття №14). */
@Composable
fun StationDetailScreen(stationId: Int, onBack: () -> Unit) {
    val station = StationRepository.byId(stationId)

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (station == null) {
            Text("Станцію не знайдено")
        } else {
            Text(station.name, style = MaterialTheme.typography.headlineSmall)
            Text("Тип: ${station.type}")
            Text("Статус: ${station.status.label}")
            Text("Потужність: ${station.powerKw} кВт")
            Text("Рівень заряду: ${station.chargePercent}%")
            Text("Координати: ${"%.4f".format(station.latitude)}, ${"%.4f".format(station.longitude)}")
            Text("Останнє оновлення: ${station.lastUpdateText}")
            Text(station.description)
        }
        OutlinedButton(onClick = onBack) { Text("Назад до списку") }
    }
}
