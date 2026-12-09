package com.example.batterystorage.practice6.pdf

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.batterystorage.practice6.files.DateFormats
import com.example.batterystorage.practice6.files.StationCatalog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** Результат генерації: файл, кількість сторінок, тривалість. */
data class GeneratedReport(val file: File, val pages: Int, val millis: Long)

/**
 * Генератор PDF-звітів (заняття №24).
 *
 * Звіт будується двічі тим самим кодом [compose]:
 *  1) «сухий прогін» без PdfDocument — визначає кількість сторінок і
 *     сторінки розділів для змісту;
 *  2) справжнє малювання з відомими номерами «Сторінка N з M».
 * Робота виконується на Dispatchers.Default (CPU), між розділами
 * перевіряється скасування — користувач може зупинити генерацію.
 */
object PdfReportGenerator {

    suspend fun generate(
        data: ReportData, out: File,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
        progress: (Float, String) -> Unit = { _, _ -> }
    ): GeneratedReport = withContext(dispatcher) {
        val started = System.currentTimeMillis()
        progress(0.05f, "Розмітка сторінок")
        val dry = PdfComposer(null, 0, "", "")
        compose(dry, data, toc = emptyMap(), progress = null)
        val doc = PdfDocument()
        try {
            val header = "${data.request.title} · ${DateFormats.human(data.generatedAt)}"
            val footer = "Battery Storage · ${data.request.organization}"
            val real = PdfComposer(PdfPageSink(doc), dry.pageNo, header, footer)
            compose(real, data, dry.sections, progress)
            coroutineContext.ensureActive()
            progress(0.95f, "Збереження файлу")
            out.parentFile?.mkdirs()
            val tmp = File(out.parentFile, out.name + ".part")
            FileOutputStream(tmp).use { doc.writeTo(it) }
            if (!tmp.renameTo(out)) { out.delete(); tmp.renameTo(out) }
            progress(1f, "Готово")
            GeneratedReport(out, real.pageNo, System.currentTimeMillis() - started)
        } finally {
            doc.close()     // звільняє нативні ресурси навіть при скасуванні
        }
    }

    /**
     * Те саме компонування, але в растрові сторінки (попередній перегляд, тести).
     * Повертає зображення всіх сторінок.
     */
    suspend fun renderToBitmaps(data: ReportData, scale: Float = 1.5f): List<android.graphics.Bitmap> {
        val dry = PdfComposer(null, 0, "", "")
        compose(dry, data, emptyMap(), null)
        val sink = BitmapPageSink(scale)
        val header = "${data.request.title} · ${DateFormats.human(data.generatedAt)}"
        compose(PdfComposer(sink, dry.pageNo, header, "Battery Storage · ${data.request.organization}"), data, dry.sections, null)
        return sink.pages
    }

    private suspend fun compose(p: PdfComposer, d: ReportData, toc: Map<String, Int>, progress: ((Float, String) -> Unit)?) {
        when (d.request.level) {
            ReportLevel.BASIC -> basic(p, d)
            ReportLevel.MEDIUM -> medium(p, d, progress)
            ReportLevel.ADVANCED -> advanced(p, d, toc, progress)
        }
        p.finish()
    }

    // ------------------------------ Базовий: текст + таблиці ------------------------------

