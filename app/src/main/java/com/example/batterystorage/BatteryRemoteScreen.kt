package com.example.batterystorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.network.BatteryApiModel
import com.example.batterystorage.viewmodel.BatteryViewModel

@Composable
fun BatteryRemoteScreen(
    batteryViewModel: BatteryViewModel,
    onBackClick: () -> Unit
) {
    val remoteState by batteryViewModel.remoteUiState
        .collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "REST API",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Тестові дані із зовнішнього сервера",
            style = MaterialTheme.typography.bodyMedium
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
                    batteryViewModel.loadRemoteRecords()
                },
                enabled = !remoteState.isLoading,
                modifier = Modifier.weight(1f)
            ) {
                Text("Завантажити")
            }
        }


        if (remoteState.isLoading) {
            CircularProgressIndicator()

            Text(
                text = "Завантаження даних...",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = "Спроба ${remoteState.currentAttempt} " +
                        "із ${remoteState.maxAttempts}",
                color = MaterialTheme.colorScheme.primary
            )
        }


        remoteState.error?.let { error ->
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Помилка мережі",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(error)
                    Text(
                        text = "Виконано спроб: ${remoteState.currentAttempt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            batteryViewModel.loadRemoteRecords()
                        }
                    ) {
                        Text("Повторити")
                    }
                }
            }
        }

        if (!remoteState.isLoading && remoteState.error == null) {
            Text(
                text = "Отримано записів: ${remoteState.records.size}",
                style = MaterialTheme.typography.titleMedium
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = remoteState.records,
                key = { it.id }
            ) { record ->
                BatteryRemoteItem(record)
            }
        }
    }
}

@Composable
fun BatteryRemoteItem(record: BatteryApiModel) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Запис №${record.id}",
                style = MaterialTheme.typography.titleMedium
            )

            Text("Користувач: ${record.userId}")

            Text("Назва: ${record.title}")

            Text(
                text = if (record.completed) {
                    "Статус: виконано"
                } else {
                    "Статус: не виконано"
                },
                color = if (record.completed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
    }
}
