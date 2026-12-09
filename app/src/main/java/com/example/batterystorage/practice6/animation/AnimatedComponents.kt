package com.example.batterystorage.practice6.animation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.batterystorage.practice5.sensors.Vec3
import kotlin.math.abs
import kotlin.math.min

/** Кольори рівнів нахилу: зелений → жовтий → помаранчевий → червоний. */
fun levelColor(level: TiltLevel): Color = when (level) {
    TiltLevel.FLAT -> Color(0xFF2E7D32)
    TiltLevel.SLIGHT -> Color(0xFF9E9D24)
    TiltLevel.STRONG -> Color(0xFFEF6C00)
    TiltLevel.EXTREME -> Color(0xFFC62828)
}

/** Колір рівня заряду SoC: червоний < 20 %, бурштиновий < 50 %, зелений — вище. */
fun socColor(soc: Float): Color = when {
    soc < 20f -> Color(0xFFC62828)
    soc < 50f -> Color(0xFFF9A825)
    else -> Color(0xFF2E7D32)
}

/** Набори кольорів для осей X/Y/Z і гіроскопа, які користувач перемикає на просунутому рівні. */
val MOTION_PALETTES: List<Pair<String, List<Color>>> = listOf(
    "Класична" to listOf(Color(0xFFC62828), Color(0xFF2E7D32), Color(0xFF1565C0), Color(0xFF6A1B9A)),
    "Енергетика" to listOf(Color(0xFF00897B), Color(0xFFF9A825), Color(0xFF5E35B1), Color(0xFFD81B60)),
    "Контраст" to listOf(Color(0xFF000000), Color(0xFFE65100), Color(0xFF0277BD), Color(0xFF7CB342))
)

/**
 * БАЗОВИЙ РІВЕНЬ. «Пухирцевий рівень»: кулька зміщується відповідно до нахилу.
 *
 * animateOffsetAsState з пружиною (spring) інтерполює позицію між старим і
 * новим значенням — навіть якщо сенсор оновлюється стрибками, кулька
 * рухається плавно й трохи «пружинить», як справжня бульбашка.
 * Колір змінюється через animateColorAsState.
 */
@Composable
fun BubbleLevel(tilt: TiltState, modifier: Modifier = Modifier) {
    val target = Offset(tilt.nx, tilt.ny)
    val pos by animateOffsetAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "bubble"
    )
    val color by animateColorAsState(levelColor(tilt.level), tween(400), label = "bubbleColor")
    val ring = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val c = center
        val r = min(size.width, size.height) / 2f
        // Концентричні кола: 5°, 15°, 35° — межі рівнів
        listOf(0.25f, 0.55f, 0.85f).forEach { drawCircle(ring.copy(alpha = 0.5f), r * it, c, style = Stroke(2f)) }
        drawLine(ring.copy(alpha = 0.4f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
        drawLine(ring.copy(alpha = 0.4f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
        val bubbleR = r * 0.16f
        val p = Offset(c.x + pos.x * (r - bubbleR), c.y + pos.y * (r - bubbleR))
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color), p, bubbleR), bubbleR, p)
        drawCircle(Color.White.copy(alpha = 0.6f), bubbleR * 0.3f, Offset(p.x - bubbleR * 0.35f, p.y - bubbleR * 0.35f))
    }
}

/**
 * СЕРЕДНІЙ РІВЕНЬ. Дугова шкала кута нахилу (0…90°) на Canvas.
 * - кут дуги — animateFloatAsState(tween) з плавним уповільненням;
 * - колір — animateColorAsState, узгоджений з рівнем нахилу;
 * - при сильному нахилі вмикається нескінченна «пульсація» товщини дуги
 *   (rememberInfiniteTransition), що привертає увагу до стану.
 */
