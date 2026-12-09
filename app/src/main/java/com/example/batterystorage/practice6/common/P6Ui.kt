package com.example.batterystorage.practice6.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Вкладки трьох рівнів складності; деякі заняття додають четверту — «ДЗ» (домашнє завдання за варіантом 10). */
val P6_LEVELS = listOf("Базовий", "Середній", "Просунутий")
val P6_LEVELS_WITH_HW = P6_LEVELS + "ДЗ"

/**
 * Каркас екрана заняття практичної роботи №6: кнопка «Меню», заголовок і
 * прокручуваний рядок вкладок. Обрана вкладка переживає поворот екрана
 * (rememberSaveable).
 */
@Composable
fun P6Scaffold(
    title: String,
    onBack: () -> Unit,
    tabs: List<String> = P6_LEVELS,
    initialTab: Int = 0,
    content: @Composable (tab: Int) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    // Surface задає фон і колір тексту з поточної теми — коректно і в світлій, і в темній
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("p6_back")) { Text("← Меню") }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            tabs.forEachIndexed { i, t ->
                Tab(
                    selected = tab == i, onClick = { tab = i },
                    text = { Text(t) }, modifier = Modifier.testTag("tab_$i")
                )
            }
        }
        content(tab)
    }
    }
}

/** Картка-секція з заголовком. */
@Composable
fun P6Card(
    title: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = containerColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title.isNotEmpty()) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

/** Плитка «показник — значення» для коротких підсумків. */
@Composable
fun MetricTile(label: String, value: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Пояснювальна примітка (сірий дрібний текст). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Число з фіксованою кількістю знаків після коми (крапка як роздільник — однаково в UI, CSV і PDF). */
fun Double.f(digits: Int = 1): String = String.format(Locale.US, "%.${digits}f", this)
fun Float.f(digits: Int = 1): String = toDouble().f(digits)

/** Розмір файлу людською мовою: 512 Б, 1.4 КБ, 3.2 МБ. */
fun formatBytes(bytes: Long): String = when {
    bytes < 0 -> "—"
    bytes < 1024 -> "$bytes Б"
    bytes < 1024L * 1024 -> "${(bytes / 1024.0).f(1)} КБ"
    bytes < 1024L * 1024 * 1024 -> "${(bytes / 1024.0 / 1024).f(1)} МБ"
    else -> "${(bytes / 1024.0 / 1024 / 1024).f(2)} ГБ"
}
