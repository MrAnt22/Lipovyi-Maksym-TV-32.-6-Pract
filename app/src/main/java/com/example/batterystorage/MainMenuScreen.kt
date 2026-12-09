
package com.example.batterystorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun MainMenuScreen(
    onBatteryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onInformationClick: () -> Unit,
    onRemoteClick: () -> Unit,
    onAuthClick: () -> Unit,
    onFlowClick: () -> Unit,
    onStationsBasicClick: () -> Unit,
    onStationsClick: () -> Unit,
    onStationsMapClick: () -> Unit,
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
    onAdvancedClick: () -> Unit,
    onGpsBasicClick: () -> Unit,
    onGpsMediumClick: () -> Unit,
    onGpsAdvancedClick: () -> Unit,
    onSensorsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onChartsClick: () -> Unit,
    onComponentsClick: () -> Unit,
    onLogout: () -> Unit,
    onPractice6: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Battery Storage",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Демонстрації практичних робіт № 1–6",
            style = MaterialTheme.typography.titleLarge
        )

        Button(
            onClick = onBatteryClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Стан батареї")
        }

        Button(
            onClick = onSettingsClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Налаштування батареї")
        }

        Button(
            onClick = onHistoryClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Історія показників")
        }

        Button(
            onClick = onRemoteClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("REST API")
        }

        Button(
            onClick = onAuthClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Авторизація API")
        }

        Button(
            onClick = onFlowClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Flow та Coroutines")
        }

        Button(onClick = onStationsBasicClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції: простий список")
        }
        Button(onClick = onStationsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції: картки")
        }
        Button(onClick = onStationsMapClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції на мапі")
        }
        Button(onClick = onSearchClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції: пошук")
        }
        Button(onClick = onFilterClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції: фільтри і сортування")
        }
        Button(onClick = onAdvancedClick, modifier = Modifier.fillMaxWidth()) {
            Text("Станції: розширений список")
        }

        Button(onClick = onGpsBasicClick, modifier = Modifier.fillMaxWidth()) {
            Text("GPS: станції та моя позиція")
        }
        Button(onClick = onGpsMediumClick, modifier = Modifier.fillMaxWidth()) {
            Text("GPS: мапа і список")
        }
        Button(onClick = onGpsAdvancedClick, modifier = Modifier.fillMaxWidth()) {
            Text("GPS: мапа з фільтрами")
        }

        // ----- Практична робота №5 -----
        Button(onClick = onSensorsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Сенсори: температура, струм, напруга")
        }
        Button(onClick = onNotificationsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Сповіщення")
        }
        Button(onClick = onChartsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Графіки енергоспоживання")
        }
        Button(onClick = onComponentsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Компоненти для датчиків")
        }

        // ----- Практична робота №6 (заняття 21–27) -----
        Text("Практична робота №6", style = MaterialTheme.typography.titleMedium)
        com.example.batterystorage.practice6.navigation.Practice6Routes.MENU.forEach { (label, route) ->
            Button(onClick = { onPractice6(route) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }

        Button(
            onClick = onInformationClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Інформація про систему")
        }



        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Повернутися до продукту")
        }
    }
}
