package com.example.batterystorage.rgr.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasTestTag
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.di.EssContainer
import com.example.batterystorage.rgr.domain.AlarmType
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.ui.alarms.AlarmsContent
import com.example.batterystorage.rgr.ui.alarms.AlarmsUiState
import com.example.batterystorage.rgr.ui.components.EssTheme
import com.example.batterystorage.rgr.ui.control.ControlActions
import com.example.batterystorage.rgr.ui.control.ControlContent
import com.example.batterystorage.rgr.ui.control.ControlViewModel
import com.example.batterystorage.rgr.ui.dashboard.DashboardContent
import com.example.batterystorage.rgr.ui.dashboard.DashboardViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/** UI-тести Compose у Robolectric: відображення, введення, натискання і навігація. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class EssUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val units = EssSimulator.DEFAULT_UNITS
    private val t0 = 1_796_000_000_000L
    private fun snapshot() = EssSimulator(units, timeZone = TimeZone.getTimeZone("UTC")).step(t0, 1 / 60.0, ControlSettings())

    @Test
    fun dashboardDisplaysStateAndReportsUnitClick() {
        val state = DashboardViewModel.build(snapshot(), ControlSettings(), units, emptyList(), true, Pair(emptyList(), emptyList()))
        var clicked = -1
        compose.setContent { EssTheme { DashboardContent(state, ControlSettings(), onUnitClick = { clicked = it }) } }
        compose.onNodeWithText("середній SoC").assertIsDisplayed()
        compose.onNodeWithText("Режим: Зрізання піків").assertIsDisplayed()
        compose.onNodeWithTag("dashboard").performScrollToNode(hasTestTag("unit_3"))
        compose.onNodeWithTag("unit_3").performClick()
        assertEquals(3, clicked)
    }

    @Test
    fun controlFormShowsValidationErrorAndAppliesCommand() {
        val repo = FakeEssRepository(units)
        val engine = FakeEngine(repo)
        val vm = ControlViewModel(engine, repo)
        compose.setContent {
            val form by vm.form.collectAsStateWithLifecycle()
            val applied by vm.applied.collectAsStateWithLifecycle()
            EssTheme {
                ControlContent(form, applied, emptyList(), units, ControlActions(
                    onMode = vm::selectMode, onManual = vm::setManualPower, onThreshold = vm::setPeakThreshold,
                    onSocMin = vm::setSocMin, onSocMax = vm::setSocMax, onApply = vm::apply, onReset = vm::reset
                ))
            }
        }
        compose.onNodeWithTag("apply").assertIsNotEnabled()
        compose.onNodeWithTag("field_threshold").performTextReplacement("10")
        compose.onNodeWithTag("apply").assertIsEnabled().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Поріг — щонайменше 50 кВт").assertIsDisplayed()
        assertEquals(ControlSettings(), engine.settings.value)

        compose.onNodeWithTag("field_threshold").performTextReplacement("300")
        compose.onNodeWithTag("mode_DISCHARGE").performClick()
        compose.onNodeWithTag("apply").performClick()
        compose.waitForIdle()
        assertEquals(OperatingMode.DISCHARGE, engine.settings.value.mode)
        compose.onNodeWithTag("message").assertIsDisplayed()
    }

    @Test
    fun alarmAcknowledgeButtonInvokesCallback() {
        val alarm = Alarm(7, AlarmType.CELL_IMBALANCE, Severity.WARNING, 3, "Стійка 3: розкид 48 мВ", t0, null, null)
        var acked = -1L
        compose.setContent { EssTheme { AlarmsContent(AlarmsUiState(alarms = listOf(alarm), unacknowledged = 1), onAcknowledge = { acked = it }) } }
        compose.onNodeWithText("Стійка 3: розкид 48 мВ").assertIsDisplayed()
        compose.onNodeWithTag("ack_7").performClick()
        assertEquals(7L, acked)
    }

    @Test
    fun navigationBetweenTabsAndToUnitDetail() {
        val repo = FakeEssRepository(units)
        val engine = FakeEngine(repo).apply { snapshot.value = snapshot() }
        repo.telemetry.value = engine.snapshot.value!!.units
        val container = EssContainer(repo, FakeSync(), engine)
        compose.setContent { EssApp(container, onExit = {}, startRunning = false) }
        compose.onNodeWithText("СНЕ · Огляд").assertIsDisplayed()

        compose.onNodeWithTag("tab_ess_control").performClick()
        compose.onNodeWithText("СНЕ · Керування").assertIsDisplayed()
        compose.onNodeWithText("Режим роботи").assertIsDisplayed()

        compose.onNodeWithTag("tab_ess_dashboard").performClick()
        compose.onNodeWithTag("dashboard").performScrollToNode(hasTestTag("unit_2"))
        compose.onNodeWithTag("unit_2").performClick()
        compose.onNodeWithText("Стійка 2").assertIsDisplayed()
        compose.onNodeWithTag("unit_detail").assertIsDisplayed()

        compose.onNodeWithTag("back").performClick()
        compose.onNodeWithText("СНЕ · Огляд").assertIsDisplayed()
    }
}
