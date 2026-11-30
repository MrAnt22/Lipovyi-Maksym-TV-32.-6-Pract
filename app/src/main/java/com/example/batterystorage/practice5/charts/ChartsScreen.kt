package com.example.batterystorage.practice5.charts

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AColor
import android.widget.TextView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterystorage.R
import com.example.batterystorage.practice5.ui.LevelScaffold
import com.example.batterystorage.practice5.ui.SectionCard
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.MarkerView
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.CombinedData
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.utils.MPPointF
import java.util.Locale

private val BLUE = AColor.parseColor("#1565C0")
private val ORANGE = AColor.parseColor("#EF6C00")
private val GREEN = AColor.parseColor("#2E7D32")
private val RED = AColor.parseColor("#C62828")
private val BAR_BLUE = AColor.parseColor("#90CAF9")

private fun f1(v: Float) = "%.1f".format(Locale.US, v)

/** Практичне заняття №19: графіки та діаграми енергоспоживання (MPAndroidChart). */
@Composable
fun ChartsScreen(onBack: () -> Unit, viewModel: ChartsViewModel = viewModel()) {
    val live by viewModel.live.collectAsStateWithLifecycle()
    val running by viewModel.liveRunning.collectAsStateWithLifecycle()
    val grouping by viewModel.grouping.collectAsStateWithLifecycle()
    val bars by viewModel.bars.collectAsStateWithLifecycle()
    val selected by viewModel.selectedBar.collectAsStateWithLifecycle()
    val combined by viewModel.combined.collectAsStateWithLifecycle()

    LevelScaffold("ПЗ №19 · Графіки енергоспоживання", onBack) { level ->
        when (level) {
            0 -> BasicChartContent(live, running, viewModel::toggleLive)
            1 -> MediumChartContent(bars, grouping, selected, viewModel::setGrouping, viewModel::selectBar)
            else -> AdvancedChartContent(
                combined, viewModel::setInterval, viewModel::toggleBars, viewModel::toggleLine,
                viewModel::toggleAverage, viewModel::zoomIn, viewModel::zoomOut, viewModel::resetZoom
            )
        }
    }
}

/** Підказка при дотику до точки або стовпчика (MarkerView з layout-файлу). */
@SuppressLint("ViewConstructor")
class ChartMarker(context: Context, private val text: (Entry) -> String) :
    MarkerView(context, R.layout.p5_chart_marker) {
    private val label: TextView = findViewById(R.id.markerText)

    override fun refreshContent(e: Entry, highlight: Highlight?) {
        label.text = text(e)
        super.refreshContent(e, highlight)
    }

    // Підказка розташовується над вибраною точкою, по центру
    override fun getOffset(): MPPointF = MPPointF(-(width / 2f), -height.toFloat() - 12f)
}

// =====================================================================
// Базовий: простий лінійний графік зміни потужності в часі
// =====================================================================
@Composable
fun BasicChartContent(points: List<EnergyPoint>, running: Boolean, onToggle: () -> Unit) {
    val last = points.lastOrNull()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionCard("Потужність навантаження накопичувача") {
            Text(last?.let { "${f1(it.value)} кВт" } ?: "—", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text("Нова точка кожні 2 с, на графіку — останні 30 вимірювань",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = onToggle) { Text(if (running) "Зупинити оновлення" else "Запустити оновлення") }
        }
        Text("Y: потужність, кВт", style = MaterialTheme.typography.labelSmall)
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(300.dp),
            factory = { ctx ->
                LineChart(ctx).apply {
                    description.isEnabled = false
                    axisRight.isEnabled = false
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.granularity = 1f
                    xAxis.setLabelCount(5, false)
                    legend.isEnabled = true
                    setPinchZoom(true)
                    setNoDataText("Немає даних")
                }
            },
            // update викликається при кожній зміні points → графік перемальовується
            update = { chart ->
                val entries = points.mapIndexed { i, p -> Entry(i.toFloat(), p.value) }
                val set = LineDataSet(entries, "Потужність, кВт").apply {
                    color = BLUE; lineWidth = 2.5f
                    setCircleColor(BLUE); circleRadius = 3f
                    setDrawValues(false)
                    setDrawFilled(true); fillColor = BLUE; fillAlpha = 40
                    mode = LineDataSet.Mode.CUBIC_BEZIER
                }
                chart.xAxis.valueFormatter =
                    IndexAxisValueFormatter(points.map { EnergyRepository.format(it.time, "HH:mm:ss") })
                chart.data = LineData(set)
                chart.notifyDataSetChanged()
                chart.invalidate()
            }
        )
        Text("X: час вимірювання", style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.fillMaxWidth().padding(start = 120.dp))
    }
}

