package com.example.batterystorage.practice6.animation

import com.example.batterystorage.practice5.sensors.Vec3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Ступінь нахилу пристрою: визначає колір і «настрій» анімованих індикаторів. */
enum class TiltLevel(val label: String) {
    FLAT("Рівно"),
    SLIGHT("Легкий нахил"),
    STRONG("Сильний нахил"),
    EXTREME("Критичний нахил")
}

/**
 * Нахил пристрою, обчислений з вектора прискорення (гравітації).
 * [nx], [ny] — нормоване зміщення «бульбашки» рівня в межах −1…1.
 */
data class TiltState(
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val totalDeg: Float = 0f,
    val nx: Float = 0f,
    val ny: Float = 0f
) {
    val level: TiltLevel get() = MotionMath.level(totalDeg)
}

/** Одна точка історії для графіка: прискорення та кутова швидкість у момент [tSec]. */
data class MotionSample(val tSec: Float, val accel: Vec3, val gyro: Vec3)

/**
 * Повний стан руху, який ViewModel публікує через StateFlow.
 * Усі анімовані елементи екрана читають ОДИН цей стан — тому вони
 * синхронізовані між собою.
 */
data class MotionState(
    val accel: Vec3 = Vec3(0f, 0f, MotionMath.G),
    val gyro: Vec3 = Vec3(),
    val tilt: TiltState = TiltState(),
    /** Кут повороту навколо осі Z, проінтегрований з гіроскопа, градуси 0…360. */
    val yawDeg: Float = 0f,
    val history: List<MotionSample> = emptyList(),
    val elapsedSec: Float = 0f,
    val lastNanos: Long = 0L,
    val simulated: Boolean = false,
    val samples: Int = 0
)

/** Налаштування відображення просунутого рівня (колір, масштаб, видимі серії). */
data class VizStyle(
    val paletteIndex: Int = 0,
    /** Межа осі графіка та компаса, м/с². */
    val range: Float = 12f,
    val showX: Boolean = true,
    val showY: Boolean = true,
    val showZ: Boolean = true,
    val showGyro: Boolean = true
)

/** Чисті функції обробки даних сенсорів — без Android, тому легко тестуються. */
object MotionMath {
    const val G = 9.81f
    const val HISTORY = 120

    /**
     * Фільтр низьких частот (експоненційне згладжування):
     * out = prev + α·(next − prev). Менше α — плавніше, але з більшою затримкою.
     */
    fun lowPass(prev: Vec3, next: Vec3, alpha: Float): Vec3 {
        val a = alpha.coerceIn(0f, 1f)
        return Vec3(prev.x + a * (next.x - prev.x), prev.y + a * (next.y - prev.y), prev.z + a * (next.z - prev.z))
    }

    /**
     * Кути нахилу з вектора гравітації:
     * roll — вліво/вправо, pitch — вперед/назад, total — відхилення від вертикалі.
     */
    fun tilt(a: Vec3): TiltState {
        val norm = a.magnitude
        if (norm < 1e-3f) return TiltState()
        val roll = Math.toDegrees(atan2(-a.x.toDouble(), a.z.toDouble())).toFloat()
        val pitch = Math.toDegrees(atan2(a.y.toDouble(), a.z.toDouble())).toFloat()
        val horizontal = sqrt(a.x * a.x + a.y * a.y)
        val total = Math.toDegrees(atan2(horizontal.toDouble(), a.z.toDouble())).toFloat()
        // Зміщення бульбашки пропорційне проекції g на площину екрана; 1 відповідає ~45°.
        val k = 1f / (norm * sin(PI / 4).toFloat())
        return TiltState(
            rollDeg = roll, pitchDeg = pitch, totalDeg = total,
            nx = (-a.x * k).coerceIn(-1f, 1f),
            ny = (a.y * k).coerceIn(-1f, 1f)
        )
    }

    fun level(totalDeg: Float): TiltLevel = when {
        totalDeg < 3f -> TiltLevel.FLAT
        totalDeg < 15f -> TiltLevel.SLIGHT
        totalDeg < 35f -> TiltLevel.STRONG
        else -> TiltLevel.EXTREME
    }

    /** Нормування кута до діапазону [0, 360). */
    fun wrap360(deg: Float): Float {
        val r = deg % 360f
        return if (r < 0f) r + 360f else r
    }

    /**
     * Найкоротша різниця кутів (−180…180]. Потрібна, щоб стрілка компаса
     * поверталася з 350° до 10° на +20°, а не на −340°.
     */
    fun shortestDelta(from: Float, to: Float): Float {
        var d = wrap360(to) - wrap360(from)
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /**
     * Редуктор стану: згладжує нові показники, інтегрує гіроскоп у кут
     * повороту та додає точку в обмежену історію.
     */
    fun reduce(
        s: MotionState, accelRaw: Vec3, gyroRaw: Vec3, nowNanos: Long,
        simulated: Boolean, alpha: Float = 0.25f, maxHistory: Int = HISTORY
    ): MotionState {
        val dt = if (s.lastNanos == 0L) 0f else ((nowNanos - s.lastNanos) / 1e9f).coerceIn(0f, 0.5f)
        val accel = if (s.samples == 0) accelRaw else lowPass(s.accel, accelRaw, alpha)
        val gyro = if (s.samples == 0) gyroRaw else lowPass(s.gyro, gyroRaw, 0.5f)
        val yaw = wrap360(s.yawDeg + Math.toDegrees(gyro.z.toDouble()).toFloat() * dt)
        val t = s.elapsedSec + dt
        val history = (s.history + MotionSample(t, accel, gyro)).takeLast(maxHistory)
        return s.copy(
            accel = accel, gyro = gyro, tilt = tilt(accel), yawDeg = yaw, history = history,
            elapsedSec = t, lastNanos = nowNanos, simulated = simulated, samples = s.samples + 1
        )
    }
}

/**
 * Імітація руху для емулятора або пристрою без сенсорів: телефон плавно
 * «гойдається» (фігура Ліссажу), а гіроскоп показує похідну кута.
 */
object SyntheticMotion {
    fun accel(t: Double): Vec3 {
        val roll = 25.0 * sin(t * 0.9)                     // градуси
        val pitch = 18.0 * sin(t * 0.6 + 1.0)
        val r = Math.toRadians(roll)
        val p = Math.toRadians(pitch)
        val g = MotionMath.G.toDouble()
        return Vec3(
            (-g * sin(r) * cos(p)).toFloat(),
            (g * sin(p)).toFloat(),
            (g * cos(r) * cos(p)).toFloat()
        )
    }

    fun gyro(t: Double): Vec3 = Vec3(
        (0.4 * cos(t * 0.6 + 1.0)).toFloat(),
        (0.5 * cos(t * 0.9)).toFloat(),
        (0.8 * sin(t * 0.35)).toFloat()            // рад/с — повільне обертання навколо Z
    )
}
