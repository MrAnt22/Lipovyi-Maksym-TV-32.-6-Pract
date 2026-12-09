package com.example.batterystorage.practice6.screenshots

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.batterystorage.MainMenuScreen
import com.example.batterystorage.practice6.animation.AdvancedMotionContent
import com.example.batterystorage.practice6.animation.BasicMotionContent
import com.example.batterystorage.practice6.animation.EssLiveContent
import com.example.batterystorage.practice6.animation.EssLiveSim
import com.example.batterystorage.practice6.animation.MediumMotionContent
import com.example.batterystorage.practice6.animation.MotionActions
import com.example.batterystorage.practice6.animation.MotionMath
import com.example.batterystorage.practice6.animation.MotionState
import com.example.batterystorage.practice6.animation.SyntheticMotion
import com.example.batterystorage.practice6.animation.VizStyle
import com.example.batterystorage.practice6.common.P6Scaffold
import com.example.batterystorage.practice6.common.P6_LEVELS_WITH_HW
import com.example.batterystorage.practice6.files.AdvancedAnalyticsContent
import com.example.batterystorage.practice6.files.AnalyticsActions
import com.example.batterystorage.practice6.files.AnalyticsState
import com.example.batterystorage.practice6.files.BasicCsvContent
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.FileActions
import com.example.batterystorage.practice6.files.FileFormat
import com.example.batterystorage.practice6.files.LoadResult
import com.example.batterystorage.practice6.files.MediumJsonContent
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordAnalytics
import com.example.batterystorage.practice6.files.RecordForm
import com.example.batterystorage.practice6.files.RecordQuery
import com.example.batterystorage.practice6.files.CsvCodec
import com.example.batterystorage.practice6.files.JsonCodec
import com.example.batterystorage.practice6.media.AdvancedMediaContent
import com.example.batterystorage.practice6.media.BasicGalleryContent
import com.example.batterystorage.practice6.media.KindBadge
import com.example.batterystorage.practice6.media.MediaActions
import com.example.batterystorage.practice6.media.MediaFilter
import com.example.batterystorage.practice6.media.MediaItem
import com.example.batterystorage.practice6.media.MediaKind
import com.example.batterystorage.practice6.media.MediaQuery
import com.example.batterystorage.practice6.media.MediaSort
import com.example.batterystorage.practice6.media.MediumMediaContent
import com.example.batterystorage.practice6.media.RenameForm
import com.example.batterystorage.practice6.pdf.GenState
import com.example.batterystorage.practice6.pdf.GenerationCard
import com.example.batterystorage.practice6.pdf.PdfReportGenerator
import com.example.batterystorage.practice6.pdf.ReportDataBuilder
import com.example.batterystorage.practice6.pdf.ReportForm
import com.example.batterystorage.practice6.pdf.ReportLevel
import com.example.batterystorage.practice6.pdf.ReportRequest
import com.example.batterystorage.practice6.release.BuildInfo
import com.example.batterystorage.practice6.release.BuildSigningContent
import com.example.batterystorage.practice6.release.CheckResult
import com.example.batterystorage.practice6.release.OptimizationContent
import com.example.batterystorage.practice6.release.ReleaseCheckContent
import com.example.batterystorage.practice6.resources.AdvancedResourceContent
import com.example.batterystorage.practice6.resources.BasicResourceContent
import com.example.batterystorage.practice6.resources.MediumResourceContent
import com.example.batterystorage.practice6.resources.NetworkType
import com.example.batterystorage.practice6.resources.ResourceActions
import com.example.batterystorage.practice6.resources.ResourceHistory
import com.example.batterystorage.practice6.resources.ThemeMode
import com.example.batterystorage.practice6.resources.UiSettings
import com.example.batterystorage.practice6.logic.FakeSnapshots
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import kotlin.math.sin

