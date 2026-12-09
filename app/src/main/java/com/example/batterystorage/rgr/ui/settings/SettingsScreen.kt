package com.example.batterystorage.rgr.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice5.notifications.NotificationHelper
import com.example.batterystorage.rgr.settings.ProductSettings
import com.example.batterystorage.rgr.settings.ProductSettingsRepository
import com.example.batterystorage.rgr.ui.components.EssSection
import com.example.batterystorage.rgr.ui.components.EssTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Налаштування продукту. Кожна зміна синхронізації одразу перепланує задачу
 * WorkManager через [onScheduleSync], щоб стан задачі завжди відповідав налаштуванням.
 */
class SettingsViewModel(
    private val repo: ProductSettingsRepository,
    private val onScheduleSync: (enabled: Boolean, intervalMinutes: Int) -> Unit
) : ViewModel() {

    val settings: StateFlow<ProductSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductSettings())

    fun setNotifications(on: Boolean) = viewModelScope.launch { repo.setNotifications(on) }

    fun setBackgroundSync(on: Boolean) = viewModelScope.launch {
        repo.setBackgroundSync(on)
        onScheduleSync(on, settings.value.syncIntervalMinutes)
    }

    fun setInterval(minutes: Int) = viewModelScope.launch {
        repo.setSyncInterval(minutes)
        if (settings.value.backgroundSyncEnabled) onScheduleSync(true, minutes)
    }
}

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onNotifications: (Boolean) -> Unit = {},
    val onBackgroundSync: (Boolean) -> Unit = {},
    val onInterval: (Int) -> Unit = {},
    val onDemos: () -> Unit = {},
    val onLogout: () -> Unit = {},
    /** Практична №27: у flavor «prod» розділ для розробника приховано (BuildConfig.SHOW_DEMOS = false). */
    val showDemos: Boolean = true
)

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, userName: String, userEmail: String, actions: SettingsActions) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Android 13+: дозвіл на сповіщення запитується в момент їх увімкнення (практична № 5)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setNotifications(granted)
    }
    SettingsContent(
        s, userName, userEmail,
        actions.copy(
            onNotifications = { on ->
                if (on && Build.VERSION.SDK_INT >= 33 && !NotificationHelper.hasPermission(context)) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else viewModel.setNotifications(on)
            },
            onBackgroundSync = { viewModel.setBackgroundSync(it) },
            onInterval = { viewModel.setInterval(it) }
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(s: ProductSettings, userName: String, userEmail: String, actions: SettingsActions = SettingsActions()) {
    EssTheme {
        Scaffold(topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Налаштування") },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("settings_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                }
            )
        }) { padding ->
            LazyColumn(
                Modifier.padding(padding).fillMaxSize().testTag("settings"),
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    EssSection("Профіль") {
                        Text(userName.ifBlank { "Користувач" }, fontWeight = FontWeight.SemiBold)
                        if (userEmail.isNotBlank()) Text(userEmail, style = MaterialTheme.typography.bodySmall)
                        Text("Обліковий запис зберігається локально (DataStore)", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    EssSection("Сповіщення") {
                        SwitchRow("Сповіщення про аварії і перегрів", "Системні сповіщення для всіх об'єктів",
                            s.notificationsEnabled, actions.onNotifications, "switch_notifications")
                    }
                }
                item {
                    EssSection("Обмін із сервером") {
                        SwitchRow("Фонова синхронізація", "WorkManager вивантажує телеметрію за наявності мережі",
                            s.backgroundSyncEnabled, actions.onBackgroundSync, "switch_sync")
                        Text("Інтервал", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProductSettings.INTERVALS.forEach { m ->
                                FilterChip(
                                    s.syncIntervalMinutes == m, { actions.onInterval(m) },
                                    label = { Text(if (m < 60) "$m хв" else "${m / 60} год") },
                                    enabled = s.backgroundSyncEnabled, modifier = Modifier.testTag("interval_$m")
                                )
                            }
                        }
                    }
                }
                if (actions.showDemos) item {
                    EssSection("Для розробника") {
                        Text("Окремі екрани практичних робіт № 1–6, з яких зібрано продукт", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = actions.onDemos, modifier = Modifier.fillMaxWidth().testTag("open_demos")) {
                            Text("Демонстрації практичних робіт")
                        }
                    }
                }
                item {
                    Button(
                        onClick = actions.onLogout, modifier = Modifier.fillMaxWidth().testTag("logout"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Вийти з облікового запису") }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}
