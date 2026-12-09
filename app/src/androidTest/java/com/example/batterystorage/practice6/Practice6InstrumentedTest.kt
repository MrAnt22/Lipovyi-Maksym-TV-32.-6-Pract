package com.example.batterystorage.practice6

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.pdf.PdfReportGenerator
import com.example.batterystorage.practice6.pdf.ReportDataBuilder
import com.example.batterystorage.practice6.pdf.ReportLevel
import com.example.batterystorage.practice6.pdf.ReportRequest
import com.example.batterystorage.practice6.release.SelfCheck
import com.example.batterystorage.practice6.resources.ResourceScreen
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * №25 · інструментальні тести на пристрої/емуляторі (./gradlew connectedDemoDebugAndroidTest).
 * Перевіряють те, чого немає в Robolectric: справжній PdfDocument, реальні
 * сенсори/ресурси та роботу екрана з живими даними пристрою.
 */
@RunWith(AndroidJUnit4::class)
class Practice6InstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun pdfReport_isWrittenAndReadableByPdfRenderer() = runBlocking {
        val now = System.currentTimeMillis()
        val data = ReportDataBuilder.build(EnergyDemoData.generate(now), ReportRequest(level = ReportLevel.ADVANCED, period = Period.MONTH), now, true)
        val out = File(ctx.cacheDir, "instrumented_report.pdf")
        val r = PdfReportGenerator.generate(data, out)
        val pages = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY).use { PdfRenderer(it).use { x -> x.pageCount } }
        assertEquals(r.pages, pages)
        assertTrue(r.pages >= 5)
    }

    @Test fun selfCheck_allKeyFunctionsPass() = runBlocking {
        val failed = SelfCheck.runAll(ctx).filterNot { it.ok }
        assertTrue("Не пройшли: $failed", failed.isEmpty())
    }

    @Test fun resourceScreen_showsLiveDeviceData() {
        compose.setContent { BatteryStorageTheme { ResourceScreen(onBack = {}) } }
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Процесор (CPU)")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("bar_battery").assertIsDisplayed()
        compose.onNodeWithTag("tab_2").performClick()
        compose.onNodeWithText("Керування моніторингом").assertIsDisplayed()
    }
}
