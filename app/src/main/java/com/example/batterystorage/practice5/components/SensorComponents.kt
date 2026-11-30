package com.example.batterystorage.practice5.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.batterystorage.practice5.sensors.Vec3
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val G = 9.81f

/** Кути нахилу пристрою з вектора прискорення (градуси). */
fun tiltAngles(a: Vec3): Pair<Float, Float> {
    val roll = Math.toDegrees(atan2(-a.x.toDouble(), a.z.toDouble())).toFloat()   // вліво/вправо
    val pitch = Math.toDegrees(atan2(a.y.toDouble(), a.z.toDouble())).toFloat()   // вперед/назад
    return roll to pitch
}

/** Загальний кут відхилення від горизонталі (0° — лежить рівно). */
fun totalTilt(a: Vec3): Float {
    val horizontal = sqrt(a.x * a.x + a.y * a.y)
    return Math.toDegrees(atan2(horizontal.toDouble(), a.z.toDouble())).toFloat()
}

private fun DrawScope.label(tm: TextMeasurer, text: String, center: Offset, color: Color, size: Int = 12, bold: Boolean = false) {
    val layout = tm.measure(text, TextStyle(color = color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

// =====================================================================
// 1. Базовий: індикатор нахилу («бульбашковий рівень»)
// =====================================================================
/**
 * Кулька зміщується від центру в бік нахилу пристрою (як кулька на тарілці).
 * Зміщення = проєкція прискорення на площину екрана / g × радіус.
 * Використовується, наприклад, для вирівнювання шафи з батареями.
 *
 * @param tolerance радіус «зеленої зони» у градусах — кулька зелена, коли
 *                  пристрій нахилено менше ніж на tolerance
 */
@Composable
fun TiltIndicator(
    accel: Vec3,
    modifier: Modifier = Modifier,
    ballColor: Color = Color(0xFF1565C0),
    okColor: Color = Color(0xFF2E7D32),
    tolerance: Float = 3f
) {
    // Обмежуємо зміщення одиничним колом і анімуємо — рух кульки плавний
    val nx = (-accel.x / G).coerceIn(-1f, 1f)
    val ny = (accel.y / G).coerceIn(-1f, 1f)
    val ax by animateFloatAsState(nx, spring(stiffness = Spring.StiffnessMediumLow), label = "x")
    val ay by animateFloatAsState(ny, spring(stiffness = Spring.StiffnessMediumLow), label = "y")
    val level = totalTilt(accel) <= tolerance
    val tm = rememberTextMeasurer()

    Canvas(modifier.aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f * 0.92f
        drawCircle(Color(0xFFECEFF1), r, c)
        drawCircle(Color(0xFF90A4AE), r, c, style = Stroke(3f))
        // кільця 15°, 30°, 45° (sin кута — бо зміщення пропорційне sin нахилу)
        listOf(15f, 30f, 45f).forEach { deg ->
            val rr = r * sin(Math.toRadians(deg.toDouble())).toFloat()
            drawCircle(Color(0xFFB0BEC5), rr, c, style = Stroke(1.5f))
            label(tm, "${deg.toInt()}°", Offset(c.x + rr + 2f, c.y - 14f), Color(0xFF78909C), 10)
        }
        drawCircle(okColor.copy(alpha = 0.18f), r * sin(Math.toRadians(tolerance.toDouble())).toFloat() + 18f, c)
        drawLine(Color(0xFF90A4AE), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
        drawLine(Color(0xFF90A4AE), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
        val ball = Offset(c.x + ax * r, c.y + ay * r)
        drawCircle(Color.Black.copy(alpha = 0.15f), 22f, ball + Offset(3f, 4f))
        drawCircle(if (level) okColor else ballColor, 22f, ball)
        drawCircle(Color.White.copy(alpha = 0.5f), 7f, ball + Offset(-7f, -7f))
    }
}

// =====================================================================
// 2. Середній: кругова шкала з анімованою стрілкою та фіксацією піку
// =====================================================================
/**
 * Дугова шкала (240°) з кольоровими зонами. Стрілка рухається з пружинною
 * анімацією, червона мітка запам’ятовує максимум; дотик до шкали скидає пік.
 */
@Composable
fun CircularGauge(
    value: Float,
    min: Float,
    max: Float,
    title: String,
    unit: String,
    modifier: Modifier = Modifier,
    warnAt: Float = min + (max - min) * 0.6f,
    alarmAt: Float = min + (max - min) * 0.85f,
    needleColor: Color = Color(0xFF263238),
    decimals: Int = 1
) {
    val animated by animateFloatAsState(
        value.coerceIn(min, max),
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "gauge"
    )
    var peak by remember { mutableFloatStateOf(value) }
    if (value > peak) peak = value
    val peakAnimated by animateFloatAsState(peak.coerceIn(min, max), tween(300), label = "peak")
    val tm = rememberTextMeasurer()
    val green = Color(0xFF43A047); val yellow = Color(0xFFFBC02D); val red = Color(0xFFE53935)

    Canvas(
        modifier
            .aspectRatio(1.15f)
            .pointerInput(Unit) { detectTapGestures { peak = value } } // інтерактивність: скидання піку
    ) {
        val stroke = size.minDimension * 0.09f
        val r = min(size.width, size.height * 1.15f) / 2f - stroke
        val c = Offset(size.width / 2f, r + stroke)
        val start = 150f
        val sweep = 240f
        fun angleOf(v: Float) = start + (v - min) / (max - min) * sweep
        val arcTopLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(2 * r, 2 * r)
        // кольорові зони
        listOf(min to warnAt to green, warnAt to alarmAt to yellow, alarmAt to max to red).forEach { (range, col) ->
            val (a, b) = range
            drawArc(col, angleOf(a), angleOf(b) - angleOf(a), false, arcTopLeft, arcSize, style = Stroke(stroke))
        }
        // поділки
        for (i in 0..10) {
            val ang = Math.toRadians((start + sweep * i / 10f).toDouble())
            val o = Offset(c.x + (r - stroke) * cos(ang).toFloat(), c.y + (r - stroke) * sin(ang).toFloat())
            val inner = Offset(c.x + (r - stroke * 1.6f) * cos(ang).toFloat(), c.y + (r - stroke * 1.6f) * sin(ang).toFloat())
            drawLine(Color(0xFF546E7A), inner, o, if (i % 5 == 0) 4f else 2f)
        }
        // мітка піку
        val pa = Math.toRadians(angleOf(peakAnimated).toDouble())
        drawCircle(red, stroke * 0.32f, Offset(c.x + r * cos(pa).toFloat(), c.y + r * sin(pa).toFloat()))
        // стрілка
        rotate(angleOf(animated), c) {
            drawLine(needleColor, c, Offset(c.x + r * 0.85f, c.y), 8f, StrokeCap.Round)
        }
        drawCircle(needleColor, stroke * 0.45f, c)
        val fmt = "%.${decimals}f"
        label(tm, fmt.format(Locale.US, value) + " " + unit, Offset(c.x, c.y + r * 0.45f), Color(0xFF263238), 20, true)
        label(tm, title, Offset(c.x, c.y + r * 0.72f), Color(0xFF546E7A), 12)
        label(tm, "пік ${fmt.format(Locale.US, peak)}", Offset(c.x, c.y + r * 0.22f), red, 11)
        label(tm, fmt.format(Locale.US, min), Offset(c.x - r * 0.62f, c.y + r * 0.78f), Color.Gray, 10)
        label(tm, fmt.format(Locale.US, max), Offset(c.x + r * 0.62f, c.y + r * 0.78f), Color.Gray, 10)
    }
}

/** Лінійна шкала з анімованим заповненням (вібрація). */
@Composable
fun LinearScale(
    value: Float, max: Float, modifier: Modifier = Modifier,
    color: Color = Color(0xFF1565C0), alarmAt: Float = max * 0.7f
) {
    val fraction by animateFloatAsState((value / max).coerceIn(0f, 1f), tween(250), label = "scale")
    Canvas(modifier.fillMaxWidth().height(26.dp)) {
        val h = size.height
        drawRoundRect(Color(0xFFECEFF1), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
        drawRoundRect(if (value >= alarmAt) Color(0xFFE53935) else color,
            size = Size(size.width * fraction, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
        val ax = size.width * (alarmAt / max)
        drawLine(Color(0xFFC62828), Offset(ax, 0f), Offset(ax, h), 3f)
    }
}

// =====================================================================
// 3. Просунутий: векторний «осцилоскоп» — компас + вектори двох сенсорів
// =====================================================================
/**
 * Показує одночасно:
 *  • компасну розу, повернуту за азимутом (магнітометр + акселерометр);
 *  • вектор прискорення (проєкція X/Y акселерометра) зі слідом історії;
 *  • вектор кутової швидкості (X/Y гіроскопа) та дугу обертання навколо Z.
 * Кольори, масштаб і видимість шарів задаються параметром [style].
 */
@Composable
fun VectorScope(
    accel: Vec3,
    gyro: Vec3,
    heading: Float?,
    trail: List<Vec3>,
    style: ScopeStyle,
    modifier: Modifier = Modifier
) {
    val aX by animateFloatAsState(-accel.x, tween(120), label = "ax")
    val aY by animateFloatAsState(accel.y, tween(120), label = "ay")
    val gX by animateFloatAsState(gyro.y, tween(120), label = "gx")   // обертання навколо Y → рух по X
    val gY by animateFloatAsState(gyro.x, tween(120), label = "gy")
    val gZ by animateFloatAsState(gyro.z, tween(120), label = "gz")
    val head by animateFloatAsState(heading ?: 0f, tween(300), label = "head")
    val tm = rememberTextMeasurer()

    Canvas(modifier.aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f * 0.9f
        // одиниця вектора на екрані: g (9,81 м/с²) ↔ радіус при масштабі 1×
        val accelUnit = r / G * style.scale
        val gyroUnit = r / 4f * style.scale  // 4 рад/с ↔ радіус

        drawCircle(Color(0xFFF5F7F8), r, c)
        for (i in 1..4) drawCircle(Color(0xFFCFD8DC), r * i / 4f, c, style = Stroke(1.5f))

        if (style.showCompass) {
            rotate(-head, c) {
                listOf("Пн" to 0f, "Сх" to 90f, "Пд" to 180f, "Зх" to 270f).forEach { (t, deg) ->
                    val a = Math.toRadians((deg - 90).toDouble())
                    val p = Offset(c.x + (r - 22f) * cos(a).toFloat(), c.y + (r - 22f) * sin(a).toFloat())
                    label(tm, t, p, if (t == "Пн") Color(0xFFC62828) else Color(0xFF546E7A), 13, t == "Пн")
                }
                for (d in 0 until 360 step 30) {
                    val a = Math.toRadians((d - 90).toDouble())
                    drawLine(Color(0xFF90A4AE),
                        Offset(c.x + (r - 6f) * cos(a).toFloat(), c.y + (r - 6f) * sin(a).toFloat()),
                        Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()), 2f)
                }
            }
        }
        drawLine(Color(0xFFB0BEC5), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
        drawLine(Color(0xFFB0BEC5), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)

        if (style.showAccel && style.showTrail && trail.size > 1) {
            val path = Path()
            trail.forEachIndexed { i, v ->
                val p = clampToCircle(Offset(c.x - v.x * accelUnit, c.y + v.y * accelUnit), c, r)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, style.accelColor.copy(alpha = 0.35f), style = Stroke(3f))
        }
        if (style.showAccel) arrow(c, clampToCircle(Offset(c.x + aX * accelUnit, c.y + aY * accelUnit), c, r), style.accelColor)
        if (style.showGyro) {
            arrow(c, clampToCircle(Offset(c.x + gX * gyroUnit, c.y + gY * gyroUnit), c, r), style.gyroColor)
            // обертання навколо осі Z — дуга, довжина пропорційна швидкості
            val sweep = (gZ / 4f * 180f * style.scale).coerceIn(-300f, 300f)
            drawArc(style.gyroColor.copy(alpha = 0.7f), -90f, -sweep, false,
                Offset(c.x - r * 0.3f, c.y - r * 0.3f), Size(r * 0.6f, r * 0.6f), style = Stroke(6f, cap = StrokeCap.Round))
        }
        drawCircle(Color(0xFF37474F), 6f, c)
        heading?.let { label(tm, "${it.toInt()}°", Offset(c.x, c.y - r * 0.12f - 4f), Color(0xFF37474F), 11) }
    }
}

private fun clampToCircle(p: Offset, c: Offset, r: Float): Offset {
    val d = p - c
    val len = d.getDistance()
    return if (len <= r) p else c + d * (r / len)
}

private fun DrawScope.arrow(from: Offset, to: Offset, color: Color) {
    drawLine(color, from, to, 7f, StrokeCap.Round)
    val d = to - from
    val len = d.getDistance()
    if (len < 12f) return
    val ux = d.x / len; val uy = d.y / len
    val head = 22f
    val left = Offset(to.x - head * (ux * 0.87f - uy * 0.5f), to.y - head * (uy * 0.87f + ux * 0.5f))
    val right = Offset(to.x - head * (ux * 0.87f + uy * 0.5f), to.y - head * (uy * 0.87f - ux * 0.5f))
    drawPath(Path().apply { moveTo(to.x, to.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close() }, color)
}

/** Графік трьох осей вектора (X, Y, Z) за останні вимірювання. */
@Composable
fun AxisPlot(history: List<Vec3>, range: Float, modifier: Modifier = Modifier) {
    val colors = listOf(Color(0xFFC62828), Color(0xFF2E7D32), Color(0xFF1565C0))
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(130.dp)) {
        drawRect(Color(0xFFF5F7F8))
        val mid = size.height / 2
        drawLine(Color(0xFFB0BEC5), Offset(0f, mid), Offset(size.width, mid), 1f)
        if (history.size < 2) return@Canvas
        val dx = size.width / (history.size - 1)
        listOf<(Vec3) -> Float>({ it.x }, { it.y }, { it.z }).forEachIndexed { axis, sel ->
            val path = Path()
            history.forEachIndexed { i, v ->
                val y = mid - (sel(v) / range).coerceIn(-1f, 1f) * mid * 0.95f
                if (i == 0) path.moveTo(0f, y) else path.lineTo(i * dx, y)
            }
            drawPath(path, colors[axis], style = Stroke(3f))
        }
        listOf("X", "Y", "Z").forEachIndexed { i, t ->
            label(tm, t, Offset(16f + i * 28f, 14f), colors[i], 12, true)
        }
        label(tm, "±${range.toInt()}", Offset(size.width - 24f, 14f), Color.Gray, 10)
    }
}
