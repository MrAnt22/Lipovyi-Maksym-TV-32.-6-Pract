package com.example.batterystorage.practice4.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice4.viewmodel.FlowViewModel
import com.example.batterystorage.practice4.viewmodel.MediumState

/** Практичне заняття №13: три рівні роботи з Flow та Coroutines. */
@Composable
fun FlowScreen(onBack: () -> Unit, viewModel: FlowViewModel = viewModel()) {
    // collectAsState перетворює StateFlow на Compose-стан:
    // кожне нове значення автоматично перемальовує UI
    val basicValues by viewModel.basicValues.collectAsState()
    val basicRunning by viewModel.basicRunning.collectAsState()
    val medium by viewModel.mediumState.collectAsState()
    val advanced by viewModel.advancedState.collectAsState()

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Flow та Coroutines", style = MaterialTheme.typography.headlineSmall)

        // ---------- Базовий ----------
        SectionCard("1. Базовий: холодний потік датчика заряду") {
            Button(onClick = viewModel::toggleBasic) {
                Text(if (basicRunning) "Зупинити" else "Запустити")
            }
            if (basicValues.isEmpty()) Text("Потік не запущено — значень немає")
            basicValues.forEach { Text("Заряд: $it %") }
        }

        // ---------- Середній ----------
        SectionCard("2. Середній: filter + sample + map + catch") {
            when (val state = medium) {
                MediumState.Loading -> CircularProgressIndicator()
                is MediumState.Data -> {
                    Text("Рівень заряду: ${state.level} %", style = MaterialTheme.typography.titleLarge)
                    Text(state.description)
                }
                is MediumState.Error -> {
                    Text("Помилка: ${state.message}", color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = viewModel::restartMedium) { Text("Перезапустити потік") }
                }
            }
        }

        // ---------- Просунутий ----------
        SectionCard("3. Просунутий: combine + retryWhen + гарячий потік") {
            if (advanced.charge == null || advanced.temperature == null) {
                CircularProgressIndicator()
            } else {
                Text("Заряд: ${advanced.charge} %")
                Text("Температура: ${"%.1f".format(advanced.temperature)} °C")
            }
            advanced.alert?.let {
                Text("⚠ $it", color = MaterialTheme.colorScheme.error)
            }
            advanced.retryInfo?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            advanced.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        OutlinedButton(onClick = onBack) { Text("Назад") }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