    private fun basic(p: PdfComposer, d: ReportData) {
        p.newPage()
        p.paragraph(d.request.title, PdfStyles.title, after = 4f)
        p.paragraph("Сформовано: ${DateFormats.human(d.generatedAt)} · ${d.request.organization}", PdfStyles.small, after = 12f)
        p.heading("1. Призначення системи", register = false)
        p.paragraph(
            "Система накопичення енергії (Battery Energy Storage System, BESS) складається з ${StationCatalog.stations.size} " +
                "станцій сумарною номінальною потужністю ${"%.1f".format(Locale.US, StationCatalog.stations.sumOf { it.powerKw } / 1000.0)} МВт. " +
                "Станції заряджаються в години низького навантаження та віддають енергію в мережу під час піків, " +
                "згладжуючи добовий графік споживання і забезпечуючи резервне живлення."
        )
        p.heading("2. Перелік об’єктів", register = false)
        p.table(
            listOf(PdfColumn("№", 0.4f), PdfColumn("Станція", 2.6f), PdfColumn("Тип", 1.8f), PdfColumn("Потужність, МВт", 1.3f, true),
                PdfColumn("SoC, %", 0.9f, true), PdfColumn("Стан", 1.5f)),
            StationCatalog.stations.mapIndexed { i, s ->
                val last = d.stations.firstOrNull { it.stationId == s.id }?.lastSoc ?: s.chargePercent
                listOf("${i + 1}", s.name, s.type, "%.1f".format(Locale.US, s.powerKw / 1000.0), "$last", s.status.label)
            }
        )
        p.heading("3. Енергообмін за період: ${d.request.period.label.lowercase()}", register = false)
        p.table(
            listOf(PdfColumn("Станція", 2.6f), PdfColumn("Записів", 0.9f, true), PdfColumn("Заряджено, МВт·год", 1.5f, true),
                PdfColumn("Віддано, МВт·год", 1.5f, true), PdfColumn("Середній SoC, %", 1.3f, true)),
            d.stations.map { s ->
                listOf(s.name, "${s.records}", mwh(s.chargedKwh), mwh(s.dischargedKwh), "%.0f".format(Locale.US, s.avgSoc))
            }
        )
        p.paragraph(
            "Разом за період заряджено ${"%.1f".format(Locale.US, d.chargedMwh)} МВт·год, віддано в мережу " +
                "${"%.1f".format(Locale.US, d.dischargedMwh)} МВт·год. " + dataNote(d), PdfStyles.body
        )
    }

    // ------------------------------ Середній: + графіки й стилі ------------------------------

    private suspend fun medium(p: PdfComposer, d: ReportData, progress: ((Float, String) -> Unit)?) {
        p.newPage()
        titleBlock(p, d)
        p.kpis(kpiList(d))
        progress?.invoke(0.3f, "Таблиці")
        stationsSection(p, d, register = false)
        coroutineContext.ensureActive()
        progress?.invoke(0.55f, "Графіки")
        chartsSection(p, d, register = false)
        progress?.invoke(0.85f, "Підсумок")
        p.paragraph(dataNote(d), PdfStyles.note)
    }

    // ------------------------------ Просунутий: багатосторінковий звіт ------------------------------

    private suspend fun advanced(p: PdfComposer, d: ReportData, toc: Map<String, Int>, progress: ((Float, String) -> Unit)?) {
        val r = d.request
        if (r.titlePage) titlePage(p, d)
        p.newPage()
        // Зміст: у сухому прогоні номери сторінок ще невідомі (toc порожній), але висота блоку та сама
        val enabled = ReportSection.entries.filter { it in r.sections }
        p.heading("Зміст", register = false)
        enabled.forEachIndexed { i, s ->
            val name = "${i + 1}. ${s.title}"
            val page = toc[name]?.toString() ?: "…"
            tocLine(p, name, page)
        }
        if (r.comment.isNotBlank()) {
            p.spacer(6f)
            p.callout("Коментар автора: ${r.comment.trim()}", PdfStyles.PRIMARY)
        }
        val total = enabled.size.coerceAtLeast(1)
        enabled.forEachIndexed { i, s ->
            coroutineContext.ensureActive()
            progress?.invoke(0.1f + 0.8f * i / total, s.title)
            val name = "${i + 1}. ${s.title}"
            when (s) {
                ReportSection.SUMMARY -> { p.heading(name); summaryText(p, d); p.kpis(kpiList(d)) }
                ReportSection.STATIONS -> { p.heading(name); stationTables(p, d) }
                ReportSection.CHARTS -> { p.heading(name); charts(p, d) }
                ReportSection.DAILY -> { p.heading(name); dailyTable(p, d) }
                ReportSection.ALERTS -> { p.heading(name); alerts(p, d) }
                ReportSection.METHODOLOGY -> { p.heading(name); methodology(p) }
            }
        }
        signatures(p, d)
    }