// =====================================================================
// Середній: стовпчикова діаграма порівняння з інтерактивною підказкою
// =====================================================================
@Composable
fun MediumChartContent(
    bars: List<BarItem>,
    grouping: BarGrouping,
    selected: Int?,
    onGrouping: (BarGrouping) -> Unit,
    onSelect: (Int?) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Енергія, віддана за добу, МВт·год", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            BarGrouping.entries.forEachIndexed { i, g ->
                SegmentedButton(selected = grouping == g, onClick = { onGrouping(g) },
                    shape = SegmentedButtonDefaults.itemShape(i, BarGrouping.entries.size)) { Text(g.label) }
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            factory = { ctx ->
                BarChart(ctx).apply {
                    description.isEnabled = false
                    axisRight.isEnabled = false
                    axisLeft.axisMinimum = 0f
                    axisLeft.spaceTop = 25f          // місце над стовпчиками для підказки
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.granularity = 1f
                    xAxis.setDrawGridLines(false)
                    xAxis.labelRotationAngle = -35f
                    legend.isEnabled = false
                    setPinchZoom(true)
                    setFitBars(true)
                }
            },
            update = { chart ->
                val entries = bars.mapIndexed { i, b -> BarEntry(i.toFloat(), b.value) }
                val set = BarDataSet(entries, "МВт·год").apply {
                    colors = bars.indices.map { if (it == selected) ORANGE else BLUE }
                    valueTextSize = 10f
                    highLightAlpha = 0
                }
                chart.data = BarData(set).apply { barWidth = 0.7f }
                chart.xAxis.valueFormatter = IndexAxisValueFormatter(bars.map { it.label })
                chart.xAxis.labelCount = bars.size
                // Підказка: показує деталі стовпчика, на який натиснув користувач
                chart.marker = ChartMarker(chart.context) { e ->
                    bars.getOrNull(e.x.toInt())?.details ?: ""
                }.also { it.chartView = chart }
                chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                    override fun onValueSelected(e: Entry, h: Highlight?) = onSelect(e.x.toInt())
                    override fun onNothingSelected() = onSelect(null)
                })
                if (selected != null && selected < bars.size) chart.highlightValue(selected.toFloat(), 0, false)
                else chart.highlightValues(null)
                chart.notifyDataSetChanged()
                chart.invalidate()
            }
        )
        val total = bars.sumOf { it.value.toDouble() }.toFloat()
        SectionCard("Деталі") {
            val b = selected?.let { bars.getOrNull(it) }
            if (b == null) Text("Натисніть на стовпчик, щоб побачити підказку з деталями")
            else {
                Text(b.details, style = MaterialTheme.typography.bodyMedium)
                Text("Частка в загальному обсязі: ${f1(b.value / total * 100)} %",
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("Разом: ${f1(total)} МВт·год", fontWeight = FontWeight.SemiBold)
        }
    }
}

