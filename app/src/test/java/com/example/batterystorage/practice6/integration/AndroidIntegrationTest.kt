package com.example.batterystorage.practice6.integration

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.media.ImportSource
import com.example.batterystorage.practice6.media.MediaException
import com.example.batterystorage.practice6.media.MediaKind
import com.example.batterystorage.practice6.media.MediaRepository
import com.example.batterystorage.practice6.pdf.PdfReportGenerator
import com.example.batterystorage.practice6.pdf.ReportDataBuilder
import com.example.batterystorage.practice6.pdf.ReportLevel
import com.example.batterystorage.practice6.pdf.ReportRequest
import com.example.batterystorage.practice6.pdf.ReportSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * №25 · інтеграційні тести з Android API у Robolectric (NATIVE-графіка):
 * справжнє декодування/стиснення фото, PdfDocument і PdfRenderer.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AndroidIntegrationTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now = 1_796_000_000_000L

    private fun root() = File(ctx.filesDir, "media_test_${System.nanoTime()}")

    private fun jpeg(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(0, 105, 110)) }
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    private fun src(name: String, bytes: ByteArray, mime: String? = null) = ImportSource(name, mime, bytes.size.toLong()) { bytes.inputStream() }

    private fun docx(text: String): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("word/document.xml"))
            z.write("<w:document><w:body><w:p><w:r><w:t>$text</w:t></w:r></w:p></w:body></w:document>".toByteArray())
            z.closeEntry()
        }
    }.toByteArray()

    @Test fun media_photoIsDownscaled_thumbnailCreated_indexPersisted() = runBlocking {
        val dir = root()
        val repo = MediaRepository(dir, Dispatchers.Unconfined) { now }
        val big = jpeg(3200, 2400)
        val item = repo.import(src("Інвертор №1.jpg", big, "image/jpeg"), stationId = 5)
        assertEquals(MediaKind.PHOTO, item.kind)
        assertEquals(1600, item.width)                 // більша сторона ≤ 1600 px
        assertEquals(1200, item.height)
        assertEquals("Інвертор №1", item.title)
        assertTrue(repo.fileOf(item).exists())
        assertTrue(repo.thumbOf(item).length() in 1..item.sizeBytes)
        // новий екземпляр репозиторію читає той самий індекс з диска
        val again = MediaRepository(dir, Dispatchers.Unconfined).also { it.load() }
        assertEquals(listOf(item), again.items.value)
    }

    @Test fun media_docx_rename_delete_andRejectUnknown() = runBlocking {
        val repo = MediaRepository(root(), Dispatchers.Unconfined) { now }
        val doc = repo.import(src("Акт огляду.docx", docx("Огляд виконано")), stationId = 2)
        assertEquals(MediaKind.DOCX, doc.kind)
        val renamed = repo.rename(doc.id, "Акт ТО грудень")
        assertTrue(renamed.fileName.startsWith("Акт_ТО_грудень_"))
        assertTrue(repo.fileOf(renamed).exists())
        try { repo.rename(doc.id, "погано/ім’я"); fail("має бути помилка") } catch (e: MediaException) { assertTrue(e.message!!.contains("Недопустимі")) }
        try { repo.import(src("notes.txt", "hello".toByteArray(), "text/plain"), 2); fail() } catch (e: MediaException) { assertTrue(e.message!!.contains("Непідтримуваний")) }
        // ZIP з розширенням .docx, але без word/document.xml — відхиляється, файл не лишається на диску
        val fakeZip = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> z.putNextEntry(ZipEntry("a.txt")); z.write(1); z.closeEntry() } }.toByteArray()
        try { repo.import(src("fake.docx", fakeZip), 2); fail() } catch (e: MediaException) { assertTrue(e.message!!.contains("word/document.xml")) }
        assertEquals(1, repo.items.value.size)
        repo.delete(doc.id)
        assertTrue(repo.items.value.isEmpty())
        assertFalse(repo.fileOf(renamed).exists())
    }

    /** Robolectric не має нативної реалізації PdfDocument — такі тести виконуються лише на пристрої/емуляторі. */
    private fun pdfDocumentSupported(): Boolean = runCatching {
        val d = android.graphics.pdf.PdfDocument()
        try { d.finishPage(d.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(10, 10, 1).create())); true } finally { d.close() }
    }.getOrDefault(false)

    private fun data(level: ReportLevel, req: ReportRequest = ReportRequest(level = level, period = Period.MONTH)) =
        ReportDataBuilder.build(EnergyDemoData.generate(now, days = 30), req.copy(level = level), now, usedDemo = true)

    @Test fun pdfLayout_allLevels_renderPages() = runBlocking {
        val pages = ReportLevel.entries.associateWith { PdfReportGenerator.renderToBitmaps(data(it), 1f) }
        pages.values.flatten().forEach { bmp ->
            assertEquals(595, bmp.width); assertEquals(842, bmp.height)
        }
        assertTrue(pages.getValue(ReportLevel.BASIC).size <= 2)
        assertTrue(pages.getValue(ReportLevel.MEDIUM).size in 2..4)
        // просунутий: титул + зміст + розділи; добова таблиця за 30 днів переходить на нові сторінки
        assertTrue("pages=${pages.mapValues { it.value.size }}", pages.getValue(ReportLevel.ADVANCED).size >= 5)
        // титульна сторінка має бірюзову шапку у верхній частині
        val title = pages.getValue(ReportLevel.ADVANCED).first()
        assertEquals(Color.rgb(0, 105, 110), title.getPixel(300, 20))
    }

    @Test fun pdfLayout_userParameters_changeDocument() = runBlocking {
        val full = ReportRequest(level = ReportLevel.ADVANCED, period = Period.MONTH)
        val small = full.copy(sections = setOf(ReportSection.SUMMARY), titlePage = false, stationIds = setOf(1))
        val a = PdfReportGenerator.renderToBitmaps(data(ReportLevel.ADVANCED, full), 0.5f)
        val b = PdfReportGenerator.renderToBitmaps(data(ReportLevel.ADVANCED, small), 0.5f)
        assertTrue(b.size < a.size)
        assertEquals(1, b.size)
    }

    @Test fun pdfLayout_emptyData_doesNotCrash() = runBlocking {
        val d = ReportDataBuilder.build(emptyList(), ReportRequest(level = ReportLevel.ADVANCED), now, usedDemo = false)
        assertTrue(PdfReportGenerator.renderToBitmaps(d, 0.5f).size >= 2)
    }

    @Test fun pdfFile_isValidPdf_onRealPdfDocument() = runBlocking {
        org.junit.Assume.assumeTrue("PdfDocument недоступний у Robolectric", pdfDocumentSupported())
        val out = File(ctx.filesDir, "reports/test.pdf")
        val r = PdfReportGenerator.generate(data(ReportLevel.ADVANCED), out, Dispatchers.Unconfined)
        assertEquals("%PDF", out.readBytes().copyOf(4).toString(Charsets.US_ASCII))
        val count = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY).use { PdfRenderer(it).use { x -> x.pageCount } }
        assertEquals(r.pages, count)
    }

    /**
     * Регресійний тест: на емуляторі самоперевірка №27 показала
     * «FileProvider — Failed to find configured root … cache/selfcheck». Кожен каталог,
     * з якого застосунок віддає файли через FileProvider, має бути в p6_file_paths.xml.
     */
    @Test fun fileProvider_coversEveryDirectoryTheAppShares() {
        val dirs = listOf(
            File(ctx.filesDir, "media/photo/a.jpg"), File(ctx.filesDir, "reports/r.pdf"), File(ctx.filesDir, "energy/e.csv"),
            File(ctx.cacheDir, "camera/shot.jpg"), File(ctx.cacheDir, "selfcheck/check.pdf")
        )
        dirs.forEach { f ->
            val uri = com.example.batterystorage.practice6.common.FileSharing.uriFor(ctx, f)
            assertEquals("content", uri.scheme)
            assertTrue(uri.toString(), uri.authority!!.endsWith(".p6files"))
        }
    }
}
