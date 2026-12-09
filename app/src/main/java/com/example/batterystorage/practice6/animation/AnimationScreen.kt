package com.example.batterystorage.practice6.animation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice5.sensors.SensorHub
import com.example.batterystorage.practice5.ui.Sparkline
import com.example.batterystorage.practice6.common.Hint
import com.example.batterystorage.practice6.common.MetricTile
import com.example.batterystorage.practice6.common.P6Card
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.P6_LEVELS_WITH_HW
import com.example.batterystorage.practice6.common.f

/**
 * Практичне заняття №21 — анімація та динамічна візуалізація змін даних.
 * Вкладки: базовий / середній / просунутий рівні та домашнє завдання
 * (анімований моніторинг SoC станцій накопичення енергії, варіант 10).
 */
@Composable
fun AnimationScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val motionVm: MotionViewModel = viewModel(factory = viewModelFactory {
        initializer { MotionViewModel(SensorHub.source(context)) }
    })
    val essVm: EssLiveViewModel = viewModel()
    P6Scaffold("№21 Анімація даних", onBack, tabs = P6_LEVELS_WITH_HW) { tab ->
        if (tab < 3) {
            // collectAsStateWithLifecycle: збір потоку зупиняється, коли екран не видно
            val motion by motionVm.motion.collectAsStateWithLifecycle()
            val simulate by motionVm.simulate.collectAsStateWithLifecycle()
            val style by motionVm.style.collectAsStateWithLifecycle()
            val selected by motionVm.selected.collectAsStateWithLifecycle()
            val paused by motionVm.paused.collectAsStateWithLifecycle()
            when (tab) {
                0 -> BasicMotionContent(motion, simulate, motionVm.hasSensors, motionVm::setSimulate)
                1 -> MediumMotionContent(motion, simulate, motionVm::setSimulate)
                else -> AdvancedMotionContent(
                    motion, style, selected, paused,
                    MotionActions(motionVm::setPalette, motionVm::setRange, motionVm::toggleSeries,
                        motionVm::togglePause, motionVm::select, motionVm::setSimulate),
                    simulate
                )
            }
        } else {
            val ess by essVm.state.collectAsStateWithLifecycle()
            val sel by essVm.selectedId.collectAsStateWithLifecycle()
            EssLiveContent(ess, sel, essVm::toggleSelected, essVm::command)
        }
    }
}

@Composable
private fun SimulationSwitch(simulate: Boolean, hasSensors: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Switch(simulate, onChange, modifier = Modifier.testTag("simulate"))
        Text(if (simulate) "Імітація руху" else "Реальні сенсори")
        if (!hasSensors) Hint("(акселерометр недоступний)")
    }
}

/** Базовий рівень: індикатор нахилу на акселерометрі. */
@Composable
fun BasicMotionContent(m: MotionState, simulate: Boolean, hasSensors: Boolean, onSimulate: (Boolean) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SimulationSwitch(simulate, hasSensors, onSimulate)
        Text("Індикатор нахилу пристрою", style = MaterialTheme.typography.titleMedium)
        BubbleLevel(m.tilt, Modifier.size(260.dp).testTag("bubble"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("крен (вліво/вправо)", "${m.tilt.rollDeg.f(1)}°", Modifier.weight(1f))
            MetricTile("тангаж (вперед/назад)", "${m.tilt.pitchDeg.f(1)}°", Modifier.weight(1f))
        }
        Text("Стан: ${m.tilt.level.label}", style = MaterialTheme.typography.titleSmall, color = levelColor(m.tilt.level))
        Hint(
            "Дані акселерометра надходять з ViewModel через StateFlow; " +
                "позиція кульки анімується animateOffsetAsState (пружина), колір — animateColorAsState."
        )
    }
}

