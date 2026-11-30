package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.batterystorage.practice4.data.BatteryStation

/**
 * Картка станції. Використовується і у списку, і поруч із мапою.
 * selected = true підсвічує картку (синхронізація з маркером на мапі).
 */
@Composable
fun StationCard(
    station: BatteryStation,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 6.dp else 2.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(station.name, style = MaterialTheme.typography.titleMedium)
            Text("${station.type} • ${station.status.label}", style = MaterialTheme.typography.bodyMedium)
            Text(station.description, style = MaterialTheme.typography.bodySmall)
            Text(
                "Потужність: ${station.powerKw} кВт • Заряд: ${station.chargePercent}%",
                style = MaterialTheme.typography.bodySmall
            )
            Text("Оновлено: ${station.lastUpdateText}", style = MaterialTheme.typography.labelSmall)
        }
    }
}
