package com.example.batterystorage.rgr.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Картка-секція з заголовком. */
@Composable
fun EssSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                trailing()
            }
            content()
        }
    }
}

/**
 * Кругова шкала рівня заряду (240°). Значення анімується, колір дуги
 * залежить від рівня, пунктирні мітки показують межі SoCmin і SoCmax.
 */
@Composable
fun SocGauge(
    soc: Double,
    socMin: Double,
    socMax: Double,
    modifier: Modifier = Modifier,
    diameter: Dp = 150.dp,
    caption: String = "SoC"
) {
    val animated by animateFloatAsState(soc.toFloat(), tween(600), label = "soc")
    val track = MaterialTheme.colorScheme.surfaceVariant
    val marker = MaterialTheme.colorScheme.outline
    val color = EssColors.forSoc(soc)
    Box(modifier.size(diameter).semantics { contentDescription = "Рівень заряду ${soc.fmt()} %" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter)) {
            val stroke = size.minDimension * 0.10f
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 150f, 240f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 150f, 240f * animated / 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            // Мітки меж SoC
            val r = size.minDimension / 2
            listOf(socMin, socMax).forEach { v ->
                val a = Math.toRadians(150.0 + 240.0 * v / 100.0)
                val c = center
                val p1 = Offset(c.x + (r - stroke * 1.6f) * kotlin.math.cos(a).toFloat(), c.y + (r - stroke * 1.6f) * kotlin.math.sin(a).toFloat())
                val p2 = Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
                drawLine(marker, p1, p2, strokeWidth = 3f)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${animated.toDouble().fmt()} %", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Плитка показника: підпис, значення, одиниця. */
@Composable
fun MetricTile(label: String, value: String, unit: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 3.dp), maxLines = 1)
            }
        }
    }
}

/** Схема потоків потужності «Мережа → Об'єкт ← Накопичувач». */
@Composable
fun PowerFlow(gridKw: Double, essKw: Double, loadKw: Double, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FlowNode("Мережа", "${gridKw.fmt(0)} кВт", EssColors.Grid, Modifier.weight(1f))
        FlowArrow(if (gridKw >= 0) "→" else "←", EssColors.Grid)
        FlowNode("Об'єкт", "${loadKw.fmt(0)} кВт", EssColors.Load, Modifier.weight(1f))
        FlowArrow(if (essKw > 0.5) "→" else if (essKw < -0.5) "←" else "·", if (essKw >= 0) EssColors.Charge else EssColors.Discharge)
        FlowNode(
            if (essKw > 0.5) "СНЕ: заряд" else if (essKw < -0.5) "СНЕ: розряд" else "СНЕ",
            "${abs(essKw).fmt(0)} кВт",
            if (essKw >= 0) EssColors.Charge else EssColors.Discharge,
            Modifier.weight(1f)
        )
    }
}

@Composable
private fun FlowNode(title: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier.background(color.copy(alpha = 0.10f), RoundedCornerShape(12.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun FlowArrow(symbol: String, color: Color) {
    Text(symbol, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}

/** Кольоровий кружок-позначка (для легенд і статусів). */
@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).background(color, CircleShape))
}

/** Горизонтальна смуга рівня (SoC стійки). */
@Composable
fun LevelBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        drawRoundRect(
            color, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        )
    }
}

/** Ряд графіка. */
data class ChartSeries(val name: String, val values: List<Float>, val color: Color, val dashed: Boolean = false)

/** Горизонтальна опорна лінія (поріг). */
data class ChartLimit(val value: Float, val label: String, val color: Color)