/** Середній рівень: шкала й кругова діаграма, що змінюються в реальному часі. */
@Composable
fun MediumMotionContent(m: MotionState, simulate: Boolean, onSimulate: (Boolean) -> Unit) {
    val colors = MOTION_PALETTES[0].second
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SimulationSwitch(simulate, onChange = onSimulate)
        LevelBadge(m.tilt.level, Modifier.testTag("level_badge"))
        P6Card("Шкала кута нахилу") {
            TiltArcGauge(m.tilt, Modifier.fillMaxWidth().height(200.dp))
        }
        P6Card("Розподіл прискорення по осях") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AxisDonut(m.accel, colors, Modifier.size(140.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AxisBar("X", m.accel.x, colors[0])
                    AxisBar("Y", m.accel.y, colors[1])
                    AxisBar("Z", m.accel.z, colors[2])
                    Text("|a| = ${m.accel.magnitude.f(2)} м/с²", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Hint("API: animateFloatAsState (дуга, сектори), animateColorAsState, updateTransition + AnimatedContent (бейдж), rememberInfiniteTransition (пульсація при сильному нахилі).")
    }
}

/** Горизонтальна смужка значення осі; ширина анімується. */
@Composable
private fun AxisBar(label: String, v: Float, color: Color) {
    val frac by animateFloatAsState((kotlin.math.abs(v) / MotionMath.G).coerceIn(0f, 1f), tween(300), label = "bar$label")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", fontWeight = FontWeight.SemiBold, color = color)
        Canvas(Modifier.width(110.dp).height(10.dp)) {
            drawRect(color.copy(alpha = 0.18f))
            drawRect(color, size = Size(size.width * frac, size.height))
        }
        Text(" ${v.f(1)}", style = MaterialTheme.typography.bodySmall)
    }
}

/** Колбеки просунутого рівня, зібрані в один об’єкт. */
data class MotionActions(
    val onPalette: (Int) -> Unit,
    val onRange: (Float) -> Unit,
    val onToggleSeries: (Char) -> Unit,
    val onPause: () -> Unit,
    val onSelect: (Int?) -> Unit,
    val onSimulate: (Boolean) -> Unit
)

/** Просунутий рівень: акселерометр + гіроскоп, налаштування кольорів і масштабу, синхронізовані елементи. */
@Composable
fun AdvancedMotionContent(
    m: MotionState, style: VizStyle, selected: Int?, paused: Boolean, a: MotionActions, simulate: Boolean
) {
    val colors = MOTION_PALETTES[style.paletteIndex].second
    val ghost = selected?.let { m.history.getOrNull(it) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SimulationSwitch(simulate, onChange = a.onSimulate)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = a.onPause, modifier = Modifier.testTag("pause")) { Text(if (paused) "▶ Далі" else "⏸ Пауза") }
        }
        P6Card("Компас: yaw з гіроскопа + вектор прискорення") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorCompass(m.accel, m.yawDeg, style.range, colors, Modifier.size(190.dp), ghost?.accel)
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Поворот (yaw)", style = MaterialTheme.typography.labelMedium)
                    AnimatedNumber(m.yawDeg, "°", 24f)
                    Text("ω = ${m.gyro.magnitude.f(2)} рад/с", style = MaterialTheme.typography.bodySmall)
                    LevelBadge(m.tilt.level)
                }
            }
        }
        P6Card("Графік у реальному часі") {
            MotionChart(m.history, style, colors, selected, a.onSelect, Modifier.fillMaxWidth().height(180.dp).testTag("motion_chart"))
            AnimatedContent(
                targetState = ghost,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
                label = "selectedInfo"
            ) { s ->
                if (s == null) Hint("Торкніться або проведіть по графіку, щоб переглянути точку; подвійний дотик — скинути.")
                else Text(
                    "t=${s.tSec.f(1)} c · ax=${s.accel.x.f(2)} ay=${s.accel.y.f(2)} az=${s.accel.z.f(2)} · ω=${s.gyro.magnitude.f(2)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        P6Card("Налаштування відображення") {
            Text("Палітра", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MOTION_PALETTES.forEachIndexed { i, (name, _) ->
                    FilterChip(style.paletteIndex == i, { a.onPalette(i) }, { Text(name) }, Modifier.testTag("palette_$i"))
                }
            }
            Text("Масштаб осі: ±${style.range.f(0)} м/с²", style = MaterialTheme.typography.labelMedium)
            Slider(style.range, a.onRange, valueRange = 2f..30f, modifier = Modifier.testTag("range"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(style.showX, { a.onToggleSeries('x') }, { Text("X") })
                FilterChip(style.showY, { a.onToggleSeries('y') }, { Text("Y") })
                FilterChip(style.showZ, { a.onToggleSeries('z') }, { Text("Z") })
                FilterChip(style.showGyro, { a.onToggleSeries('g') }, { Text("Гіро") })
            }
        }
    }
}

// ----------------------------- Домашнє завдання -----------------------------

/**
 * ДЗ №21 (варіант 10): анімований моніторинг станцій накопичення енергії.
 * Кожна картка реагує на нові значення SoC і потужності з EssLiveViewModel:
 * кільце SoC і число плавно переходять від старого значення до нового,
 * стрілка тренду виїжджає (AnimatedContent), лінія потоку енергії
 * «тече» у напрямку заряду/розряду. Дотик на картку розгортає деталі.
 */
@Composable
fun EssLiveContent(
    s: EssLiveState, selectedId: Int?, onToggle: (Int) -> Unit, onCommand: (Int, StationStatus) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("ess_live"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("середній SoC", "${s.averageSoc.f(1)} %", Modifier.weight(1f), socColor(s.averageSoc))
                MetricTile("сумарна потужність", "${(s.totalPowerKw / 1000f).f(2)} МВт", Modifier.weight(1f))
                MetricTile("запасено", "${(s.storedKwh / 1000f).f(1)} МВт·год", Modifier.weight(1f))
            }
        }
        item {
            P6Card("Сумарна потужність парку (+ заряд / − розряд)") {
                Sparkline(s.totalPowerHistory, Modifier.fillMaxWidth().height(70.dp), threshold = 0f,
                    thresholdColor = MaterialTheme.colorScheme.outline)
            }
        }
        items(s.stations, key = { it.id }) { st ->
            StationLiveCard(st, expanded = st.id == selectedId, onClick = { onToggle(st.id) }, onCommand = onCommand)
        }
    }
}

