package com.example.batterystorage.practice6.resources

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.batterystorage.practice6.common.Hint
import com.example.batterystorage.practice6.common.P6Card
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.f
import com.example.batterystorage.practice6.common.formatBytes
import kotlin.math.cos
import kotlin.math.sin

/** Практичне заняття №26 — моніторинг ресурсів пристрою та налаштування інтерфейсу в реальному часі. */
@Composable
fun ResourceScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val vm: ResourceViewModel = viewModel(factory = viewModelFactory {
        initializer { ResourceViewModel(DeviceResourceSampler(app), DataStoreUiSettings(app)) }
    })
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val interval by vm.effectiveInterval.collectAsStateWithLifecycle()
    val actions = ResourceActions(vm::setTheme, vm::setDynamicColor, vm::setInterval, vm::setAdaptive, vm::toggleRunning)
    P6Scaffold("№26 Ресурси пристрою", onBack) { tab ->
        val s = snap
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Збір показників…") }
        } else when (tab) {
            0 -> BasicResourceContent(s)
            1 -> MediumResourceContent(s, history, settings, actions)
            else -> AdvancedResourceContent(s, history, settings, running, interval, actions)
        }
    }
}

data class ResourceActions(
    val onTheme: (ThemeMode) -> Unit,
    val onDynamic: (Boolean) -> Unit,
    val onInterval: (Long) -> Unit,
    val onAdaptive: (Boolean) -> Unit,
    val onToggleRunning: () -> Unit
)

/**
 * Кольори рівнів, узгоджені з темою: у темній темі — світліші відтінки,
 * щоб зберегти контраст (динамічна адаптація компонентів до теми).
 */
@Composable
fun levelColor(level: ResourceLevel): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (level) {
        ResourceLevel.OK -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
        ResourceLevel.WARN -> if (dark) Color(0xFFFFD54F) else Color(0xFFF9A825)
        ResourceLevel.CRIT -> if (dark) Color(0xFFE57373) else Color(0xFFC62828)
    }
}

fun cpuLevel(v: Float) = ResourceMath.level(v, 60f, 85f)
fun memLevel(v: Float) = ResourceMath.level(v, 75f, 90f)
fun batteryLevel(v: Float) = ResourceMath.level(v, 30f, 15f, lowerIsWorse = true)
fun storageLevel(v: Float) = ResourceMath.level(v, 80f, 95f)

// ------------------------------ Базовий ------------------------------

@Composable
fun BasicResourceContent(s: ResourceSnapshot) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val cpu = s.cpuPercent ?: s.appCpuPercent
        ProgressRow("Процесор (CPU)", cpu, "${cpu.f(0)} % · ${s.cpuSource.label}", cpuLevel(cpu), "bar_cpu")
        ProgressRow("Оперативна пам’ять", s.memUsedPercent,
            "${s.memUsedPercent.f(0)} % · вільно ${formatBytes(s.memAvailable)} з ${formatBytes(s.memTotal)}", memLevel(s.memUsedPercent), "bar_mem")
        val b = s.batteryPercent ?: 0f
        ProgressRow("Батарея", b, "${b.f(0)} %" + if (s.charging) " · заряджається" else "", batteryLevel(b), "bar_battery")
        Hint("Показники оновлюються у фоновому потоці й надходять у UI через StateFlow — інтерфейс не блокується.")
    }
}

