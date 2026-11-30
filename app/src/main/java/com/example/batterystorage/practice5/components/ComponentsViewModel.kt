package com.example.batterystorage.practice5.components

import android.app.Application
import android.hardware.SensorManager
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice5.sensors.SensorHub
import com.example.batterystorage.practice5.sensors.Vec3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Палітра, з якої користувач обирає кольори компонентів. */
val COMPONENT_PALETTE = listOf(
    Color(0xFF1565C0), Color(0xFFC62828), Color(0xFF2E7D32),
    Color(0xFFEF6C00), Color(0xFF6A1B9A), Color(0xFF00838F)
)

/** Налаштування відображення компонента VectorScope (просунутий рівень). */
data class ScopeStyle(
    val accelColor: Color = COMPONENT_PALETTE[0],
    val gyroColor: Color = COMPONENT_PALETTE[1],
    val scale: Float = 1f,              // масштаб векторів
    val showAccel: Boolean = true,
    val showGyro: Boolean = true,
    val showCompass: Boolean = true,
    val showTrail: Boolean = true
)

enum class PlotSource(val label: String) { ACCEL("Акселерометр"), GYRO("Гіроскоп") }

/**
 * ViewModel практичного заняття №20. Потоки сенсорів перетворюються на
 * StateFlow, на які підписуються кастомні Compose-компоненти.
 */
class ComponentsViewModel(app: Application) : AndroidViewModel(app) {

    private val source = SensorHub.source(app)

    // shareIn: один слухач акселерометра на всіх підписників (компоненти, компас, історія)
    private val accelShared = source.accelerometer()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), replay = 1)
    private val gyroShared = source.gyroscope()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), replay = 1)

    val accel: StateFlow<Vec3> =
        accelShared.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), Vec3(0f, 0f, SensorManager.GRAVITY_EARTH))
    val gyro: StateFlow<Vec3> =
        gyroShared.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), Vec3())

    /** Азимут (градуси від півночі) з акселерометра + магнітометра. */
    val heading: StateFlow<Float?> = combine(accelShared, source.magnetometer()) { a, m ->
        val r = FloatArray(9)
        val ok = SensorManager.getRotationMatrix(r, null, floatArrayOf(a.x, a.y, a.z), floatArrayOf(m.x, m.y, m.z))
        if (!ok) null else {
            val o = FloatArray(3)
            SensorManager.getOrientation(r, o)
            ((Math.toDegrees(o[0].toDouble()).toFloat()) + 360f) % 360f
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), null)

    /** Останні 80 значень для сліду та графіка осей. */
    val accelHistory: StateFlow<List<Vec3>> = accelShared
        .runningFold(emptyList<Vec3>()) { acc, v -> (acc + v).takeLast(80) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())
    val gyroHistory: StateFlow<List<Vec3>> = gyroShared
        .runningFold(emptyList<Vec3>()) { acc, v -> (acc + v).takeLast(80) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())

    private val _style = MutableStateFlow(ScopeStyle())
    val style: StateFlow<ScopeStyle> = _style.asStateFlow()
    fun updateStyle(transform: (ScopeStyle) -> ScopeStyle) = _style.update(transform)

    private val _plot = MutableStateFlow(PlotSource.ACCEL)
    val plot: StateFlow<PlotSource> = _plot.asStateFlow()
    fun setPlot(p: PlotSource) { _plot.value = p }
}