@Composable
private fun StationLiveCard(st: LiveStation, expanded: Boolean, onClick: () -> Unit, onCommand: (Int, StationStatus) -> Unit) {
    val border by animateColorAsState(
        if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, label = "cardBg"
    )
    Card(
        Modifier.fillMaxWidth().animateContentSize().clickable(onClick = onClick).testTag("live_${st.id}"),
        colors = CardDefaults.cardColors(containerColor = border)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SocRing(st.soc, Modifier.size(64.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(st.name, fontWeight = FontWeight.SemiBold)
                    Text("${st.status.label} · ${(st.powerKw / 1000f).f(2)} МВт", style = MaterialTheme.typography.bodySmall)
                    EnergyFlowLine(st, Modifier.fillMaxWidth().height(10.dp).padding(top = 4.dp))
                }
                TrendArrow(st.trend)
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Тип: ${st.type} · ємність ${(st.capacityKwh / 1000f).f(1)} МВт·год · номінал ${(st.ratedPowerKw / 1000f).f(1)} МВт",
                        style = MaterialTheme.typography.bodySmall)
                    Text(
                        st.hoursToLimit?.let { (if (st.powerKw > 0) "До повного заряду" else "До розряду") + " ≈ ${it.f(1)} год" }
                            ?: "Станція не обмінюється енергією",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Sparkline(st.socHistory, Modifier.fillMaxWidth().height(50.dp), color = socColor(st.soc))
                    if (st.status != StationStatus.MAINTENANCE) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton({ onCommand(st.id, StationStatus.CHARGING) }) { Text("Заряд") }
                        OutlinedButton({ onCommand(st.id, StationStatus.DISCHARGING) }) { Text("Розряд") }
                        OutlinedButton({ onCommand(st.id, StationStatus.IDLE) }) { Text("Стоп") }
                    } else Hint("Станція на обслуговуванні — керування недоступне")
                }
            }
        }
    }
}

/** Кільце SoC: дуга й число анімуються від попереднього значення до нового, колір — за рівнем заряду. */
@Composable
fun SocRing(soc: Float, modifier: Modifier = Modifier) {
    val sweep by animateFloatAsState(soc / 100f * 360f, tween(900), label = "socSweep")
    val color by animateColorAsState(socColor(soc), tween(600), label = "socColor")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.minDimension * 0.12f
            val d = size.minDimension - w
            val tl = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
            drawArc(color, -90f, sweep, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        }
        AnimatedNumber(soc, "%", 15f, color = color)
    }
}

/** Стрілка тренду: нова стрілка «виїжджає» в напрямку зміни. */
@Composable
fun TrendArrow(trend: Trend) {
    AnimatedContent(
        targetState = trend,
        transitionSpec = {
            val up = targetState == Trend.UP
            (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith (slideOutVertically { if (up) -it else it } + fadeOut())
        },
        label = "trend"
    ) { t ->
        val c = when (t) {
            Trend.UP -> Color(0xFF2E7D32); Trend.DOWN -> Color(0xFFC62828); Trend.FLAT -> MaterialTheme.colorScheme.outline
        }
        Text(t.arrow, color = c, style = MaterialTheme.typography.titleLarge)
    }
}

/**
 * Лінія потоку енергії: пунктир зсувається нескінченною анімацією;
 * напрямок — заряд (вправо, до батареї) / розряд (вліво, у мережу),
 * швидкість пропорційна потужності.
 */
@Composable
fun EnergyFlowLine(st: LiveStation, modifier: Modifier = Modifier) {
    val intensity = EssLiveSim.flowIntensity(st)
    val duration = if (intensity < 0.01f) 1_000_000 else (1400 / (0.3f + intensity)).toInt()
    val phase by rememberInfiniteTransition(label = "flow").animateFloat(
        0f, 40f, infiniteRepeatable(tween(duration, easing = LinearEasing)), label = "phase"
    )
    val color = when {
        st.powerKw > 1f -> Color(0xFF2E7D32)
        st.powerKw < -1f -> Color(0xFFEF6C00)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Canvas(modifier) {
        val dir = if (st.powerKw < 0) 1f else -1f
        drawLine(
            color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height * 0.5f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 20f), if (intensity < 0.01f) 0f else phase * dir)
        )
    }
}
