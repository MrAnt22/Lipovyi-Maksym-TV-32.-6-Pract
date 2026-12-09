package com.example.batterystorage.practice6.release

import android.content.Context
import com.example.batterystorage.practice5.sensors.SensorHub
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice6.common.FileSharing
import com.example.batterystorage.practice6.files.CsvCodec
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.JsonCodec
import com.example.batterystorage.practice6.media.DocxText
import com.example.batterystorage.practice6.media.FileTypeDetector
import com.example.batterystorage.practice6.media.MediaItem
import com.example.batterystorage.practice6.media.MediaKind
import com.example.batterystorage.practice6.pdf.PdfReportGenerator
import com.example.batterystorage.practice6.pdf.ReportDataBuilder
import com.example.batterystorage.practice6.pdf.ReportLevel
import com.example.batterystorage.practice6.pdf.ReportRequest
import com.example.batterystorage.practice6.resources.DataStoreUiSettings
import com.example.batterystorage.practice6.resources.DeviceResourceSampler
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.io.File

/** Результат однієї перевірки. */
data class CheckResult(val name: String, val ok: Boolean, val details: String, val millis: Long)

/**
 * Самоперевірка ключових функцій на пристрої (заняття №27).
 * Особливо корисна для release-збірки: R8 видаляє й перейменовує код,
 * і помилки в правилах keep (наприклад, для Gson) проявляються лише під
 * час виконання. Тут кожна функція практичної №6 запускається «по-справжньому».
 */
object SelfCheck {
    suspend fun runAll(context: Context): List<CheckResult> {
        val app = context.applicationContext
        val tmp = File(app.cacheDir, "selfcheck").apply { mkdirs() }
        val now = System.currentTimeMillis()
        val sample = EnergyDemoData.generate(now, days = 2)
        return listOf(
            check("CSV: запис і читання") {
                val back = CsvCodec.decode(CsvCodec.encode(sample))
                require(back.errors.isEmpty() && back.records == sample) { "розбіжність даних" }
                "${back.records.size} записів"
            },
            check("JSON (Gson + R8 keep-правила)") {
                val back = JsonCodec.decode(JsonCodec.encode(sample, now))
                require(back.errors.isEmpty() && back.records.size == sample.size) { back.errors.firstOrNull()?.toString() ?: "розбіжність" }
                "${back.records.size} записів, ${sample.map { it.stationId }.distinct().size} станцій"
            },
            check("Індекс медіа (Gson enum)") {
                val item = MediaItem("id1", 1, MediaKind.PDF, "Паспорт", "p.pdf", "application/pdf", 10, 10, now)
                val back = Gson().fromJson(Gson().toJson(arrayOf(item)), Array<MediaItem>::class.java).first()
                require(back == item) { "об’єкт не збігається після серіалізації" }
                "kind=${back.kind}"
            },
            check("Визначення типів файлів") {
                require(FileTypeDetector.detect("%PDF-1.7".toByteArray(), null, "a.pdf") == MediaKind.PDF)
                require(DocxText.fromXml("<w:p><w:r><w:t>OK</w:t></w:r></w:p>") == "OK")
                "PDF / DOCX / JPEG"
            },
            check("PDF-звіт (PdfDocument)") {
                val data = ReportDataBuilder.build(sample, ReportRequest(level = ReportLevel.MEDIUM), now, true)
                val r = PdfReportGenerator.generate(data, File(tmp, "check.pdf"))
                require(r.file.length() > 1000) { "файл замалий" }
                "${r.pages} стор. за ${r.millis} мс"
            },
            check("FileProvider") { FileSharing.uriFor(app, File(tmp, "check.pdf")).toString().take(60) + "…" },
            check("DataStore (тема)") { withTimeout(2000) { DataStoreUiSettings(app).settings.first().theme.label } },
            check("Моніторинг ресурсів") {
                val s = DeviceResourceSampler(app).sample()
                "RAM ${s.memUsedPercent.toInt()} %, батарея ${s.batteryPercent?.toInt() ?: "—"} %, збір ${s.sampleCostMs} мс"
            },
            check("Сенсори") {
                val src = SensorHub.source(app)
                "акселерометр: ${if (src.isAvailable(SensorKind.ACCELERATION)) "є" else "немає"}, гіроскоп: ${if (src.isAvailable(SensorKind.GYROSCOPE)) "є" else "немає"}"
            }
        ).also { tmp.deleteRecursively() }
    }

    private suspend fun check(name: String, block: suspend () -> String): CheckResult {
        val t = System.currentTimeMillis()
        return try {
            CheckResult(name, true, block(), System.currentTimeMillis() - t)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e          // вихід з екрана має зупиняти перевірку, а не записуватись як помилка
        } catch (e: Throwable) {
            CheckResult(name, false, "${e::class.java.simpleName}: ${e.message}", System.currentTimeMillis() - t)
        }
    }
}