@Composable
fun TiltArcGauge(tilt: TiltState, modifier: Modifier = Modifier, maxDeg: Float = 90f) {
    val sweep by animateFloatAsState(
        (tilt.totalDeg / maxDeg).coerceIn(0f, 1f) * 240f, tween(300, easing = FastOutSlowInEasing), label = "sweep"
    )
    val color by animateColorAsState(levelColor(tilt.level), tween(500), label = "gaugeColor")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 1.35f, infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse), label = "pulseW"
    )
    val alarm = tilt.level >= TiltLevel.STRONG
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.minDimension * 0.09f
            val stroke = Stroke(if (alarm) w * pulse else w, cap = StrokeCap.Round)
            val d = size.minDimension - w * 2
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            drawArc(track, 150f, 240f, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
            drawArc(color, 150f, sweep, false, tl, Size(d, d), style = stroke)
            // Риски шкали кожні 15°
            for (i in 0..6) {
                val a = Math.toRadians((150 + 240.0 * i / 6)).toFloat()
                val r1 = d / 2 + w * 0.9f
                val r2 = r1 + w * 0.5f
                drawLine(onSurface.copy(alpha = 0.5f),
                    Offset(center.x + r1 * kotlin.math.cos(a), center.y + r1 * kotlin.math.sin(a)),
                    Offset(center.x + r2 * kotlin.math.cos(a), center.y + r2 * kotlin.math.sin(a)), 2f)
            }
        }
        AnimatedNumber(tilt.totalDeg, "°", 28f)
    }
}

/**
 * Число, що плавно «докручується» до нового значення (animateFloatAsState),
 * а не перестрибує — основний прийом «переходу між старим і новим значенням».
 */
@Composable
fun AnimatedNumber(value: Float, suffix: String, sizeSp: Float = 22f, digits: Int = 0, color: Color = MaterialTheme.colorScheme.onSurface) {
    val v by animateFloatAsState(value, tween(450), label = "num")
    Text(
        text = (if (digits == 0) v.toInt().toString() else String.format(java.util.Locale.US, "%.${digits}f", v)) + suffix,
        fontSize = sizeSp.sp,
        fontWeight = FontWeight.Bold, color = color
    )
}

/**
 * СЕРЕДНІЙ РІВЕНЬ. Кругова діаграма часток |x|, |y|, |z| прискорення.
 * Кожен сектор анімується окремим animateFloatAsState — коли телефон
 * нахиляють, сектори плавно «перетікають» один в одного.
 */
@Composable
fun AxisDonut(accel: Vec3, colors: List<Color>, modifier: Modifier = Modifier) {
    val sum = (abs(accel.x) + abs(accel.y) + abs(accel.z)).coerceAtLeast(1e-3f)
    val fx by animateFloatAsState(abs(accel.x) / sum, tween(350), label = "fx")
    val fy by animateFloatAsState(abs(accel.y) / sum, tween(350), label = "fy")
    val fz by animateFloatAsState(abs(accel.z) / sum, tween(350), label = "fz")
    Canvas(modifier) {
        val w = size.minDimension * 0.2f
        val d = size.minDimension - w
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        var start = -90f
        listOf(fx, fy, fz).forEachIndexed { i, f ->
            val sweep = f * 360f
            drawArc(colors[i], start, (sweep - 1.5f).coerceAtLeast(0f), false, tl, Size(d, d), style = Stroke(w))
            start += sweep
        }
    }
}

/**
 * Бейдж стану на основі updateTransition: ОДИН перехід керує кількома
 * властивостями одночасно (фон, масштаб), тож вони завжди узгоджені.
 * Текст змінюється через AnimatedContent (виїзд зверху/знизу).
 */
@Composable
fun LevelBadge(level: TiltLevel, modifier: Modifier = Modifier) {
    val transition = updateTransition(level, label = "levelBadge")
    val bg by transition.animateColor(transitionSpec = { tween(400) }, label = "bg") { levelColor(it) }
    val scale by transition.animateFloat(
        transitionSpec = { spring(dampingRatio = Spring.DampingRatioMediumBouncy) }, label = "scale"
    ) { if (it >= TiltLevel.STRONG) 1.12f else 1f }
    Box(
        modifier.scale(scale).clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        AnimatedContent(
            targetState = level,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith
                    (slideOutVertically { if (up) -it else it } + fadeOut())
            },
            label = "levelText"
        ) { Text(it.label, color = Color.White, fontWeight = FontWeight.SemiBold) }
    }
}

/**
 * ПРОСУНУТИЙ РІВЕНЬ. «Компас» двох сенсорів:
 * - циферблат обертається на кут yaw, проінтегрований з гіроскопа (Animatable
 *   з найкоротшим шляхом через 0°/360°);
 * - стрілка-вектор показує проекцію прискорення на площину XY у масштабі [range];
 * - [ghost] — вектор з обраної на графіку точки історії (синхронізація елементів).
 */