/**
 * Лінійний графік на Canvas для кількох рядів: сітка, підписи осі Y з «круглим»
 * кроком, підписи часу на осі X, опорні лінії порогів і легенда.
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    xLabels: List<String>,
    modifier: Modifier = Modifier,
    yUnit: String = "",
    limits: List<ChartLimit> = emptyList(),
    height: Dp = 200.dp,
    yMin: Float? = null,
    yMax: Float? = null,
    minSpan: Float = 1f
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val all = series.flatMap { it.values } + limits.map { it.value }
            if (all.isEmpty() || series.all { it.values.size < 2 }) return@Canvas
            var lo = yMin ?: all.min()
            var hi = yMax ?: all.max()
            if (hi - lo < minSpan) { val mid = (hi + lo) / 2; hi = mid + minSpan / 2; lo = mid - minSpan / 2 }
            val step = niceStep((hi - lo) / 4f)
            lo = floor(lo / step) * step
            hi = ceil(hi / step) * step

            val left = 44.dp.toPx()
            val bottom = 18.dp.toPx()
            val w = size.width - left - 4.dp.toPx()
            val h = size.height - bottom - 4.dp.toPx()
            fun y(v: Float) = 4.dp.toPx() + h - (v - lo) / (hi - lo) * h

            var tick = lo
            while (tick <= hi + step / 2) {
                val yy = y(tick)
                drawLine(gridColor, Offset(left, yy), Offset(left + w, yy), 1f)
                drawLabel(measurer, "${trimNum(tick, step)}$yUnit", Offset(2f, yy - 7.dp.toPx()), labelStyle)
                tick += step
            }
            limits.forEach { l ->
                val yy = y(l.value)
                drawLine(l.color, Offset(left, yy), Offset(left + w, yy), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                drawLabel(measurer, l.label, Offset(left + w - 90.dp.toPx(), yy - 14.dp.toPx()), labelStyle.copy(color = l.color))
            }
            series.forEach { s ->
                if (s.values.size < 2) return@forEach
                val dx = w / (s.values.size - 1)
                val path = Path()
                s.values.forEachIndexed { i, v -> if (i == 0) path.moveTo(left, y(v)) else path.lineTo(left + i * dx, y(v)) }
                drawPath(
                    path, s.color,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null)
                )
            }
            if (xLabels.isNotEmpty()) {
                val n = xLabels.size
                val shown = 5.coerceAtMost(n)
                for (k in 0 until shown) {
                    val idx = if (shown == 1) 0 else k * (n - 1) / (shown - 1)
                    val x = left + w * idx / (n - 1).coerceAtLeast(1)
                    val text = xLabels[idx]
                    val tw = measurer.measure(text, labelStyle).size.width
                    drawLabel(measurer, text, Offset((x - tw / 2f).coerceIn(left - 10f, size.width - tw), size.height - bottom + 3.dp.toPx()), labelStyle)
                }
            }
        }
        if (series.size > 1) {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                series.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(s.color, 8.dp)
                        Spacer(Modifier.width(4.dp))
                        Text(s.name, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(m: TextMeasurer, text: String, at: Offset, style: TextStyle) {
    drawText(m, text, topLeft = at, style = style)
}

/** «Круглий» крок сітки: 1, 2, 2.5 або 5 × 10ⁿ. */
fun niceStep(raw: Float): Float {
    if (raw <= 0f) return 1f
    val exp = floor(kotlin.math.log10(raw.toDouble())).toFloat()
    val base = Math.pow(10.0, exp.toDouble()).toFloat()
    val f = raw / base
    val nice = when {
        f <= 1f -> 1f
        f <= 2f -> 2f
        f <= 2.5f -> 2.5f
        f <= 5f -> 5f
        else -> 10f
    }
    return nice * base
}

/** Підпис поділки: кількість знаків після коми визначається кроком сітки. */
private fun trimNum(v: Float, step: Float): String {
    val digits = when {
        step >= 1f -> 0
        step >= 0.1f -> 1
        else -> 2
    }
    return String.format(java.util.Locale.US, "%.${digits}f", v).replace('.', ',').replace("-", "−")
}

/** Підпис-«пігулка» (статус, критичність). */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, maxLines = 1
    )
}
