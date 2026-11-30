package com.example.batterystorage.practice5.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val LEVEL_TITLES = listOf("Базовий", "Середній", "Просунутий")

/**
 * Каркас екрана практичного заняття: заголовок, кнопка «Назад» і вкладки
 * рівнів складності (аналог DisplayModeSelector з методички).
 */
@Composable
fun LevelScaffold(
    title: String,
    onBack: () -> Unit,
    initialLevel: Int = 0,
    content: @Composable (level: Int) -> Unit
) {
    var level by rememberSaveable { mutableIntStateOf(initialLevel) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("← Меню") }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        PrimaryTabRow(selectedTabIndex = level) {
            LEVEL_TITLES.forEachIndexed { i, t ->
                Tab(selected = level == i, onClick = { level = i }, text = { Text(t) })
            }
        }
        content(level)
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/**
 * Міні-графік (sparkline) на Canvas: масштабує значення між min і max
 * та з’єднує точки ламаною. Опційно малює горизонтальну лінію порогу.
 */
@Composable
fun Sparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    threshold: Float? = null,
    thresholdColor: Color = MaterialTheme.colorScheme.error
) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        var lo = values.min()
        var hi = values.max()
        threshold?.let { lo = minOf(lo, it); hi = maxOf(hi, it) }
        if (hi - lo < 1e-3f) { hi += 0.5f; lo -= 0.5f }
        fun y(v: Float) = size.height - (v - lo) / (hi - lo) * size.height
        val dx = size.width / (values.size - 1)
        threshold?.let {
            drawLine(thresholdColor.copy(alpha = 0.6f), Offset(0f, y(it)), Offset(size.width, y(it)), 2f)
        }
        val path = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(0f, y(v)) else lineTo(i * dx, y(v)) }
        }
        drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}