    private fun titlePage(p: PdfComposer, d: ReportData) {
        p.newPage(withChrome = false)
        val r = d.request
        p.raw { c ->
            c.drawRect(0f, 0f, PdfComposer.W.toFloat(), 250f, Paint().apply { color = PdfStyles.PRIMARY })
            c.drawText("BATTERY STORAGE", PdfComposer.M, 90f, PdfStyles.paint(12f, android.graphics.Color.WHITE, isBold = true))
            c.drawText(r.organization, PdfComposer.M, 110f, PdfStyles.paint(10f, android.graphics.Color.WHITE))
        }
        p.moveTo(150f)
        p.paragraph(r.title, PdfStyles.paint(24f, android.graphics.Color.WHITE, isBold = true), after = 120f)
        val rows = listOf(
            "Період" to "${r.period.label} (до ${DateFormats.human(d.generatedAt)})",
            "Об’єкти" to ReportDataBuilder.stationNames(r.stationIds),
            "Джерело даних" to r.source.label + if (d.usedDemoData) " — демонстраційні дані" else "",
            "Записів у вибірці" to "${d.records.size}",
            "Підготував" to r.author.ifBlank { "—" },
            "Дата формування" to DateFormats.human(d.generatedAt)
        )
        rows.forEach { (k, v) ->
            p.paragraph(k, PdfStyles.small, after = 0f)
            p.paragraph(v, PdfStyles.paint(12f), after = 10f)
        }
    }

