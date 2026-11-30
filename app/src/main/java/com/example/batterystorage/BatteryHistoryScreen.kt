
package com.example.batterystorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.database.BatteryEntity
import com.example.batterystorage.viewmodel.BatteryViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BatteryHistoryScreen(
    batteryViewModel: BatteryViewModel,
    onBackClick: () -> Unit
) {
    val history by batteryViewModel.batteryHistory
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val averageLevel by batteryViewModel.averageBatteryLevel
        .collectAsStateWithLifecycle(initialValue = 0.0)

    var selectedStatus by remember {
        mutableStateOf("Усі")
    }

    var sorting by remember {
        mutableStateOf("Новіші")
    }

    val filteredHistory = remember(history, selectedStatus, sorting) {
        val filtered = if (selectedStatus == "Усі") {
            history
        } else {
            history.filter {
                it.status.equals(
                    selectedStatus,
                    ignoreCase = true
                )
            }
        }

        when (sorting) {
            "Заряд ↑" -> filtered.sortedBy { it.batteryLevel }
            "Заряд ↓" -> filtered.sortedByDescending { it.batteryLevel }
            else -> filtered.sortedWith(
                compareByDescending<BatteryEntity> { it.timestamp }
                    .thenByDescending { it.id }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Історія показників",
            style = MaterialTheme.typography.headlineSmall
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onBackClick,
                modifier = Modifier.weight(1f)
            ) {
                Text("Назад")
            }

            Button(
                onClick = {
                    batteryViewModel.clearHistory()
                },
                enabled = history.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Text("Очистити")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Статистика батареї",
                    style = MaterialTheme.typography.titleMedium
                )

                Text("Усього записів: ${history.size}")

                Text(
                    text = "Середній заряд: %.1f%%".format(
                        Locale.getDefault(),
                        averageLevel
                    )
                )
            }
        }

        Text(
            text = "Фільтр за станом",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleSmall
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Усі", "Заряджання").forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status) }
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Розряджання", "Очікування").forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status) }
                        )
                    }
                }

                Text(
                    text = "Сортування",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Новіші", "Заряд ↑", "Заряд ↓").forEach { option ->
                        FilterChip(
                            selected = sorting == option,
                            onClick = { sorting = option },
                            label = { Text(option) }
                        )
                    }
                }

                Text(
                    text = "Знайдено записів: ${filteredHistory.size}",
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }

            if (filteredHistory.isEmpty()) {
                item {
                    Text(
                        text = "Записів за вибраним фільтром немає",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(
                    items = filteredHistory,
                    key = { it.id }
                ) { battery ->
                    BatteryHistoryItem(battery)
                }
            }
        }
    }
}

@Composable
fun BatteryHistoryItem(battery: BatteryEntity) {
    val formattedDate = remember(battery.timestamp) {
        SimpleDateFormat(
            "dd.MM.yyyy HH:mm:ss",
            Locale.getDefault()
        ).format(Date(battery.timestamp))
    }

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Рівень заряду: ${battery.batteryLevel}%",
                style = MaterialTheme.typography.titleMedium
            )

            Text("Ємність: ${battery.capacity} кВт·год")
            Text("Потужність: ${battery.power} кВт")
            Text("Стан: ${battery.status}")
        }
    }
}
