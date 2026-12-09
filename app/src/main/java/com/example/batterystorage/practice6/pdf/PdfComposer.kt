package com.example.batterystorage.practice6.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Стилі тексту документа (розміри — у пунктах PDF, 1 pt = 1/72 дюйма). */
object PdfStyles {
    val PRIMARY = Color.rgb(0, 105, 110)        // бірюзовий — як у темі застосунку
    val ACCENT = Color.rgb(230, 81, 0)
    val GREEN = Color.rgb(46, 125, 50)
    val GREY = Color.rgb(117, 117, 117)
    val LIGHT = Color.rgb(236, 243, 243)
    val ZEBRA = Color.rgb(246, 248, 248)
    val TEXT = Color.rgb(28, 27, 31)

    private val regular: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val bold: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    private val italic: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)

    fun paint(size: Float, color: Int = TEXT, isBold: Boolean = false, isItalic: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = when { isBold -> bold; isItalic -> italic; else -> regular }
        }

    val title get() = paint(22f, PRIMARY, isBold = true)
    val h1 get() = paint(15f, PRIMARY, isBold = true)
    val h2 get() = paint(12f, TEXT, isBold = true)
    val body get() = paint(10f)
    val small get() = paint(8f, GREY)
    val note get() = paint(9f, GREY, isItalic = true)
    val tableHeader get() = paint(8.5f, Color.WHITE, isBold = true)
    val tableCell get() = paint(8.5f)
}

/**
 * Куди малюються сторінки. У застосунку — [PdfPageSink] (android.graphics.pdf.PdfDocument),
 * у тестах і для попереднього перегляду — [BitmapPageSink] (кожна сторінка — Bitmap).
 * Верстальник не залежить від конкретного носія.
 */
interface PageSink {
    fun startPage(number: Int, width: Int, height: Int): Canvas
    fun finishPage()
}

class PdfPageSink(private val doc: PdfDocument) : PageSink {
    private var page: PdfDocument.Page? = null
    override fun startPage(number: Int, width: Int, height: Int): Canvas =
        doc.startPage(PdfDocument.PageInfo.Builder(width, height, number).create()).also { page = it }.canvas
    override fun finishPage() { page?.let(doc::finishPage); page = null }
}

/** Рендер сторінок у растрові зображення з масштабом [scale] (1 pt → scale px). */
class BitmapPageSink(private val scale: Float = 1.5f) : PageSink {
    val pages = ArrayList<android.graphics.Bitmap>()
    override fun startPage(number: Int, width: Int, height: Int): Canvas {
        val bmp = android.graphics.Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        pages += bmp
        return Canvas(bmp).apply { scale(scale, scale) }
    }
    override fun finishPage() = Unit
}

/** Колонка таблиці: заголовок, частка ширини, вирівнювання. */
data class PdfColumn(val title: String, val weight: Float, val alignRight: Boolean = false)

/**
 * Простий «верстальник» сторінок поверх android.graphics.pdf.PdfDocument.
 *
 * Тримає курсор [y] на поточній сторінці і сам переходить на нову, коли
 * блок не вміщується (текст розбивається по рядках, таблиця — по рядках
 * з повтором заголовка). Колонтитули (назва звіту, номер «Сторінка N з M»)
 * малюються автоматично.
 *
 * Режим «сухого прогону» ([sink] = null) нічого не малює, а лише рахує
 * сторінки та запам’ятовує, на якій сторінці починається кожен розділ —
 * так генератор дізнається загальну кількість сторінок і номери для змісту.
 */
