package com.example.batterystorage.practice5.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.practice5.sensors.Vec3
import com.example.batterystorage.practice5.ui.LevelScaffold
import com.example.batterystorage.practice5.ui.SectionCard
import java.util.Locale
import kotlin.math.abs

private fun f(v: Float, d: Int = 1) = "%.${d}f".format(Locale.US, v)

/** Практичне заняття №20: користувацькі компоненти Jetpack Compose. */
@Composable
fun ComponentsScreen(onBack: () -> Unit, viewModel: ComponentsViewModel = viewModel()) {
    val accel by viewModel.accel.collectAsStateWithLifecycle()
    val gyro by viewModel.gyro.collectAsStateWithLifecycle()
    val heading by viewModel.heading.collectAsStateWithLifecycle()
    val accelHistory by viewModel.accelHistory.collectAsStateWithLifecycle()
    val gyroHistory by viewModel.gyroHistory.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val plot by viewModel.plot.collectAsStateWithLifecycle()

    LevelScaffold("ПЗ №20 · Компоненти Compose", onBack) { level ->
        when (level) {
            0 -> BasicComponentContent(accel)
            1 -> MediumComponentContent(accel)
            else -> AdvancedComponentContent(
                accel, gyro, heading, accelHistory, gyroHistory, style, plot,
                viewModel::updateStyle, viewModel::setPlot
            )
        }
    }
}

@Composable
fun BasicComponentContent(accel: Vec3) {
    val (roll, pitch) = tiltAngles(accel)
    val tilt = totalTilt(accel)
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Індикатор нахилу (акселерометр)") {
            Text("Вирівнювання шафи накопичувача: кулька котиться в бік нахилу, " +
                "у зеленій зоні (≤ 3°) установка рівна.", style = MaterialTheme.typography.bodySmall)
        }
        TiltIndicator(accel, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Value("Крен", "${f(roll)}°")
            Value("Тангаж", "${f(pitch)}°")
            Value("Нахил", "${f(tilt)}°", if (tilt <= 3f) Color(0xFF2E7D32) else Color(0xFFC62828))
        }
        Text("a = (${f(accel.x, 2)}; ${f(accel.y, 2)}; ${f(accel.z, 2)}) м/с²",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun MediumComponentContent(accel: Vec3) {
    val tilt = totalTilt(accel)
    val vibration = abs(accel.magnitude - 9.81f)
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Кругові шкали з анімацією (дотик — скинути пік)", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularGauge(tilt, 0f, 30f, "Нахил", "°", Modifier.weight(1f),
                warnAt = 5f, alarmAt = 15f, decimals = 1)
            CircularGauge(accel.magnitude, 0f, 20f, "|a|", "м/с²", Modifier.weight(1f),
                warnAt = 11f, alarmAt = 14f, decimals = 2)
        }
        SectionCard("Шкала вібрації |a| − g") {
            LinearScale(vibration, 10f, alarmAt = 4f)
            Text("${f(vibration, 2)} м/с² · поріг 4,0 м/с²", style = MaterialTheme.typography.bodySmall)
        }
        Text("Нахил понад 5° — жовта зона, понад 15° — червона (ризик для стелажа з батареями).",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun AdvancedComponentContent(
    accel: Vec3,
    gyro: Vec3,
    heading: Float?,
    accelHistory: List<Vec3>,
    gyroHistory: List<Vec3>,
    style: ScopeStyle,
    plot: PlotSource,
    onStyle: ((ScopeStyle) -> ScopeStyle) -> Unit,
    onPlot: (PlotSource) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VectorScope(accel, gyro, heading, accelHistory.takeLast(40), style,
            Modifier.fillMaxWidth().padding(horizontal = 32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Value("|a|", "${f(accel.magnitude, 2)} м/с²", style.accelColor)
            Value("|ω|", "${f(gyro.magnitude, 2)} рад/с", style.gyroColor)
            Value("Азимут", heading?.let { "${it.toInt()}°" } ?: "—")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(style.showAccel, { onStyle { it.copy(showAccel = !it.showAccel) } }, { Text("Акселер.") })
            FilterChip(style.showGyro, { onStyle { it.copy(showGyro = !it.showGyro) } }, { Text("Гіроскоп") })
            FilterChip(style.showCompass, { onStyle { it.copy(showCompass = !it.showCompass) } }, { Text("Компас") })
            FilterChip(style.showTrail, { onStyle { it.copy(showTrail = !it.showTrail) } }, { Text("Слід") })
        }
        ColorPicker("Колір прискорення", style.accelColor) { c -> onStyle { it.copy(accelColor = c) } }
        ColorPicker("Колір гіроскопа", style.gyroColor) { c -> onStyle { it.copy(gyroColor = c) } }
        Text("Масштаб векторів: ${f(style.scale)}×", style = MaterialTheme.typography.labelLarge)
        Slider(style.scale, { v -> onStyle { it.copy(scale = v) } }, valueRange = 0.5f..4f)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Графік осей:", style = MaterialTheme.typography.labelLarge)
            PlotSource.entries.forEach { p -> FilterChip(plot == p, { onPlot(p) }, { Text(p.label) }) }
        }
        if (plot == PlotSource.ACCEL) AxisPlot(accelHistory, 12f) else AxisPlot(gyroHistory, 4f)
    }
}

@Composable
private fun ColorPicker(title: String, selected: Color, onPick: (Color) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        COMPONENT_PALETTE.forEach { c ->
            Box(
                Modifier.size(26.dp).background(c, CircleShape)
                    .border(if (c == selected) 3.dp else 0.dp, Color(0xFF263238), CircleShape)
                    .clickable { onPick(c) }
            )
        }
    }
}

@Composable
private fun Value(name: String, value: String, color: Color = Color.Unspecified) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, style = MaterialTheme.typography.labelSmall)
        Text(value, fontWeight = FontWeight.Bold, color = color)
    }
}