@Composable
fun VectorCompass(
    accel: Vec3, yawDeg: Float, range: Float, colors: List<Color>,
    modifier: Modifier = Modifier, ghost: Vec3? = null
) {
    val dial = remember { Animatable(yawDeg) }
    LaunchedEffect(yawDeg) {
        // Animatable дозволяє анімувати до цілі відносно ПОТОЧНОГО значення
        dial.animateTo(dial.value + MotionMath.shortestDelta(dial.value, yawDeg), spring(stiffness = Spring.StiffnessMediumLow))
    }
    val vx by animateFloatAsState(accel.x, spring(stiffness = Spring.StiffnessMedium), label = "vx")
    val vy by animateFloatAsState(accel.y, spring(stiffness = Spring.StiffnessMedium), label = "vy")
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.92f
        drawCircle(outline.copy(alpha = 0.15f), r, center)
        drawCircle(outline, r, center, style = Stroke(3f))
        rotate(-dial.value, center) {
            for (i in 0 until 36) {
                val major = i % 9 == 0
                val a = Math.toRadians(i * 10.0 - 90).toFloat()
                val r1 = r * if (major) 0.82f else 0.9f
                drawLine(if (major) colors[3] else outline,
                    Offset(center.x + r1 * kotlin.math.cos(a), center.y + r1 * kotlin.math.sin(a)),
                    Offset(center.x + r * kotlin.math.cos(a), center.y + r * kotlin.math.sin(a)),
                    if (major) 5f else 2f)
            }
            // Мітка «0°» на циферблаті
            drawCircle(colors[3], r * 0.05f, Offset(center.x, center.y - r * 0.72f))
        }
        fun arrow(x: Float, y: Float, color: Color, width: Float, dashed: Boolean = false) {
            val k = r * 0.8f / range
            val end = Offset(center.x - x * k, center.y + y * k)
            drawLine(color, center, end, width, cap = StrokeCap.Round,
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null)
            drawCircle(color, width * 1.4f, end)
        }
        ghost?.let { arrow(it.x, it.y, onSurface.copy(alpha = 0.45f), 6f, dashed = true) }
        arrow(vx, vy, colors[0], 9f)
        drawCircle(onSurface, 7f, center)
    }
}

/**
 * ПРОСУНУТИЙ РІВЕНЬ. Багатосерійний графік у реальному часі (Canvas).
 * Перетягування пальцем обирає точку історії — її значення показуються
 * у підписі й на компасі (синхронізація між анімованими елементами).
 */
@Composable
fun MotionChart(
    history: List<MotionSample>, style: VizStyle, colors: List<Color>,
    selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier = Modifier
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    // Масштаб осі теж анімується — при зміні слайдера графік плавно «розтягується»
    val range by animateFloatAsState(style.range, tween(400), label = "range")
    val n = history.size
    Canvas(
        modifier
            .pointerInput(n) {
                detectTapGestures(onTap = { o -> if (n > 1) onSelect(((o.x / size.width) * (n - 1)).toInt().coerceIn(0, n - 1)) },
                    onDoubleTap = { onSelect(null) })
            }
            .pointerInput(n) {
                detectDragGestures { change, _ ->
                    if (n > 1) onSelect(((change.position.x / size.width) * (n - 1)).toInt().coerceIn(0, n - 1))
                }
            }
    ) {
        for (i in -2..2) {
            val y = size.height / 2 - i * size.height / 4
            drawLine(grid, Offset(0f, y), Offset(size.width, y), if (i == 0) 2f else 1f)
        }
        if (n < 2) return@Canvas
        val dx = size.width / (n - 1)
        fun yOf(v: Float) = size.height / 2 - (v / range).coerceIn(-1f, 1f) * size.height / 2
        fun series(color: Color, pick: (MotionSample) -> Float, dashed: Boolean = false) = drawSeries(
            history.mapIndexed { i, s -> Offset(i * dx, yOf(pick(s))) }, color, dashed
        )
        if (style.showX) series(colors[0], { it.accel.x })
        if (style.showY) series(colors[1], { it.accel.y })
        if (style.showZ) series(colors[2], { it.accel.z })
        // Гіроскоп (рад/с) множимо на 4, щоб бачити його на тій самій шкалі
        if (style.showGyro) series(colors[3], { it.gyro.magnitude * 4f }, dashed = true)
        selected?.takeIf { it < n }?.let { i ->
            drawLine(onSurface.copy(alpha = 0.7f), Offset(i * dx, 0f), Offset(i * dx, size.height), 2f)
        }
    }
}

private fun DrawScope.drawSeries(points: List<Offset>, color: Color, dashed: Boolean) {
    val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    drawPath(path, color, style = Stroke(4f, cap = StrokeCap.Round,
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
}
