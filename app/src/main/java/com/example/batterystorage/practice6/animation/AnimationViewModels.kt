package com.example.batterystorage.practice6.animation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorSource
import com.example.batterystorage.practice5.sensors.Vec3
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * ViewModel заняття №21 (рівні 1–3): реактивний потік даних акселерометра
 * й гіроскопа → StateFlow<MotionState>, який збирає Compose.
 *
 * Ланцюжок: джерело (реальні сенсори або імітація) → sample(40 мс)
 * (не частіше 25 кадрів/с — UI не перевантажується) → runningFold з
 * редуктором [MotionMath.reduce] (згладжування + історія) → stateIn.
 * Плавність руху на екрані дають уже анімаційні API Compose.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MotionViewModel(
    private val source: SensorSource,
    private val nanoTime: () -> Long = System::nanoTime,
    private val periodMs: Long = 40L
) : ViewModel() {

    /** Чи доступний реальний акселерометр (на емуляторі часто немає даних — вмикаємо імітацію). */
    val hasSensors: Boolean = source.isAvailable(SensorKind.ACCELERATION)

    private val _simulate = MutableStateFlow(!hasSensors)
    val simulate: StateFlow<Boolean> = _simulate.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _style = MutableStateFlow(VizStyle())
    val style: StateFlow<VizStyle> = _style.asStateFlow()

    /** Індекс точки історії, обраної дотиком на графіку (null — нічого не обрано). */
    private val _selected = MutableStateFlow<Int?>(null)
    val selected: StateFlow<Int?> = _selected.asStateFlow()

    private val ticks: Flow<Pair<Vec3, Vec3>> = _simulate.flatMapLatest { sim ->
        if (sim) syntheticTicks()
        else combine(source.accelerometer(), source.gyroscope().onStart { emit(Vec3()) }) { a, g -> a to g }
            .sample(periodMs)
    }

    private fun syntheticTicks(): Flow<Pair<Vec3, Vec3>> = flow {
        var t = 0.0
        // Нескінченний цикл безпечний: delay() — точка скасування, тож потік
        // зупиняється разом зі збором (вихід з екрана, перемикання режиму).
        while (true) {
            emit(SyntheticMotion.accel(t) to SyntheticMotion.gyro(t))
            delay(periodMs)
            t += periodMs / 1000.0
        }
    }

    val motion: StateFlow<MotionState> = ticks
        .filter { !_paused.value }        // пауза «заморожує» всі елементи одночасно
        .runningFold(MotionState(simulated = _simulate.value)) { s, (a, g) ->
            MotionMath.reduce(s, a, g, nanoTime(), _simulate.value)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MotionState(simulated = _simulate.value))

    fun setSimulate(on: Boolean) { _simulate.value = on }
    fun togglePause() { _paused.update { !it }; if (!_paused.value) _selected.value = null }
    fun select(index: Int?) { _selected.value = index }
    fun setPalette(i: Int) = _style.update { it.copy(paletteIndex = i) }
    fun setRange(r: Float) = _style.update { it.copy(range = r.coerceIn(2f, 30f)) }
    fun toggleSeries(axis: Char) = _style.update {
        when (axis) {
            'x' -> it.copy(showX = !it.showX)
            'y' -> it.copy(showY = !it.showY)
            'z' -> it.copy(showZ = !it.showZ)
            else -> it.copy(showGyro = !it.showGyro)
        }
    }
}

/**
 * ViewModel домашнього завдання №21: парк накопичувачів, що «живе» в
 * реальному часі. Кожні [periodMs] мс модель робить крок, і новий стан
 * потрапляє в StateFlow — Compose анімує перехід від старих значень до нових.
 */
class EssLiveViewModel(
    seed: Int = 10,
    private val periodMs: Long = 1_200L,
    autoStart: Boolean = true
) : ViewModel() {
    private val rnd = Random(seed)

    private val _state = MutableStateFlow(EssLiveSim.initial())
    val state: StateFlow<EssLiveState> = _state.asStateFlow()

    private val _selectedId = MutableStateFlow<Int?>(null)
    val selectedId: StateFlow<Int?> = _selectedId.asStateFlow()

    init {
        if (autoStart) viewModelScope.launch {
            while (isActive) {
                delay(periodMs)
                tick()
            }
        }
    }

    fun tick() = _state.update { EssLiveSim.step(it, rnd) }
    fun toggleSelected(id: Int) = _selectedId.update { if (it == id) null else id }
    fun command(id: Int, status: StationStatus) = _state.update { EssLiveSim.command(it, id, status) }
}