@Composable
private fun ProgressRow(title: String, percent: Float, caption: String, level: ResourceLevel, tag: String) {
    val animated by animateFloatAsState(percent / 100f, tween(500), label = tag)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        LinearProgressIndicator({ animated }, Modifier.fillMaxWidth().height(10.dp).testTag(tag), color = levelColor(level))
        Text(caption, style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------ Середній ------------------------------

@Composable
fun MediumResourceContent(s: ResourceSnapshot, h: ResourceHistory, settings: UiSettings, a: ResourceActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeSelector(settings, a)
        val cpu = s.cpuPercent ?: s.appCpuPercent
        val bat = s.batteryPercent ?: 0f
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GaugeCard("CPU", cpu, cpuLevel(cpu), Modifier.weight(1f))
            GaugeCard("RAM", s.memUsedPercent, memLevel(s.memUsedPercent), Modifier.weight(1f))
            GaugeCard("Батарея", bat, batteryLevel(bat), Modifier.weight(1f), inverted = true)
        }
        P6Card("Кольорова шкала навантаження") {
            HeatStrip("CPU", cpu)
            HeatStrip("RAM", s.memUsedPercent)
        }
        P6Card("Історія CPU / RAM, %") {
            HistoryChart(listOf(h.cpu to MaterialTheme.colorScheme.primary, h.memory to MaterialTheme.colorScheme.tertiary), 100f,
                Modifier.fillMaxWidth().height(120.dp).testTag("history_chart"))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("— CPU", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                Text("— RAM", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun ThemeSelector(settings: UiSettings, a: ResourceActions) {
    P6Card("Тема інтерфейсу (зберігається)") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemeMode.entries.forEach { t -> FilterChip(settings.theme == t, { a.onTheme(t) }, { Text(t.label) }, Modifier.testTag("theme_${t.name}")) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(settings.dynamicColor, a.onDynamic)
            Text("Кольори з шпалер (Android 12+)", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Кругова шкала з градієнтом зелений→жовтий→червоний і стрілкою.
 * Значення стрілки та колір числа анімуються, кольори фону/тексту
 * беруться з MaterialTheme — компонент сам адаптується до світлої/темної теми.
 */
@Composable
fun RadialGauge(value: Float, level: ResourceLevel, modifier: Modifier = Modifier, inverted: Boolean = false) {
    val v by animateFloatAsState(value.coerceIn(0f, 100f), tween(600), label = "gauge")
    val color by animateColorAsState(levelColor(level), tween(400), label = "gaugeColor")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val needle = MaterialTheme.colorScheme.onSurface
    val ok = levelColor(ResourceLevel.OK); val warn = levelColor(ResourceLevel.WARN); val crit = levelColor(ResourceLevel.CRIT)
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.minDimension * 0.11f
            val d = size.width - w
            val tl = Offset(w / 2, w / 2)
            val stops = if (inverted) listOf(crit, warn, ok) else listOf(ok, warn, crit)
            drawArc(track, 180f, 180f, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
            drawArc(Brush.sweepGradient(0.5f to stops[0], 0.75f to stops[1], 1f to stops[2], center = Offset(tl.x + d / 2, tl.y + d / 2)),
                180f, 180f * v / 100f, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
            val a = Math.toRadians(180.0 + 180.0 * v / 100.0)
            val c = Offset(tl.x + d / 2, tl.y + d / 2)
            val len = d / 2 * 0.72f
            drawLine(needle, c, Offset(c.x + len * cos(a).toFloat(), c.y + len * sin(a).toFloat()), 5f, cap = StrokeCap.Round)
            drawCircle(needle, 8f, c)
        }
        Text("${v.f(0)}%", color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun GaugeCard(title: String, value: Float, level: ResourceLevel, modifier: Modifier, inverted: Boolean = false) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            RadialGauge(value, level, Modifier.fillMaxWidth().height(70.dp).testTag("gauge_$title"), inverted)
        }
    }
}

/** Горизонтальна «теплова» шкала: маркер плавно рухається по градієнту. */
@Composable
fun HeatStrip(label: String, value: Float) {
    val v by animateFloatAsState(value.coerceIn(0f, 100f) / 100f, tween(500), label = "heat$label")
    val marker = MaterialTheme.colorScheme.onSurface
    val colors = listOf(levelColor(ResourceLevel.OK), levelColor(ResourceLevel.WARN), levelColor(ResourceLevel.CRIT))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelMedium)
        Canvas(Modifier.weight(1f).height(18.dp)) {
            drawRoundRect(Brush.horizontalGradient(colors), cornerRadius = androidx.compose.ui.geometry.CornerRadius(9f))
            val x = size.width * v
            drawLine(marker, Offset(x, -2f), Offset(x, size.height + 2f), 5f, cap = StrokeCap.Round)
        }
        Text(" ${(v * 100).f(0)}%", style = MaterialTheme.typography.labelMedium)
    }
}

/** Графік історії з заливкою під лінією; кілька серій на одній осі. */
@Composable
fun HistoryChart(series: List<Pair<List<Float>, Color>>, maxY: Float?, modifier: Modifier = Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        for (i in 0..4) { val y = size.height * i / 4; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
        val top = maxY ?: (series.flatMap { it.first }.maxOrNull() ?: 1f).coerceAtLeast(1f) * 1.15f
        series.forEach { (values, color) ->
            if (values.size < 2) return@forEach
            val dx = size.width / (ResourceMath.HISTORY - 1)
            val x0 = size.width - (values.size - 1) * dx
            fun pt(i: Int) = Offset(x0 + i * dx, size.height - (values[i] / top).coerceIn(0f, 1f) * size.height)
            val line = Path().apply { values.indices.forEach { if (it == 0) moveTo(pt(it).x, pt(it).y) else lineTo(pt(it).x, pt(it).y) } }
            val area = Path().apply { addPath(line); lineTo(pt(values.lastIndex).x, size.height); lineTo(x0, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(line, color, style = Stroke(3.5f, cap = StrokeCap.Round))
        }
    }
}

// ------------------------------ Просунутий ------------------------------

@Composable
fun AdvancedResourceContent(
    s: ResourceSnapshot, h: ResourceHistory, settings: UiSettings, running: Boolean, intervalMs: Long, a: ResourceActions
) {
    // Адаптивна розкладка: на широкому екрані (планшет, альбомна орієнтація) — дві колонки
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 600.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlsCard(settings, running, intervalMs, s.sampleCostMs, a)
            val cards: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> CpuCard(s, h, m) }, { m -> MemoryCard(s, h, m) }, { m -> BatteryCard(s, h, m) },
                { m -> NetworkCard(s, h, m) }, { m -> StorageCard(s, m) }
            )
            if (wide) cards.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { pair.forEach { it(Modifier.weight(1f)) } }
            } else cards.forEach { it(Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun ControlsCard(settings: UiSettings, running: Boolean, intervalMs: Long, costMs: Long, a: ResourceActions) {
    P6Card("Керування моніторингом") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(a.onToggleRunning, Modifier.testTag("toggle_monitor")) { Text(if (running) "⏸ Пауза" else "▶ Продовжити") }
            Text("інтервал ${intervalMs} мс · збір ${costMs} мс", style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(500L, 1_000L, 2_000L, 5_000L).forEach { ms ->
                FilterChip(settings.intervalMs == ms, { a.onInterval(ms) }, { Text("${ms / 1000.0} с") }, Modifier.testTag("interval_$ms"))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(settings.adaptiveInterval, a.onAdaptive, Modifier.testTag("adaptive"))
            Text("Енергоощадний режим: рідше оновлювати при низькому заряді", style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemeMode.entries.forEach { t -> FilterChip(settings.theme == t, { a.onTheme(t) }, { Text(t.label) }) }
        }
    }
}

/** Картка ресурсу: дотик розгортає деталі (інтерактивний елемент). */
@Composable
private fun ResourceCard(title: String, value: String, level: ResourceLevel, modifier: Modifier, details: @Composable () -> Unit, chart: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val accent by animateColorAsState(levelColor(level), tween(400), label = "acc$title")
    Card(modifier.animateContentSize().clickable { expanded = !expanded }.testTag("res_$title"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp)) { Canvas(Modifier.fillMaxSize()) { drawCircle(accent) } }
                Text("  $title", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(value, color = accent, fontWeight = FontWeight.Bold)
            }
            chart()
            AnimatedVisibility(expanded) { Column { details() } }
            if (!expanded) Hint("Торкніться, щоб переглянути деталі")
        }
    }
}

@Composable
private fun CpuCard(s: ResourceSnapshot, h: ResourceHistory, m: Modifier) {
    val cpu = s.cpuPercent ?: s.appCpuPercent
    ResourceCard("CPU", "${cpu.f(0)} %", cpuLevel(cpu), m,
        details = { Text("Джерело: ${s.cpuSource.label}\nЯдер: ${s.cores} · процес застосунку: ${s.appCpuPercent.f(1)} %", style = MaterialTheme.typography.bodySmall) },
        chart = { HistoryChart(listOf(h.cpu to levelColor(cpuLevel(cpu))), 100f, Modifier.fillMaxWidth().height(70.dp)) })
}

@Composable
private fun MemoryCard(s: ResourceSnapshot, h: ResourceHistory, m: Modifier) {
    ResourceCard("Пам’ять", "${s.memUsedPercent.f(0)} %", memLevel(s.memUsedPercent), m,
        details = {
            Text("Вільно ${formatBytes(s.memAvailable)} з ${formatBytes(s.memTotal)}" + (if (s.lowMemory) " · СИСТЕМІ БРАКУЄ ПАМ’ЯТІ" else "") +
                "\nКупа застосунку: ${formatBytes(s.appHeapUsed)} з ${formatBytes(s.appHeapMax)} (${s.heapPercent.f(0)} %)", style = MaterialTheme.typography.bodySmall)
        },
        chart = { HistoryChart(listOf(h.memory to levelColor(memLevel(s.memUsedPercent))), 100f, Modifier.fillMaxWidth().height(70.dp)) })
}

@Composable
private fun BatteryCard(s: ResourceSnapshot, h: ResourceHistory, m: Modifier) {
    val b = s.batteryPercent ?: 0f
    ResourceCard("Батарея", "${b.f(0)} %" + if (s.charging) " ⚡" else "", batteryLevel(b), m,
        details = {
            Text(listOfNotNull(
                "Стан: ${s.batteryHealth}", s.batteryTempC?.let { "Температура: ${it.f(1)} °C" },
                s.batteryVoltage?.let { "Напруга: ${it.f(2)} В" }, s.batteryCurrentMa?.let { "Струм: ${it.f(0)} мА" }
            ).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
        },
        chart = { HistoryChart(listOf(h.battery to levelColor(batteryLevel(b))), 100f, Modifier.fillMaxWidth().height(70.dp)) })
}

@Composable
private fun NetworkCard(s: ResourceSnapshot, h: ResourceHistory, m: Modifier) {
    val level = if (s.network == NetworkType.NONE) ResourceLevel.WARN else ResourceLevel.OK
    ResourceCard("Мережа", s.network.label, level, m,
        details = { Text("Прийом: ${ResourceMath.formatRate(s.rxBytesPerSec)}\nПередача: ${ResourceMath.formatRate(s.txBytesPerSec)}", style = MaterialTheme.typography.bodySmall) },
        chart = {
            HistoryChart(listOf(h.rx to MaterialTheme.colorScheme.primary, h.tx to MaterialTheme.colorScheme.tertiary), null, Modifier.fillMaxWidth().height(70.dp))
            Text("↓ ${ResourceMath.formatRate(s.rxBytesPerSec)}   ↑ ${ResourceMath.formatRate(s.txBytesPerSec)}", style = MaterialTheme.typography.labelSmall)
        })
}

@Composable
private fun StorageCard(s: ResourceSnapshot, m: Modifier) {
    ResourceCard("Сховище", "${s.storageUsedPercent.f(0)} %", storageLevel(s.storageUsedPercent), m,
        details = {
            Text("Вільно ${formatBytes(s.storageFree)} з ${formatBytes(s.storageTotal)}\nФайли застосунку (звіти, медіа, CSV/JSON): ${formatBytes(s.appFilesBytes)}",
                style = MaterialTheme.typography.bodySmall)
        },
        chart = { HeatStrip("зайнято", s.storageUsedPercent) })
}
