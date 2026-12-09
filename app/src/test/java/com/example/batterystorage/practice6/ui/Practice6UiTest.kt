package com.example.batterystorage.practice6.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.example.batterystorage.MainMenuScreen
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.animation.EssLiveContent
import com.example.batterystorage.practice6.animation.EssLiveSim
import com.example.batterystorage.practice6.files.AdvancedAnalyticsContent
import com.example.batterystorage.practice6.files.AnalyticsActions
import com.example.batterystorage.practice6.files.AnalyticsState
import com.example.batterystorage.practice6.files.BasicCsvContent
import com.example.batterystorage.practice6.files.EnergyFileStore
import com.example.batterystorage.practice6.files.FileActions
import com.example.batterystorage.practice6.files.FileFormat
import com.example.batterystorage.practice6.files.FilesViewModel
import com.example.batterystorage.practice6.files.LoadResult
import com.example.batterystorage.practice6.files.MessageBanner
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordQuery
import com.example.batterystorage.practice6.files.SortField
import com.example.batterystorage.practice6.logic.FakeSnapshots
import com.example.batterystorage.practice6.media.AdvancedMediaContent
import com.example.batterystorage.practice6.media.MediaActions
import com.example.batterystorage.practice6.media.MediaFilter
import com.example.batterystorage.practice6.media.MediaItem
import com.example.batterystorage.practice6.media.MediaKind
import com.example.batterystorage.practice6.media.RenameForm
import com.example.batterystorage.practice6.navigation.Practice6Routes
import com.example.batterystorage.practice6.navigation.practice6Graph
import com.example.batterystorage.practice6.pdf.GenState
import com.example.batterystorage.practice6.pdf.GenerationCard
import com.example.batterystorage.practice6.pdf.ReportLevel
import com.example.batterystorage.practice6.release.CheckResult
import com.example.batterystorage.practice6.release.ReleaseCheckContent
import com.example.batterystorage.practice6.resources.AdvancedResourceContent
import com.example.batterystorage.practice6.resources.BasicResourceContent
import com.example.batterystorage.practice6.resources.ResourceActions
import com.example.batterystorage.practice6.resources.ResourceHistory
import com.example.batterystorage.practice6.resources.ThemeMode
import com.example.batterystorage.practice6.resources.UiSettings
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * №25 · UI-тести Compose (Robolectric): введення тексту, натискання, навігація
 * між екранами та реакція інтерфейсу на зміну стану. Для ізоляції екранів
 * використовуються тестові дані (фейкові знімки ресурсів, згенеровані записи,
 * вигадані медіафайли) замість сенсорів, файлів користувача і камери.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class Practice6UiTest {
    @get:Rule val compose = createComposeRule()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    // ---------------- Навігація ----------------

    @Test fun menu_opensPractice6Screen_tabsSwitch_andBackReturns() {
        compose.setContent {
            BatteryStorageTheme(dynamicColor = false) {
                val nav = rememberNavController()
                NavHost(nav, startDestination = "menu") {
                    composable("menu") {
                        MainMenuScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
                            onPractice6 = { nav.navigate(it) })
                    }
                    practice6Graph(nav)
                }
            }
        }
        compose.onNodeWithText("№22 Дані у CSV і JSON").performScrollTo().performClick()
        compose.onNodeWithText("№22 CSV і JSON").assertIsDisplayed()
        compose.onNodeWithTag("tab_2").performClick()
        compose.onNodeWithText("Джерело та фільтри").assertIsDisplayed()
        compose.onNodeWithTag("p6_back").performClick()
        compose.onNodeWithText("Практична робота №6").assertIsDisplayed()
        assertEquals(6, Practice6Routes.MENU.size)
    }

    // ---------------- №22: форма → файл → список ----------------

    @Test fun csvForm_validationThenSave_showsRecordInList() {
        val store = EnergyFileStore(File(ctx.filesDir, "ui_${System.nanoTime()}"))
        val vm = FilesViewModel(store)
        compose.setContent {
            val files by vm.files.collectAsStateWithLifecycle()
            val form by vm.form.collectAsStateWithLifecycle()
            val errors by vm.formErrors.collectAsStateWithLifecycle()
            val msg by vm.message.collectAsStateWithLifecycle()
            BatteryStorageTheme(dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    MessageBanner(msg)
                    BasicCsvContent(form, errors, files.getValue(FileFormat.CSV),
                        FileActions(vm::updateForm, vm::submit, vm::generateDemo, vm::clear, vm::delete, vm::corrupt, {}))
                }
            }
        }
        compose.onNodeWithTag("f_power").performTextInput("2500")
        compose.onNodeWithTag("f_energy").performTextInput("5000")
        compose.onNodeWithTag("f_soc").performTextInput("140")
        compose.onNodeWithTag("save_csv").performClick()
        compose.onNodeWithText("Ціле число 0…100").assertIsDisplayed()              // помилка під полем SoC
        compose.onNodeWithTag("f_soc").performTextReplacement("81")
        compose.onNodeWithTag("f_note").performTextInput("Перевірка UI")
        compose.onNodeWithTag("csv_list").performScrollToNode(hasTestTag("save_csv"))
        compose.onNodeWithTag("save_csv").performClick()
        compose.waitForIdle()
        assertTrue("помилки форми: ${vm.formErrors.value} форма: ${vm.form.value}", vm.formErrors.value.isEmpty())
        // корутина ViewModel повертається на головний потік Robolectric — прокручуємо його чергу
        compose.waitUntil(5_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            vm.files.value.getValue(FileFormat.CSV).records.isNotEmpty()
        }
        compose.onNodeWithTag("message").assertIsDisplayed()
        compose.onNodeWithTag("csv_list").performScrollToNode(hasText("Перевірка UI", substring = true))
        compose.onNodeWithText("Перевірка UI", substring = true).assertIsDisplayed()
        assertEquals(81, vm.files.value.getValue(FileFormat.CSV).records.single().socPercent)
        assertTrue(store.file(FileFormat.CSV).readText().contains("Перевірка UI"))
    }

    @Test fun analytics_chipsUpdateQuery_andSortArrowToggles() {
        var lastPeriod: Period? = null
        compose.setContent {
            var q by remember { mutableStateOf(RecordQuery()) }
            BatteryStorageTheme(dynamicColor = false) {
                AdvancedAnalyticsContent(AnalyticsState(), q, FileFormat.JSON, LoadResult(FileFormat.JSON),
                    AnalyticsActions(
                        onSource = {}, onPeriod = { lastPeriod = it; q = q.copy(period = it) }, onType = {}, onStatus = {},
                        onSort = { s -> q = if (q.sort == s) q.copy(ascending = !q.ascending) else q.copy(sort = s) },
                        onDemo = {}, onExport = {}, onImport = {}
                    ))
            }
        }
        compose.onNodeWithTag("period_DAY").performClick()
        assertEquals(Period.DAY, lastPeriod)
        compose.onNodeWithTag("sort_POWER").performClick()
        compose.onNodeWithText("Потужність ↓").assertIsDisplayed()
        compose.onNodeWithTag("sort_POWER").performClick()
        compose.onNodeWithText("Потужність ↑").assertIsDisplayed()
        compose.onNodeWithTag("demo_adv").assertIsDisplayed()                         // порожній файл → пропозиція демо-даних
    }

    // ---------------- №23: перейменування ----------------

    @Test fun renameDialog_blocksInvalidNames() {
        var saved: String? = null
        // Вміст діалогу перевіряється без вікна Dialog (Robolectric не обробляє окремі вікна діалогів у Compose)
        compose.setContent { BatteryStorageTheme(dynamicColor = false) { RenameForm("Паспорт", {}) { saved = it } } }
        compose.onNodeWithTag("rename_field").performTextReplacement("bad:name")
        compose.onNodeWithTag("rename_ok").assertIsNotEnabled()
        compose.onNodeWithText("Недопустимі символи", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("rename_field").performTextReplacement("Паспорт BESS 2026")
        compose.onNodeWithTag("rename_ok").assertIsEnabled().performClick()
        assertEquals("Паспорт BESS 2026", saved)
    }

    @Test fun stationMedia_renameButtonOpensDialog_andDeleteCallsBack() {
        val items = listOf(
            MediaItem("a1", 1, MediaKind.PDF, "Паспорт станції", "p.pdf", "application/pdf", 120_000, 120_000, 1_796_000_000_000L, pages = 4),
            MediaItem("a2", 1, MediaKind.PHOTO, "Фасад", "f.jpg", "image/jpeg", 300_000, 2_100_000, 1_796_000_100_000L, 1600, 1200)
        )
        var deleted: String? = null
        compose.setContent {
            BatteryStorageTheme(dynamicColor = false) {
                AdvancedMediaContent(items, MediaFilter(), 1,
                    MediaActions({}, {}, {}, {}, { _, _ -> }, { deleted = it }, {}, {}, {})) { _, _ -> }
            }
        }
        compose.onNodeWithText("Паспорт станції").assertIsDisplayed()
        compose.onNodeWithText("4 стор.", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("rename_Фасад").assertIsDisplayed()
        compose.onNodeWithTag("station_media").performScrollToNode(hasTestTag("media_Паспорт станції"))
        compose.onAllNodes(hasText("✕"))[0].performClick()
        assertEquals("a1", deleted)
    }

    // ---------------- №21 ДЗ ----------------

    @Test fun essLive_cardExpandsAndCommandsAreSent() {
        val state = EssLiveSim.initial()
        val idle = state.stations.first { it.status == StationStatus.IDLE }
        var command: Pair<Int, StationStatus>? = null
        compose.setContent {
            var sel by remember { mutableStateOf<Int?>(null) }
            BatteryStorageTheme(dynamicColor = false) {
                EssLiveContent(state, sel, { sel = if (sel == it) null else it }) { id, s -> command = id to s }
            }
        }
        compose.onNodeWithTag("ess_live").performScrollToNode(hasTestTag("live_${idle.id}"))
        compose.onNodeWithTag("live_${idle.id}").performClick()
        compose.onNodeWithText("Розряд").assertIsDisplayed().performClick()
        assertEquals(idle.id to StationStatus.DISCHARGING, command)
        compose.onNodeWithText("Станція не обмінюється енергією").assertIsDisplayed()
    }

    // ---------------- №26 ----------------

    @Test fun resources_basicShowsValues_advancedCardsExpand_andControlsCallBack() {
        val snap = FakeSnapshots.snapshot(cpu = 35f, mem = 62f, battery = 78f)
        var paused = 0
        var theme: ThemeMode? = null
        compose.setContent {
            var tab by remember { mutableStateOf(0) }
            BatteryStorageTheme(dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.TextButton({ tab = 1 }) { androidx.compose.material3.Text("next") }
                    if (tab == 0) BasicResourceContent(snap)
                    else AdvancedResourceContent(snap, ResourceHistory().add(snap).add(snap), UiSettings(), true, 1000,
                        ResourceActions({ theme = it }, {}, {}, {}, { paused++ }))
                }
            }
        }
        compose.onNodeWithText("Процесор (CPU)").assertIsDisplayed()
        compose.onNodeWithText("35 %", substring = true).assertIsDisplayed()
        compose.onNodeWithText("78 %", substring = true).assertIsDisplayed()
        compose.onNodeWithText("next").performClick()
        compose.onNodeWithTag("toggle_monitor").performClick()
        assertEquals(1, paused)
        compose.onNodeWithText("Темна").performClick()
        assertEquals(ThemeMode.DARK, theme)
        compose.onNodeWithTag("res_CPU").performClick()
        compose.onNodeWithText("Ядер: 8", substring = true).assertIsDisplayed()
    }

    // ---------------- №24 / №27 ----------------

    @Test fun pdfGenerationCard_showsProgressAndCancels() {
        var cancelled = false
        compose.setContent {
            BatteryStorageTheme(dynamicColor = false) {
                GenerationCard(GenState.Running(ReportLevel.MEDIUM, 0.4f, "Графіки"), ReportLevel.MEDIUM, {}, { cancelled = true })
            }
        }
        compose.onNodeWithText("Генерація: Графіки").assertIsDisplayed()
        compose.onNodeWithTag("pdf_progress").assertIsDisplayed()
        compose.onNodeWithText("Скасувати").performClick()
        assertTrue(cancelled)
    }

    @Test fun releaseChecks_summaryReflectsResults() {
        val results = listOf(CheckResult("CSV", true, "ok", 3), CheckResult("JSON", true, "ok", 5), CheckResult("PDF", false, "IOException", 9))
        compose.setContent { BatteryStorageTheme(dynamicColor = false) { ReleaseCheckContent(results, false) {} } }
        compose.onNodeWithTag("checks_summary").assertIsDisplayed()
        compose.onNodeWithText("Пройдено 2 з 3").assertIsDisplayed()
        compose.onNodeWithText("✘ PDF — IOException (9 мс)").assertIsDisplayed()
    }
}