    private fun tocLine(p: PdfComposer, name: String, page: String) {
        val body = PdfStyles.body
        p.ensure(16f)
        p.raw { c ->
            c.drawText(name, PdfComposer.M, p.y + 11f, body)
            val pw = body.measureText(page)
            c.drawText(page, PdfComposer.M + p.width - pw, p.y + 11f, body)
            val dots = Paint().apply { color = PdfStyles.GREY; strokeWidth = 0.6f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(1f, 3f), 0f) }
            c.drawLine(PdfComposer.M + body.measureText(name) + 6f, p.y + 10f, PdfComposer.M + p.width - pw - 6f, p.y + 10f, dots)
        }
        p.spacer(16f)
    }

    private fun titleBlock(p: PdfComposer, d: ReportData) {
        p.paragraph(d.request.title, PdfStyles.title, after = 2f)
        p.paragraph("${d.request.organization} · період: ${d.request.period.label} · сформовано ${DateFormats.human(d.generatedAt)}", PdfStyles.small, after = 10f)
    }

    private fun kpiList(d: ReportData) = listOf(
        "Заряджено, МВт·год" to "%.1f".format(Locale.US, d.chargedMwh),
        "Віддано, МВт·год" to "%.1f".format(Locale.US, d.dischargedMwh),
        "Середній SoC" to "%.0f %%".format(Locale.US, d.averageSoc),
        "Пікова потужність" to "%.2f МВт".format(Locale.US, d.peakPowerMw)
    )

    private fun summaryText(p: PdfComposer, d: ReportData) {
        val best = d.stations.maxByOrNull { it.dischargedKwh }
        p.paragraph(
            "У звітному періоді (${d.request.period.label.lowercase()}) проаналізовано ${d.records.size} записів " +
                "для об’єктів: ${ReportDataBuilder.stationNames(d.request.stationIds)}. Станції прийняли з мережі " +
                "${"%.1f".format(Locale.US, d.chargedMwh)} МВт·год і віддали ${"%.1f".format(Locale.US, d.dischargedMwh)} МВт·год. " +
                (best?.let { "Найбільше енергії під час пікових навантажень віддала станція «${it.name}» (${mwh(it.dischargedKwh)} МВт·год). " } ?: "") +
                "Кількість попереджень: ${d.alerts.count { it.level != AlertLevel.INFO }}."
        )
    }

    private fun stationsSection(p: PdfComposer, d: ReportData, register: Boolean) {
        p.heading("Стан станцій", register = register)
        stationTables(p, d)
    }

    private fun stationTables(p: PdfComposer, d: ReportData) {
        p.paragraph("Таблиця сформована автоматично з журналу показників; рядки зі станом SoC нижче 20 % підсвічені.", PdfStyles.note)
        p.table(
            listOf(PdfColumn("Станція", 2.4f), PdfColumn("Тип", 1.6f), PdfColumn("Записів", 0.8f, true),
                PdfColumn("Прийнято, МВт·год", 1.3f, true), PdfColumn("Віддано, МВт·год", 1.3f, true),
                PdfColumn("SoC сер./ост., %", 1.3f, true), PdfColumn("Пік, МВт", 0.9f, true)),
            d.stations.map { s ->
                listOf(s.name, s.type, "${s.records}", mwh(s.chargedKwh), mwh(s.dischargedKwh),
                    "%.0f / %d".format(Locale.US, s.avgSoc, s.lastSoc), "%.2f".format(Locale.US, s.peakPowerKw / 1000))
            },
            highlight = { i -> if (d.stations[i].lastSoc < 20) android.graphics.Color.rgb(255, 235, 230) else null }
        )
    }

    private fun chartsSection(p: PdfComposer, d: ReportData, register: Boolean) {
        p.heading("Графіки", register = register)
        charts(p, d)
    }

    private fun charts(p: PdfComposer, d: ReportData) {
        p.heading("Добовий енергообмін", 2, register = false, keepWith = 200f)
        p.chart(170f, "Рис. 1. Енергія, прийнята та віддана станціями за добу") { c, r -> PdfCharts.dailyBars(c, r, d.days) }
        p.heading("Рівень заряду станцій", 2, register = false, keepWith = 230f)
        p.chart(200f, "Рис. 2. SoC станцій у часі; пунктир — пороги 20 % і 95 %") { c, r -> PdfCharts.socLines(c, r, d.records, d.stations) }
        p.heading("Режими роботи", 2, register = false, keepWith = 150f)
        p.chart(120f, "Рис. 3. Розподіл записів за режимами роботи") { c, r -> PdfCharts.statusDonut(c, r, d.statusShare) }
        p.heading("Енергообмін по станціях", 2, register = false, keepWith = d.stations.size * 18f + 40f)
        p.chart((d.stations.size * 18f).coerceAtLeast(40f), "Рис. 4. Прийнято (зелений) і віддано (помаранчевий) по станціях") { c, r ->
            PdfCharts.throughputBars(c, r, d.stations)
        }
    }

    private fun dailyTable(p: PdfComposer, d: ReportData) {
        p.table(
            listOf(PdfColumn("Дата", 1.2f), PdfColumn("Записів", 0.8f, true), PdfColumn("Заряджено, МВт·год", 1.4f, true),
                PdfColumn("Віддано, МВт·год", 1.4f, true), PdfColumn("Баланс, МВт·год", 1.3f, true)),
            d.days.map { day ->
                listOf(DateFormats.human(day.dayStart).substring(0, 10), "${day.count}", mwh(day.chargedKwh), mwh(day.dischargedKwh),
                    "%+.1f".format(Locale.US, (day.chargedKwh - day.dischargedKwh) / 1000))
            }
        )
    }

    private fun alerts(p: PdfComposer, d: ReportData) {
        d.alerts.forEach { a ->
            val color = when (a.level) {
                AlertLevel.CRITICAL -> android.graphics.Color.rgb(198, 40, 40)
                AlertLevel.WARNING -> PdfStyles.ACCENT
                AlertLevel.INFO -> PdfStyles.PRIMARY
            }
            p.callout("${a.level.label} · ${a.station}: ${a.text}", color)
        }
    }

    private fun methodology(p: PdfComposer) {
        listOf(
            "SoC (State of Charge)" to "рівень заряду накопичувача у відсотках від корисної ємності.",
            "Прийнято / віддано" to "сума енергії з позитивним (заряджання) та негативним (розряджання) знаком за період.",
            "Баланс" to "різниця прийнятої та відданої енергії; додатний баланс означає накопичення заряду.",
            "Відношення віддано/прийнято" to "наближена оцінка ефективності циклу; на коротких періодах залежить від зміни SoC.",
            "Пікова потужність" to "найбільше за модулем значення потужності обміну з мережею."
        ).forEach { (term, def) -> p.paragraph("• $term — $def", PdfStyles.body, after = 4f) }
    }

    private fun signatures(p: PdfComposer, d: ReportData) {
        p.spacer(14f)
        p.ensure(60f)
        p.paragraph("Звіт підготував: ${d.request.author.ifBlank { "________________" }}        Підпис: ________________", PdfStyles.body, after = 4f)
        p.paragraph(dataNote(d), PdfStyles.note)
    }

    private fun dataNote(d: ReportData) =
        if (d.usedDemoData) "Примітка: використано демонстраційні дані (файл заняття №22 порожній або відсутній)."
        else "Джерело: локальний файл ${d.request.source.label} у внутрішньому сховищі застосунку."

    private fun mwh(kwh: Double) = "%.1f".format(Locale.US, kwh / 1000)

    /** Ім’я файлу звіту: report_<рівень>_<дата>.pdf. */
    fun fileName(level: ReportLevel, now: Long): String =
        "report_${level.name.lowercase()}_" + DateFormats.iso(now).replace(":", "").replace("-", "").take(15) + ".pdf"
}
