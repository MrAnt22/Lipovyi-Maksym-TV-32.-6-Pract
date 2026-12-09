package com.example.batterystorage.practice6.logic

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.EnergyRecord
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordAnalytics
import com.example.batterystorage.practice6.media.DocxText
import com.example.batterystorage.practice6.media.FileTypeDetector
import com.example.batterystorage.practice6.media.ImageMath
import com.example.batterystorage.practice6.media.MediaItem
import com.example.batterystorage.practice6.media.MediaKind
import com.example.batterystorage.practice6.media.MediaNames
import com.example.batterystorage.practice6.media.MediaQuery
import com.example.batterystorage.practice6.media.MediaSort
import com.example.batterystorage.practice6.pdf.AlertLevel
import com.example.batterystorage.practice6.pdf.ReportDataBuilder
import com.example.batterystorage.practice6.pdf.ReportRequest
import com.example.batterystorage.practice6.pdf.TablePaginator
import com.example.batterystorage.practice6.resources.CpuTimes
import com.example.batterystorage.practice6.resources.ResourceHistory
import com.example.batterystorage.practice6.resources.ResourceLevel
import com.example.batterystorage.practice6.resources.ResourceMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** №25 · юніт-тести допоміжної логіки занять №23 (медіа), №24 (звіти) і №26 (ресурси). */
class MediaReportResourceTest {