class PdfComposer(
    private val sink: PageSink?,
    private val totalPages: Int,
    private val headerText: String,
    private val footerText: String
) {
    companion object {
        const val W = 595            // A4 у пунктах
        const val H = 842
        const val M = 40f            // поля ліворуч/праворуч
        const val TOP = 58f
        const val BOTTOM = 50f
    }

    val width = W - 2 * M
    var pageNo = 0; private set
    var y = TOP; private set
    private var canvas: Canvas? = null
    /** Розділи для змісту: назва → номер сторінки. */
    val sections = LinkedHashMap<String, Int>()
    private var chrome = true

    val space: Float get() = H - BOTTOM - y

    fun newPage(withChrome: Boolean = true) {
        finishPage()
        pageNo++
        chrome = withChrome
        y = if (withChrome) TOP else M
        if (sink != null) {
            canvas = sink.startPage(pageNo, W, H)
            if (withChrome) drawChrome()
        }
    }

    fun finish() = finishPage()

    private fun finishPage() {
        if (canvas != null) sink?.finishPage()
        canvas = null
    }

    private fun drawChrome() {
        val c = canvas ?: return
        val small = PdfStyles.small
        c.drawText(headerText, M, 34f, small)
        c.drawLine(M, 40f, W - M, 40f, Paint().apply { color = PdfStyles.PRIMARY; strokeWidth = 1.2f })
        c.drawLine(M, H - 36f, W - M, H - 36f, Paint().apply { color = PdfStyles.LIGHT; strokeWidth = 1f })
        c.drawText(footerText, M, H - 22f, small)
        val num = if (totalPages > 0) "Сторінка $pageNo з $totalPages" else "Сторінка $pageNo"
        c.drawText(num, W - M - small.measureText(num), H - 22f, small)
    }

    /** Перейти на нову сторінку, якщо блок висотою [h] не вміщується. */
    fun ensure(h: Float) { if (h > space && y > (if (chrome) TOP else M) + 1) newPage() }

    fun spacer(h: Float) { y += h; if (y > H - BOTTOM) newPage() }

    private fun layout(text: CharSequence, paint: TextPaint, w: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, w.toInt().coerceAtLeast(1))
            .setAlignment(align).setLineSpacing(1.5f, 1f).setIncludePad(false).build()

    fun textHeight(text: CharSequence, paint: TextPaint, w: Float = width) = layout(text, paint, w).height.toFloat()

    /** Абзац тексту з переносом рядків; довгий текст продовжується на наступній сторінці. */
    fun paragraph(text: CharSequence, paint: TextPaint = PdfStyles.body, after: Float = 6f, indent: Float = 0f,
                  align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) {
        val l = layout(text, paint, width - indent, align)
        for (i in 0 until l.lineCount) {
            val top = l.getLineTop(i).toFloat()
            val h = l.getLineBottom(i) - top
            ensure(h)
            canvas?.let { c ->
                c.save()
                c.translate(M + indent, y - top)
                c.clipRect(0f, top, width - indent, top + h)
                l.draw(c)
                c.restore()
            }
            y += h
        }
        y += after
    }

    /** Заголовок розділу: не лишається «висіти» внизу сторінки без тексту під ним. */
    fun heading(text: String, level: Int = 1, register: Boolean = level == 1, keepWith: Float = 70f) {
        val paint = if (level == 1) PdfStyles.h1 else PdfStyles.h2
        // keepWith — висота наступного блоку, з яким заголовок має бути на одній сторінці
        ensure(textHeight(text, paint) + keepWith)
        if (register) sections[text] = pageNo
        y += if (level == 1) 6f else 2f
        paragraph(text, paint, after = 2f)
        if (level == 1) {
            canvas?.drawLine(M, y, M + width, y, Paint().apply { color = PdfStyles.PRIMARY; strokeWidth = 1.5f })
            y += 8f
        } else y += 2f
    }

    /** Ряд «плиток» з ключовими показниками. */
    fun kpis(items: List<Pair<String, String>>, accent: Int = PdfStyles.PRIMARY) {
        val h = 48f
        ensure(h + 8)
        val gap = 8f
        val w = (width - gap * (items.size - 1)) / items.size
        canvas?.let { c ->
            items.forEachIndexed { i, (label, value) ->
                val x = M + i * (w + gap)
                c.drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PdfStyles.LIGHT })
                c.drawRect(RectF(x, y, x + 3f, y + h), Paint().apply { color = accent })
                c.drawText(value, x + 10f, y + 22f, PdfStyles.paint(13f, accent, isBold = true))
                val lp = PdfStyles.paint(7.5f, PdfStyles.GREY)
                c.drawText(TextUtilsEllipsize.fit(label, lp, w - 14f), x + 10f, y + 38f, lp)
            }
        }
        y += h + 10f
    }

    /**
     * Таблиця з автоматичним перенесенням: висоти рядків рахуються заздалегідь,
     * [TablePaginator] ділить рядки на фрагменти, на кожній сторінці
     * повторюється заголовок. Парні рядки — «зебра», числа — праворуч.
     */
    fun table(columns: List<PdfColumn>, rows: List<List<String>>, highlight: (Int) -> Int? = { null }) {
        val total = columns.sumOf { it.weight.toDouble() }.toFloat()
        val widths = columns.map { it.weight / total * width }
        val pad = 4f
        val hp = PdfStyles.tableHeader
        val cp = PdfStyles.tableCell
        val headerH = columns.indices.maxOf { textHeight(columns[it].title, hp, widths[it] - 2 * pad) } + 2 * pad
        val rowHeights = rows.map { r -> r.indices.maxOf { textHeight(r[it], cp, widths[it] - 2 * pad) } + 2 * pad }
        if (rows.isEmpty()) { paragraph("Немає даних за обраний період.", PdfStyles.note); return }
        ensure(headerH + rowHeights.first())
        val chunks = TablePaginator.split(rowHeights, space - headerH, (H - BOTTOM - TOP) - headerH)
        chunks.forEachIndexed { ci, range ->
            if (ci > 0 || range.isEmpty()) newPage()
            if (range.isEmpty()) return@forEachIndexed
            drawRow(columns.map { it.title }, widths, columns, headerH, hp, PdfStyles.PRIMARY, pad)
            for (i in range) drawRow(rows[i], widths, columns, rowHeights[i], cp, highlight(i) ?: if (i % 2 == 1) PdfStyles.ZEBRA else null, pad)
        }
        y += 8f
    }

    private fun drawRow(cells: List<String>, widths: List<Float>, cols: List<PdfColumn>, h: Float, paint: TextPaint, bg: Int?, pad: Float) {
        canvas?.let { c ->
            var x = M
            if (bg != null) c.drawRect(RectF(M, y, M + width, y + h), Paint().apply { color = bg })
            cells.forEachIndexed { i, text ->
                val l = layout(text, paint, widths[i] - 2 * pad, if (cols[i].alignRight) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
                c.save(); c.translate(x + pad, y + pad); l.draw(c); c.restore()
                x += widths[i]
            }
            c.drawLine(M, y + h, M + width, y + h, Paint().apply { color = Color.rgb(220, 224, 224); strokeWidth = 0.5f })
        }
        y += h
    }

    /** Область для графіка висотою [h]: малювання делегується [draw]. */
    fun chart(h: Float, caption: String? = null, draw: (Canvas, RectF) -> Unit) {
        val capH = caption?.let { textHeight(it, PdfStyles.note) + 4f } ?: 0f
        ensure(h + capH + 6f)
        canvas?.let { draw(it, RectF(M, y, M + width, y + h)) }
        y += h + 4f
        caption?.let { paragraph(it, PdfStyles.note, after = 8f, align = Layout.Alignment.ALIGN_CENTER) }
    }

    /** Кольорова плашка-попередження (смуга зліва + текст). */
    fun callout(text: String, color: Int) {
        val p = PdfStyles.body
        val h = textHeight(text, p, width - 18f) + 10f
        ensure(h + 4f)
        canvas?.let { c ->
            c.drawRect(RectF(M, y, M + width, y + h), Paint().apply { this.color = Color.argb(28, Color.red(color), Color.green(color), Color.blue(color)) })
            c.drawRect(RectF(M, y, M + 4f, y + h), Paint().apply { this.color = color })
            val l = layout(text, p, width - 18f)
            c.save(); c.translate(M + 12f, y + 5f); l.draw(c); c.restore()
        }
        y += h + 5f
    }

    /** Довільне малювання на поточній сторінці (титульна сторінка). */
    fun raw(draw: (Canvas) -> Unit) { canvas?.let(draw) }
    fun moveTo(newY: Float) { y = newY }
}

/** Обрізання рядка до ширини з «…» (для підписів у плитках і легендах). */
object TextUtilsEllipsize {
    fun fit(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }
}