/**
 * Знімки екранів практичної №6 для звіту (Roborazzi) та растрові сторінки
 * згенерованих PDF-звітів. Дані детерміновані: фіксований час, seed та імітація сенсорів.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class Practice6ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val out = "build/p6shots"
    private val now: Long = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 8, 15, 40, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val noFiles = FileActions({}, {}, {}, {}, { _, _ -> }, {}, {})

    /** Опис кадру; setContent у тесті викликається лише раз, далі змінюється стан. */
    private class Frame(val title: String, val tab: Int, val tabs: List<String>, val dark: Boolean, val content: @Composable () -> Unit)
    private val frame = androidx.compose.runtime.mutableStateOf<Frame?>(null)
    private var started = false

    private fun shot(name: String, title: String, tab: Int, tabs: List<String> = com.example.batterystorage.practice6.common.P6_LEVELS,
                     dark: Boolean = false, content: @Composable () -> Unit) {
        frame.value = Frame(title, tab, tabs, dark, content)
        if (!started) {
            started = true
            compose.setContent {
                val f = frame.value ?: return@setContent
                androidx.compose.runtime.key(f) {
                    BatteryStorageTheme(darkTheme = f.dark, dynamicColor = false) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            P6Scaffold(f.title, {}, f.tabs, initialTab = f.tab) { f.content() }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    // ---------------- №21 ----------------
    private fun motion(n: Int = 120): MotionState {
        var s = MotionState()
        for (i in 0 until n) {
            val t = 3.0 + i * 0.04
            s = MotionMath.reduce(s, SyntheticMotion.accel(t), SyntheticMotion.gyro(t), 1_000_000_000L + i * 40_000_000L, simulated = true)
        }
        return s
    }

    @Test fun p21() {
        val m = motion()
        shot("21_1_basic", "№21 Анімація даних", 0, P6_LEVELS_WITH_HW) { BasicMotionContent(m, true, false) {} }
        shot("21_2_medium", "№21 Анімація даних", 1, P6_LEVELS_WITH_HW) { MediumMotionContent(m, true) {} }
        val acts = MotionActions({}, {}, {}, {}, {}, {})
        shot("21_3_advanced", "№21 Анімація даних", 2, P6_LEVELS_WITH_HW) {
            AdvancedMotionContent(m, VizStyle(paletteIndex = 1, range = 12f), 80, true, acts, true)
        }
        var ess = EssLiveSim.initial()
        val rnd = kotlin.random.Random(4)
        repeat(14) { ess = EssLiveSim.step(ess, rnd) }
        shot("21_4_homework", "№21 Анімація даних", 3, P6_LEVELS_WITH_HW) { EssLiveContent(ess, 2, {}) { _, _ -> } }
    }

    // ---------------- №22 ----------------
    private val records = EnergyDemoData.generate(now, days = 30)

    @Test fun p22() {
        val csvRecords = records.filter { it.timestamp > now - 30 * 3_600_000L }.take(8)
        val csvFile = LoadResult(FileFormat.CSV, csvRecords, emptyList(), true, CsvCodec.encode(csvRecords).length.toLong(),
            "/data/user/0/com.example.batterystorage.demo/files/energy/energy_records.csv")
        val form = RecordForm(stationId = 2, powerKw = "-3800", energyKwh = "-7600", socPercent = "140", temperatureC = "29,4", note = "Вечірній пік")
        shot("22_1_basic_csv", "№22 CSV і JSON", 0) { BasicCsvContent(form, mapOf("socPercent" to "Ціле число 0…100"), csvFile, noFiles) }
        val jsonRecords = records.filter { it.timestamp > now - 3 * 24 * 3_600_000L }
        val jsonFile = LoadResult(FileFormat.JSON, jsonRecords,
            listOf(com.example.batterystorage.practice6.files.ParseError("stations[3].readings[7]", "SoC поза межами 0…100: 140")),
            true, JsonCodec.encode(jsonRecords, now).length.toLong(), "/data/user/0/com.example.batterystorage.demo/files/energy/energy_history.json")
        shot("22_2_medium_json", "№22 CSV і JSON", 1) { MediumJsonContent(RecordForm(), emptyMap(), jsonFile, noFiles) }
        val q = RecordQuery(period = Period.WEEK, types = setOf("Літій-іонна"))
        val f = RecordAnalytics.apply(records, q, now)
        val an = AnalyticsState(f, RecordAnalytics.byDay(f), RecordAnalytics.byStation(f), records.size)
        shot("22_3_advanced_analytics", "№22 CSV і JSON", 2) {
            AdvancedAnalyticsContent(an, q, FileFormat.JSON, LoadResult(FileFormat.JSON, records, exists = true),
                AnalyticsActions({}, {}, {}, {}, {}, {}, {}, {}))
        }
    }

    // ---------------- №23 ----------------
    private val media = listOf(
        MediaItem("m1", 1, MediaKind.PHOTO, "Контейнер BESS, загальний вигляд", "a.jpg", "image/jpeg", 412_000, 4_830_000, now - 86_400_000, 1600, 1200),
        MediaItem("m2", 1, MediaKind.PHOTO, "Шафа інвертора №2", "b.jpg", "image/jpeg", 356_000, 3_960_000, now - 50_000_000, 1200, 1600),
        MediaItem("m3", 3, MediaKind.PHOTO, "Система охолодження", "c.jpg", "image/jpeg", 298_000, 3_210_000, now - 20_000_000, 1600, 1200),
        MediaItem("m4", 2, MediaKind.PHOTO, "Тепловізійний знімок модуля", "d.jpg", "image/jpeg", 188_000, 1_270_000, now - 9_000_000, 1600, 1200),
        MediaItem("m5", 1, MediaKind.PDF, "Паспорт станції", "p.pdf", "application/pdf", 1_240_000, 1_240_000, now - 70_000_000, pages = 12),
        MediaItem("m6", 1, MediaKind.DOCX, "Акт технічного огляду", "act.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 84_000, 84_000, now - 30_000_000),
        MediaItem("m7", 2, MediaKind.PDF, "Схема підключення до мережі", "s.pdf", "application/pdf", 640_000, 640_000, now - 3_000_000, pages = 3)
    )
    private val colors = listOf(Color(0xFF37474F), Color(0xFF00695C), Color(0xFF455A64), Color(0xFFBF360C))
    private val thumb: @Composable (MediaItem, Modifier) -> Unit = { item, m ->
        if (item.kind != MediaKind.PHOTO) Box(m.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = androidx.compose.ui.Alignment.Center) { KindBadge(item.kind) }
        else {
            val c = colors[media.indexOf(item) % colors.size]
            Canvas(m) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFB0BEC5), c)))
                drawRect(c.copy(alpha = 0.85f), Offset(size.width * 0.15f, size.height * 0.35f), androidx.compose.ui.geometry.Size(size.width * 0.7f, size.height * 0.5f))
                for (i in 0..3) drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width * (0.25f + i * 0.15f), size.height * 0.4f),
                    Offset(size.width * (0.25f + i * 0.15f), size.height * 0.8f), 3f)
            }
        }
    }
    private val noMedia = MediaActions({}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {})

    @Test fun p23() {
        shot("23_1_basic_gallery", "№23 Фото й документи", 0) {
            BasicGalleryContent(media.filter { it.kind == MediaKind.PHOTO }.sortedByDescending { it.addedAt }, 1, noMedia, thumb)
        }
        val f = MediaFilter(kinds = setOf(MediaKind.PDF, MediaKind.DOCX), sort = MediaSort.DATE_DESC)
        shot("23_2_medium_docs", "№23 Фото й документи", 1) { MediumMediaContent(MediaQuery.apply(media, f.kinds, f.sort), f, 1, noMedia, thumb) }
        val fa = MediaFilter(sort = MediaSort.TYPE)
        shot("23_3_advanced_station", "№23 Фото й документи", 2) { AdvancedMediaContent(MediaQuery.apply(media, emptySet(), fa.sort, 1), fa, 1, noMedia, thumb) }
        shot("23_4_rename", "№23 Фото й документи", 2) {
            Column { RenameForm("Шафа інвертора: №2", {}, {}) }
        }
    }

    // ---------------- №24 ----------------
    @Test fun p24() {
        val req = ReportRequest(author = "Липовий М., інженер-оператор", comment = "Звіт підготовлено до наради з планування режимів на пікові години.",
            stationIds = setOf(1, 2, 5, 6))
        shot("24_1_form", "№24 PDF-звіти", 2) {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                ReportForm(req) {}
                GenerationCard(GenState.Running(ReportLevel.ADVANCED, 0.62f, "Графіки та діаграми"), ReportLevel.ADVANCED, {}, {})
            }
        }
        val dir = File("$out/pdf").apply { mkdirs() }
        runBlocking {
            for (level in ReportLevel.entries) {
                val r = if (level == ReportLevel.ADVANCED) req.copy(level = level, period = Period.WEEK) else ReportRequest(level = level, period = Period.WEEK,
                    title = if (level == ReportLevel.BASIC) "Базовий звіт: об’єкти накопичення енергії" else "Аналітичний звіт BESS з графіками", titlePage = false)
                val data = ReportDataBuilder.build(records, r, now, usedDemo = true)
                PdfReportGenerator.renderToBitmaps(data, 2f).forEachIndexed { i, bmp ->
                    File(dir, "24_${level.name.lowercase()}_p${i + 1}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }

    // ---------------- №26 ----------------
    @Test fun p26() {
        var h = ResourceHistory()
        for (i in 0 until 60) h = h.add(FakeSnapshots.snapshot(cpu = 30f + 25f * sin(i / 6f).toFloat() + (i % 7), mem = 58f + i / 10f,
            battery = 78f - i / 20f, rx = 20_000.0 + 15_000 * sin(i / 4.0)))
        val s = FakeSnapshots.snapshot(cpu = 64f, mem = 63.9f, battery = 75f, network = NetworkType.WIFI, rx = 34_000.0)
        val acts = ResourceActions({}, {}, {}, {}, {})
        shot("26_1_basic", "№26 Ресурси пристрою", 0) { BasicResourceContent(s) }
        shot("26_2_medium", "№26 Ресурси пристрою", 1) { MediumResourceContent(s, h, UiSettings(theme = ThemeMode.LIGHT), acts) }
        shot("26_3_advanced", "№26 Ресурси пристрою", 2) { AdvancedResourceContent(s, h, UiSettings(theme = ThemeMode.LIGHT), true, 1000, acts) }
        shot("26_4_advanced_dark", "№26 Ресурси пристрою", 1, dark = true) { MediumResourceContent(s, h, UiSettings(theme = ThemeMode.DARK), acts) }
    }

    // ---------------- №27 ----------------
    @Test fun p27() {
        val info = BuildInfo("com.example.batterystorage.demo", "1.6.0-demo", 6, "release", "demo", false, true, 24, 37,
            "Google sdk_gphone64_x86_64", "Android 16 (API 36)", 2_812_000,
            "83:5C:5F:00:B7:3E:96:93:E7:78:80:84:F9:A6:98:0D:69:CD:D3:7B:61:65:7E:AA:96:05:13:E2:0F:69:65:84", null, "ep")
        shot("27_1_build", "№27 Збірка та реліз", 0) { BuildSigningContent(info) }
        shot("27_2_optimization", "№27 Збірка та реліз", 1) { OptimizationContent(info) }
        val results = listOf(
            CheckResult("CSV: запис і читання", true, "60 записів", 12), CheckResult("JSON (Gson + R8 keep-правила)", true, "60 записів, 8 станцій", 18),
            CheckResult("Індекс медіа (Gson enum)", true, "kind=PDF", 2), CheckResult("Визначення типів файлів", true, "PDF / DOCX / JPEG", 1),
            CheckResult("PDF-звіт (PdfDocument)", true, "3 стор. за 241 мс", 241), CheckResult("FileProvider", true, "content://com.example.batterystorage.demo.p6files/…", 3),
            CheckResult("DataStore (тема)", true, "Як у системі", 9), CheckResult("Моніторинг ресурсів", true, "RAM 61 %, батарея 100 %, збір 7 мс", 8),
            CheckResult("Сенсори", true, "акселерометр: є, гіроскоп: є", 1)
        )
        shot("27_3_checks", "№27 Збірка та реліз", 2) { ReleaseCheckContent(results, false) {} }
    }

    @Config(qualifiers = "w393dp-h1700dp-xhdpi")
    @Test fun menu() {
        compose.setContent {
            BatteryStorageTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    MainMenuScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/00_menu.png")
    }

}