    // ---------------- №23: типи файлів, назви, масштабування ----------------

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test fun detector_recognisesByContent_notByExtension() {
        assertEquals(MediaKind.PHOTO, FileTypeDetector.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0), null, "звіт.pdf"))
        assertEquals(MediaKind.PHOTO, FileTypeDetector.detect(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D), "image/png", "a.png"))
        assertEquals(MediaKind.PHOTO, FileTypeDetector.detect("RIFF0000WEBPVP8 ".toByteArray(), null, "a.webp"))
        assertEquals(MediaKind.PHOTO, FileTypeDetector.detect(bytes(0, 0, 0, 0x18) + "ftypheic".toByteArray(), null, "IMG.HEIC"))
        assertEquals(MediaKind.PDF, FileTypeDetector.detect("%PDF-1.7".toByteArray(), "application/octet-stream", "x"))
    }

    @Test fun detector_zipIsDocxOnlyWithDocxNameOrMime() {
        val zip = bytes(0x50, 0x4B, 0x03, 0x04)
        assertEquals(MediaKind.DOCX, FileTypeDetector.detect(zip, null, "Акт огляду.DOCX"))
        assertEquals(MediaKind.DOCX, FileTypeDetector.detect(zip, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "file"))
        assertNull(FileTypeDetector.detect(zip, "application/zip", "archive.zip"))
        assertNull(FileTypeDetector.detect("hello".toByteArray(), "text/plain", "a.txt"))
        assertNull(FileTypeDetector.detect(ByteArray(0), null, null))
    }

    @Test fun names_validation() {
        assertNull(MediaNames.validate("Паспорт інвертора №2"))
        assertTrue(MediaNames.validate("   ")!!.contains("порожньою"))
        assertTrue(MediaNames.validate("a/b")!!.contains("Недопустимі"))
        assertTrue(MediaNames.validate("x".repeat(61))!!.contains("60"))
        assertTrue(MediaNames.validate(".hidden")!!.contains("крапки"))
    }

    @Test fun names_safeFileName_keepsLettersAndAddsId() {
        assertEquals("Фото_щита_ГРЩ-1_abcdef12.jpg", MediaNames.safeFileName("Фото щита: ГРЩ-1", "abcdef1234", "jpg"))
        assertEquals("file_12345678.pdf", MediaNames.safeFileName("???", "12345678-9", "pdf"))
        assertEquals("archive.tar", MediaNames.withoutExtension("archive.tar.gz"))
        assertEquals("README", MediaNames.withoutExtension("README"))
    }

    @Test fun imageMath_sampleSizeIsPowerOfTwo_andFitKeepsAspect() {
        assertEquals(1, ImageMath.inSampleSize(1200, 800, 1600))
        assertEquals(2, ImageMath.inSampleSize(4000, 3000, 1600))
        assertEquals(4, ImageMath.inSampleSize(8000, 6000, 1600))
        assertEquals(1, ImageMath.inSampleSize(0, 0, 1600))
        assertEquals(1600 to 1200, ImageMath.fit(4000, 3000, 1600))
        assertEquals(900 to 1600, ImageMath.fit(1800, 3200, 1600))
        assertEquals(100 to 50, ImageMath.fit(100, 50, 1600))
    }

    @Test fun docx_textExtractedFromZip() {
        val xml = """<w:document><w:body><w:p><w:r><w:t>Акт огляду</w:t></w:r></w:p>""" +
            """<w:p><w:r><w:t xml:space="preserve">SoC = 78 % &amp; T &lt; 35 °C</w:t></w:r><w:r><w:tab/><w:t>ОК</w:t></w:r></w:p></w:body></w:document>"""
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("[Content_Types].xml")); z.write("<x/>".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        assertEquals("Акт огляду\nSoC = 78 % & T < 35 °C\tОК", DocxText.extract(ByteArrayInputStream(zip)))
    }

    @Test fun docx_zipWithoutDocument_returnsNull() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("other.txt")); z.write(1); z.closeEntry() }
        }.toByteArray()
        assertNull(DocxText.extract(ByteArrayInputStream(zip)))
    }

    @Test fun mediaQuery_filtersByKindAndStation_andSorts() {
        fun item(id: String, kind: MediaKind, st: Int, t: Long, size: Long, title: String) =
            MediaItem(id, st, kind, title, "$id.x", "m", size, size, t)
        val list = listOf(item("1", MediaKind.PHOTO, 1, 10, 500, "б"), item("2", MediaKind.PDF, 1, 30, 100, "А"), item("3", MediaKind.DOCX, 2, 20, 900, "в"))
        assertEquals(listOf("2", "1"), MediaQuery.apply(list, emptySet(), MediaSort.DATE_DESC, stationId = 1).map { it.id })
        assertEquals(listOf("2", "1", "3"), MediaQuery.apply(list, emptySet(), MediaSort.NAME).map { it.id })
        assertEquals(listOf("3", "1", "2"), MediaQuery.apply(list, emptySet(), MediaSort.SIZE).map { it.id })
        assertEquals(listOf("1", "2", "3"), MediaQuery.apply(list, emptySet(), MediaSort.TYPE).map { it.id })
        assertEquals(listOf("2"), MediaQuery.apply(list, setOf(MediaKind.PDF), MediaSort.DATE_ASC).map { it.id })
        assertEquals(80, item("x", MediaKind.PHOTO, 1, 0, 200, "").copy(originalBytes = 1000).savedPercent)
    }

    // ---------------- №24: пагінація таблиць і дані звіту ----------------

    @Test fun paginator_fitsEverythingOnOnePage() {
        assertEquals(listOf(0 until 3), TablePaginator.split(listOf(10f, 10f, 10f), 100f, 500f))
    }

    @Test fun paginator_splitsWhenRowsOverflow() {
        val chunks = TablePaginator.split(List(10) { 20f }, 50f, 100f)
        assertEquals(listOf(0 until 2, 2 until 7, 7 until 10), chunks)
        assertEquals(10, chunks.sumOf { it.count() })
    }

    @Test fun paginator_firstRowDoesNotFit_startsOnNewPage() {
        val chunks = TablePaginator.split(listOf(30f, 30f), 10f, 100f)
        assertTrue(chunks.first().isEmpty())
        assertEquals(0 until 2, chunks[1])
    }

    @Test fun paginator_hugeRowIsPlacedAnyway() {
        assertEquals(listOf(0 until 1, 1 until 2), TablePaginator.split(listOf(500f, 10f), 100f, 100f).filterNot { it.isEmpty() })
    }

    private val now = 1_796_000_000_000L

    @Test fun reportData_filtersPeriodAndStations() {
        val all = EnergyDemoData.generate(now, days = 30)
        val d = ReportDataBuilder.build(all, ReportRequest(period = Period.WEEK, stationIds = setOf(1, 2)), now, usedDemo = true)
        assertTrue(d.records.all { it.stationId in setOf(1, 2) && it.timestamp >= now - 7 * 24 * 3_600_000L })
        assertEquals(2, d.stations.size)
        assertEquals(d.records.size, d.statusShare.values.sum())
        assertTrue(d.usedDemoData)
        assertTrue(d.records.zipWithNext().all { (a, b) -> a.timestamp <= b.timestamp })
    }

    @Test fun reportAlerts_rules() {
        fun r(id: Long, st: Int, soc: Int, e: Double, temp: Double?, status: StationStatus = StationStatus.IDLE) =
            EnergyRecord(id, st, "S$st", "T", now + id, 0.0, e, soc, status, temp)
        val records = listOf(
            r(1, 1, 15, 0.0, 30.0),                                     // низький SoC → критично
            r(2, 2, 60, 5000.0, 41.0), r(3, 2, 60, -1000.0, 30.0),     // перегрів + низьке відношення
            r(4, 3, 97, 0.0, null, StationStatus.MAINTENANCE)           // повний заряд + ТО
        )
        val alerts = ReportDataBuilder.alerts(records, RecordAnalytics.byStation(records))
        assertEquals(AlertLevel.CRITICAL, alerts.first().level)        // відсортовано за важливістю
        assertTrue(alerts.any { it.station == "S2" && it.text.contains("охолодження") })
        assertTrue(alerts.any { it.station == "S2" && it.text.contains("20 %") })
        assertTrue(alerts.count { it.station == "S3" } == 2)
    }

    @Test fun reportAlerts_noIssues_givesSingleInfo() {
        val ok = listOf(EnergyRecord(1, 1, "S", "T", now, 0.0, 0.0, 60, StationStatus.IDLE, 25.0))
        assertEquals(AlertLevel.INFO, ReportDataBuilder.alerts(ok, RecordAnalytics.byStation(ok)).single().level)
    }

    // ---------------- №26: обчислення моніторингу ----------------

    @Test fun procStat_parsing() {
        val t = ResourceMath.parseProcStat("cpu  4705 356 584 3699 23 23 0 0 0 0")!!
        assertEquals(4705L + 356 + 584 + 3699 + 23 + 23, t.total)
        assertEquals(3699L + 23, t.idle)
        assertNull(ResourceMath.parseProcStat("cpu0 1 2 3 4"))
        assertNull(ResourceMath.parseProcStat("garbage"))
    }

    @Test fun cpuUsage_fromDeltas() {
        assertEquals(75f, ResourceMath.cpuUsage(CpuTimes(1000, 500), CpuTimes(1400, 600))!!, 0.01f)
        assertNull(ResourceMath.cpuUsage(CpuTimes(1000, 500), CpuTimes(1000, 500)))   // немає приросту часу
    }

    @Test fun processCpu_normalisedByCores() {
        assertEquals(25f, ResourceMath.processCpu(0, 1000, 0, 1000, 4), 0.01f)
        assertEquals(100f, ResourceMath.processCpu(0, 9000, 0, 1000, 1), 0f)          // обмеження зверху
    }

    @Test fun frequencyLoad_ignoresCoresWithoutLimits() {
        assertEquals(50f, ResourceMath.frequencyLoad(listOf(1500, 0), listOf(500, 0), listOf(2500, 0))!!, 0.01f)
        assertNull(ResourceMath.frequencyLoad(listOf(1), listOf(0), listOf(0)))
    }

    @Test fun rate_handlesCounterResetAndUnsupported() {
        assertEquals(2048.0, ResourceMath.rate(1000, 3048, 1000), 1e-9)
        assertEquals(0.0, ResourceMath.rate(5000, 100, 1000), 0.0)        // лічильник скинуто
        assertEquals(0.0, ResourceMath.rate(-1, -1, 1000), 0.0)           // TrafficStats.UNSUPPORTED
        assertEquals(0.0, ResourceMath.rate(0, 10, 0), 0.0)
    }

    @Test fun levels_forNormalAndInvertedScales() {
        assertEquals(ResourceLevel.OK, ResourceMath.level(59f, 60f, 85f))
        assertEquals(ResourceLevel.WARN, ResourceMath.level(60f, 60f, 85f))
        assertEquals(ResourceLevel.CRIT, ResourceMath.level(85f, 60f, 85f))
        assertEquals(ResourceLevel.CRIT, ResourceMath.level(10f, 30f, 15f, lowerIsWorse = true))
        assertEquals(ResourceLevel.WARN, ResourceMath.level(30f, 30f, 15f, lowerIsWorse = true))
        assertEquals(ResourceLevel.OK, ResourceMath.level(80f, 30f, 15f, lowerIsWorse = true))
    }

    @Test fun adaptiveInterval_slowsDownOnLowBattery() {
        assertEquals(500L, ResourceMath.adaptiveInterval(500, 80f, false))
        assertEquals(2000L, ResourceMath.adaptiveInterval(500, 15f, false))
        assertEquals(5000L, ResourceMath.adaptiveInterval(1000, 5f, false))
        assertEquals(500L, ResourceMath.adaptiveInterval(500, 5f, true))          // на зарядці — без обмежень
        assertEquals(10000L, ResourceMath.adaptiveInterval(10000, 5f, false))     // більший базовий не зменшується
        assertEquals(1000L, ResourceMath.adaptiveInterval(1000, null, false))
    }

    @Test fun percent_andFormatting() {
        assertEquals(0f, ResourceMath.percent(5, 0), 0f)
        assertEquals(100f, ResourceMath.percent(15, 10), 0f)
        assertEquals("512 Б/с", ResourceMath.formatRate(512.0))
        assertEquals("1.5 КБ/с", ResourceMath.formatRate(1536.0))
        assertEquals("2.00 МБ/с", ResourceMath.formatRate(2.0 * 1024 * 1024))
    }

    @Test fun history_isCapped() {
        var h = ResourceHistory()
        val snap = FakeSnapshots.snapshot(cpu = 40f)
        repeat(ResourceMath.HISTORY + 15) { h = h.add(snap) }
        assertEquals(ResourceMath.HISTORY, h.cpu.size)
        assertEquals(40f, h.cpu.last(), 0f)
    }
}
