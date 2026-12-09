package com.example.batterystorage.practice6.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.files.DayBucket
import com.example.batterystorage.practice6.files.EnergyRecord
import com.example.batterystorage.practice6.files.StationSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

/**
 * Графіки для PDF, намальовані безпосередньо на Canvas сторінки (векторна
 * графіка — у PDF вони лишаються чіткими при будь-якому масштабі).
 */
object PdfCharts {
    val SERIES = intArrayOf(
        Color.rgb(0, 105, 110), Color.rgb(230, 81, 0), Color.rgb(94, 53, 177), Color.rgb(46, 125, 50),
        Color.rgb(198, 40, 40), Color.rgb(2, 119, 189), Color.rgb(249, 168, 37), Color.rgb(109, 76, 65)
    )

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.FILL }
    private fun stroke(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.STROKE; strokeWidth = w; strokeJoin = Paint.Join.ROUND }
    private val axisText get() = PdfStyles.paint(7f, PdfStyles.GREY)

    /** «Гарний» крок осі: 1, 2, 5 × 10^n. */
    fun niceStep(maxValue: Double, ticks: Int = 4): Double {
        if (maxValue <= 0) return 1.0
        val raw = maxValue / ticks
        val mag = 10.0.pow(kotlin.math.floor(log10(raw)))
        val n = raw / mag
        return mag * when { n <= 1 -> 1.0; n <= 2 -> 2.0; n <= 5 -> 5.0; else -> 10.0 }
    }

    private fun yAxis(c: Canvas, plot: RectF, maxV: Double, step: Double, unit: String, minV: Double = 0.0) {
        var v = minV
        while (v <= maxV + 1e-9) {
            val yy = plot.bottom - ((v - minV) / (maxV - minV) * plot.height()).toFloat()
            c.drawLine(plot.left, yy, plot.right, yy, stroke(Color.rgb(225, 229, 229), 0.6f))
            val label = (if (step < 1) "%.1f".format(Locale.US, v) else "%.0f".format(Locale.US, v))
            c.drawText(label, plot.left - 4f - axisText.measureText(label), yy + 2.5f, axisText)
            v += step
        }
        c.drawText(unit, plot.left - 30f, plot.top - 6f, axisText)
    }

    /** Стовпчикова діаграма по днях: заряд (зелений) і розряд (помаранчевий) поруч. */
    fun dailyBars(c: Canvas, r: RectF, days: List<DayBucket>) {
        val plot = RectF(r.left + 34f, r.top + 12f, r.right - 4f, r.bottom - 26f)
        val maxRaw = (days.maxOfOrNull { maxOf(it.chargedKwh, it.dischargedKwh) } ?: 0.0) / 1000
        val step = niceStep(maxRaw.coerceAtLeast(0.1))
        val maxV = ceil(maxRaw.coerceAtLeast(0.1) / step) * step
        yAxis(c, plot, maxV, step, "МВт·год")
        if (days.isEmpty()) return
        val slot = plot.width() / days.size
        val bw = (slot * 0.36f).coerceAtMost(14f)
        val fmt = SimpleDateFormat("dd.MM", Locale("uk"))
        val every = ceil(days.size / 10.0).toInt().coerceAtLeast(1)
        days.forEachIndexed { i, d ->
            val cx = plot.left + slot * (i + 0.5f)
            fun h(v: Double) = (v / 1000 / maxV * plot.height()).toFloat()
            c.drawRect(cx - bw, plot.bottom - h(d.chargedKwh), cx, plot.bottom, fill(PdfStyles.GREEN))
            c.drawRect(cx, plot.bottom - h(d.dischargedKwh), cx + bw, plot.bottom, fill(PdfStyles.ACCENT))
            if (i % every == 0) {
                val l = fmt.format(Date(d.dayStart))
                c.drawText(l, cx - axisText.measureText(l) / 2, plot.bottom + 10f, axisText)
            }
        }
        c.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, stroke(PdfStyles.GREY, 0.8f))
        legend(c, r.left + 34f, r.bottom - 6f, listOf("заряджено" to PdfStyles.GREEN, "віддано в мережу" to PdfStyles.ACCENT))
    }

    /** Лінійний графік SoC кожної станції в часі (0…100 %). */
    fun socLines(c: Canvas, r: RectF, records: List<EnergyRecord>, stations: List<StationSummary>) {
        val plot = RectF(r.left + 34f, r.top + 12f, r.right - 4f, r.bottom - 38f)
        yAxis(c, plot, 100.0, 25.0, "SoC, %")
        if (records.size < 2) return
        val t0 = records.first().timestamp.toDouble()
        val t1 = records.last().timestamp.toDouble().coerceAtLeast(t0 + 1)
        stations.forEachIndexed { si, s ->
            val pts = records.filter { it.stationId == s.stationId }
            if (pts.size < 2) return@forEachIndexed
            val path = Path()
            pts.forEachIndexed { i, p ->
                val x = plot.left + ((p.timestamp - t0) / (t1 - t0) * plot.width()).toFloat()
                val y = plot.bottom - p.socPercent / 100f * plot.height()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            c.drawPath(path, stroke(SERIES[si % SERIES.size], 1.1f))
        }
        // Пороги 20 % (низький заряд) і 95 %
        listOf(20f to PdfStyles.ACCENT, 95f to PdfStyles.GREEN).forEach { (v, col) ->
            val yy = plot.bottom - v / 100f * plot.height()
            c.drawLine(plot.left, yy, plot.right, yy, stroke(col, 0.7f).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 3f), 0f) })
        }
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale("uk"))
        listOf(t0, (t0 + t1) / 2, t1).forEachIndexed { i, t ->
            val l = fmt.format(Date(t.toLong()))
            val x = plot.left + i * plot.width() / 2 - axisText.measureText(l) * (i / 2f)
            c.drawText(l, x, plot.bottom + 10f, axisText)
        }
        legend(c, plot.left, r.bottom - 18f, stations.mapIndexed { i, s -> s.name to SERIES[i % SERIES.size] }, maxWidth = plot.width())
    }

    /** Кільцева діаграма розподілу записів за статусами. */
    fun statusDonut(c: Canvas, r: RectF, share: Map<StationStatus, Int>) {
        val total = share.values.sum().coerceAtLeast(1)
        val d = minOf(r.height(), r.width() / 2) - 8f
        val oval = RectF(r.left + 20f, r.top + 4f, r.left + 20f + d, r.top + 4f + d)
        val colors = mapOf(
            StationStatus.CHARGING to PdfStyles.GREEN, StationStatus.DISCHARGING to PdfStyles.ACCENT,
            StationStatus.IDLE to Color.rgb(144, 164, 174), StationStatus.MAINTENANCE to Color.rgb(198, 40, 40)
        )
        var start = -90f
        share.forEach { (s, n) ->
            val sweep = n * 360f / total
            c.drawArc(oval, start, sweep, true, fill(colors.getValue(s)))
            start += sweep
        }
        c.drawCircle(oval.centerX(), oval.centerY(), d * 0.3f, fill(Color.WHITE))
        val center = "$total"
        val cp = PdfStyles.paint(12f, PdfStyles.TEXT, isBold = true)
        c.drawText(center, oval.centerX() - cp.measureText(center) / 2, oval.centerY() + 2f, cp)
        c.drawText("записів", oval.centerX() - axisText.measureText("записів") / 2, oval.centerY() + 11f, axisText)
        var ly = r.top + 18f
        val lp = PdfStyles.paint(9f)
        share.forEach { (s, n) ->
            val x = oval.right + 30f
            c.drawRect(x, ly - 8f, x + 10f, ly + 2f, fill(colors.getValue(s)))
            c.drawText("${s.label}: $n (${n * 100 / total} %)", x + 16f, ly, lp)
            ly += 16f
        }
    }

    /** Горизонтальні стовпчики: енергообмін (прийнято + віддано) по станціях. */
    fun throughputBars(c: Canvas, r: RectF, stations: List<StationSummary>) {
        if (stations.isEmpty()) return
        val labelW = 120f
        val maxV = stations.maxOf { it.chargedKwh + it.dischargedKwh }.coerceAtLeast(1.0)
        val rowH = (r.height() / stations.size).coerceAtMost(18f)
        val lp = PdfStyles.paint(7.5f)
        stations.forEachIndexed { i, s ->
            val y = r.top + i * rowH
            c.drawText(TextUtilsEllipsize.fit(s.name, lp, labelW - 6f), r.left, y + rowH * 0.65f, lp)
            val w = r.width() - labelW - 60f
            val wc = (s.chargedKwh / maxV * w).toFloat()
            val wd = (s.dischargedKwh / maxV * w).toFloat()
            c.drawRect(r.left + labelW, y + 3f, r.left + labelW + wc, y + rowH - 3f, fill(PdfStyles.GREEN))
            c.drawRect(r.left + labelW + wc, y + 3f, r.left + labelW + wc + wd, y + rowH - 3f, fill(PdfStyles.ACCENT))
            c.drawText("%.1f МВт·год".format(Locale.US, (s.chargedKwh + s.dischargedKwh) / 1000), r.left + labelW + wc + wd + 4f, y + rowH * 0.65f, axisText)
        }
    }

    private fun legend(c: Canvas, x0: Float, y: Float, items: List<Pair<String, Int>>, maxWidth: Float = 400f) {
        val lp = PdfStyles.paint(7.5f)
        var x = x0
        var yy = y
        items.forEach { (label, col) ->
            val w = 14f + lp.measureText(label) + 12f
            if (x + w > x0 + maxWidth) { x = x0; yy += 10f }
            c.drawRect(x, yy - 6f, x + 9f, yy + 1f, fill(col))
            c.drawText(label, x + 12f, yy, lp)
            x += w
        }
    }
}