// =====================================================================
// Просунутий: лінія + стовпчики, вибір інтервалу, масштаб, показники
// =====================================================================
@Composable
fun AdvancedChartContent(
    state: CombinedState,
    onInterval: (ChartInterval) -> Unit,
    onBars: () -> Unit,
    onLine: () -> Unit,
    onAverage: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit
) {
    val unit = if (state.interval.bucketHours == 1) "кВт·год/год" else "кВт·год за ${state.interval.bucketHours} год"
    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ChartInterval.entries.forEachIndexed { i, iv ->
                SegmentedButton(selected = state.interval == iv, onClick = { onInterval(iv) },
                    shape = SegmentedButtonDefaults.itemShape(i, ChartInterval.entries.size)) { Text(iv.label) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(state.showBars, onBars, { Text("Стовпчики") })
            FilterChip(state.showLine, onLine, { Text("Тренд") })
            FilterChip(state.showAverage, onAverage, { Text("Середнє/пік") })
        }
        Text("Y: споживання, $unit", style = MaterialTheme.typography.labelSmall)
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(300.dp),
            factory = { ctx ->
                CombinedChart(ctx).apply {
                    description.isEnabled = false
                    axisRight.isEnabled = false
                    axisLeft.axisMinimum = 0f
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.granularity = 1f
                    xAxis.setDrawGridLines(false)
                    // стовпчики під лінією
                    drawOrder = arrayOf(CombinedChart.DrawOrder.BAR, CombinedChart.DrawOrder.LINE)
                    setPinchZoom(true)   // масштабування жестом
                    isDragEnabled = true
                    isScaleYEnabled = false
                    isDoubleTapToZoomEnabled = true
                }
            },
            update = { chart ->
                val bars = state.bars
                val data = CombinedData()
                if (state.showBars) data.setData(BarData(BarDataSet(
                    bars.mapIndexed { i, p -> BarEntry(i.toFloat(), p.value) }, "Споживання"
                ).apply {
                    color = BAR_BLUE
                    setDrawValues(false)
                    highLightColor = ORANGE
                }).apply { barWidth = 0.8f })
                if (state.showLine) data.setData(LineData(LineDataSet(
                    state.trend.mapIndexed { i, p -> Entry(i.toFloat(), p.value) }, "Ковзне середнє"
                ).apply {
                    color = BLUE; lineWidth = 2.5f
                    setDrawCircles(false); setDrawValues(false)
                    mode = LineDataSet.Mode.CUBIC_BEZIER
                }))
                chart.data = data
                chart.xAxis.axisMinimum = -0.5f
                chart.xAxis.axisMaximum = bars.size - 0.5f
                chart.xAxis.valueFormatter =
                    IndexAxisValueFormatter(bars.map { EnergyRepository.format(it.time, state.interval.pattern) })

                // Лінії середнього та пікового споживання
                chart.axisLeft.removeAllLimitLines()
                if (state.showAverage) {
                    chart.axisLeft.addLimitLine(LimitLine(state.stats.average, "Середнє ${f1(state.stats.average)}").apply {
                        lineColor = GREEN; lineWidth = 1.5f; enableDashedLine(12f, 8f, 0f)
                        textColor = GREEN; textSize = 10f
                    })
                    state.stats.peak?.let { p ->
                        chart.axisLeft.addLimitLine(LimitLine(p.value, "Пік ${f1(p.value)}").apply {
                            lineColor = RED; lineWidth = 1.2f; textColor = RED; textSize = 10f
                            labelPosition = LimitLine.LimitLabelPosition.RIGHT_BOTTOM
                        })
                    }
                }
                chart.axisLeft.axisMaximum = (state.stats.peak?.value ?: 0f) * 1.15f

                chart.marker = ChartMarker(chart.context) { e ->
                    val i = e.x.toInt()
                    val p = bars.getOrNull(i)
                    if (p == null) "" else EnergyRepository.format(p.time, state.interval.pattern) +
                        "\nСпоживання: ${f1(p.value)}\nТренд: ${f1(state.trend.getOrNull(i)?.value ?: 0f)}"
                }.also { it.chartView = chart }

                chart.notifyDataSetChanged()
                // Масштаб із кнопок: повертаємо 1×, потім збільшуємо по осі X і показуємо останні дані
                chart.fitScreen()
                if (state.zoom > 1f) {
                    chart.zoom(state.zoom, 1f, 0f, 0f)
                    chart.moveViewToX(bars.size.toFloat())
                }
                chart.invalidate()
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onZoomOut, enabled = state.zoom > 1f) { Text("−") }
            Text("Масштаб ${"%.1f".format(Locale.US, state.zoom)}×", Modifier.padding(top = 12.dp))
            OutlinedButton(onClick = onZoomIn) { Text("+") }
            OutlinedButton(onClick = onResetZoom) { Text("1×") }
        }
        SectionCard("Додаткові показники (${state.interval.label})") {
            val s = state.stats
            StatRow("Сумарне споживання", "${f1(s.total / 1000f)} МВт·год")
            StatRow("Середнє за інтервал", "${f1(s.average)} кВт·год")
            s.peak?.let { StatRow("Пікове", "${f1(it.value)} · ${EnergyRepository.format(it.time, state.interval.pattern)}") }
            s.min?.let { StatRow("Мінімальне", "${f1(it.value)} · ${EnergyRepository.format(it.time, state.interval.pattern)}") }
            StatRow("Коефіцієнт нерівномірності", "%.2f".format(Locale.US, s.peakToAverage))
        }
    }
}

@Composable
private fun StatRow(name: String, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(name, Modifier.weight(1f), fontSize = 13.sp)
    Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
}
