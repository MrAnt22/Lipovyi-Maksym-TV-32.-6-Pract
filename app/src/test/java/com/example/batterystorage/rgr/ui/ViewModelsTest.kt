package com.example.batterystorage.rgr.ui

import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.domain.AlarmType
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.domain.SystemSample
import com.example.batterystorage.rgr.ui.alarms.AlarmTab
import com.example.batterystorage.rgr.ui.alarms.AlarmsViewModel
import com.example.batterystorage.rgr.ui.analytics.AnalyticsPeriod
import com.example.batterystorage.rgr.ui.analytics.AnalyticsViewModel
import com.example.batterystorage.rgr.ui.control.ControlViewModel
import com.example.batterystorage.rgr.ui.dashboard.DashboardViewModel
import com.example.batterystorage.rgr.ui.history.HistoryPeriod
import com.example.batterystorage.rgr.ui.history.HistoryViewModel
import com.example.batterystorage.rgr.ui.history.RecordFilter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/** Юніт-тести ViewModel із фейковими репозиторієм і рушієм (без Android і без бази). */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val units = EssSimulator.DEFAULT_UNITS
    private val utc = TimeZone.getTimeZone("UTC")
    private val t0 = 1_796_000_000_000L

    private fun snapshot(at: Long = t0, settings: ControlSettings = ControlSettings()) =
        EssSimulator(units, timeZone = utc).step(at, 1 / 60.0, settings)

    private fun alarm(id: Long, sev: Severity, cleared: Long? = null, ack: Long? = null) =
        Alarm(id, AlarmType.OVER_TEMPERATURE, sev, 1, "тривога $id", t0, cleared, ack)

    // ---------------- Dashboard ----------------

    @Test
    fun dashboardShowsLoadingUntilFirstSnapshotThenAggregates() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        val engine = FakeEngine()
        repo.alarms.value = listOf(alarm(1, Severity.CRITICAL), alarm(2, Severity.WARNING, cleared = t0, ack = t0))
        val vm = DashboardViewModel(engine, repo)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(vm.uiState.value.loading)

        val snap = snapshot()
        engine.snapshot.value = snap
        advanceUntilIdle()
        val s = vm.uiState.value
        assertFalse(s.loading)
        assertEquals(snap.averageSoc, s.averageSoc, 1e-9)
        assertEquals(snap.gridKw, s.gridKw, 1e-9)
        assertEquals(4, s.units.size)
        assertEquals(1, s.activeAlarms)      // друга — закрита й підтверджена
        assertEquals(1, s.criticalAlarms)
        assertEquals(1, s.socTrend.size)
    }

    @Test
    fun dashboardTrendIsSlidingWindow() = runTest(main.dispatcher) {
        val engine = FakeEngine()
        val vm = DashboardViewModel(engine, FakeEssRepository(units))
        backgroundScope.launch { vm.uiState.collect {} }
        repeat(DashboardViewModel.TREND_SIZE + 15) {
            engine.snapshot.value = snapshot(t0 + it * 60_000L)
            advanceUntilIdle()
        }
        assertEquals(DashboardViewModel.TREND_SIZE, vm.uiState.value.socTrend.size)
    }

    // ---------------- History ----------------

    @Test
    fun historyFiltersByUnitAndAnomalies() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        val hot = snapshot().units.map { if (it.unitId == 3) it.copy(temperature = 41.0) else it }
        repo.telemetry.value = hot
        val vm = HistoryViewModel(repo, clock = { t0 })
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.rows.size)

        vm.selectUnit(3); advanceUntilIdle()
        assertEquals(listOf(3), vm.uiState.value.rows.map { it.unitId })
        assertEquals(3, repo.lastTelemetryQuery!!.first)

        vm.selectUnit(null); vm.selectRecords(RecordFilter.ANOMALIES); advanceUntilIdle()
        assertEquals(listOf(3), vm.uiState.value.rows.map { it.unitId })

        vm.selectPeriod(HistoryPeriod.H48); advanceUntilIdle()
        assertEquals(t0 - 48 * 3_600_000L, repo.lastTelemetryQuery!!.second)
        assertEquals(4, vm.uiState.value.stats!!.count)
    }

    // ---------------- Analytics ----------------

    @Test
    fun analyticsComputesKpiAndTogglesSeries() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        repo.samples.value = (0..48).map { i ->
            val ess = if (i < 24) 100.0 else -90.0
            SystemSample(t0 - (48 - i) * 1_800_000L, 300.0, ess, 300.0 + ess, 50.0, 30.0, OperatingMode.PEAK_SHAVING)
        }
        val vm = AnalyticsViewModel(repo, clock = { t0 }, computeDispatcher = main.dispatcher)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value
        assertFalse(s.loading)
        assertEquals(1200.0, s.kpi.energyChargedKwh, 1e-6)  // 24 інтервали × 0,5 год × 100 кВт
        assertEquals(4, s.health.size)
        assertTrue(s.showGrid)
        vm.toggleGrid(); advanceUntilIdle()
        assertFalse(vm.uiState.value.showGrid)
        vm.selectPeriod(AnalyticsPeriod.D7); advanceUntilIdle()
        assertEquals(AnalyticsPeriod.D7, vm.uiState.value.period)
    }

    // ---------------- Control ----------------

    @Test
    fun controlRejectsInvalidInputAndKeepsSettings() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        val engine = FakeEngine(repo)
        val vm = ControlViewModel(engine, repo)
        vm.setManualPower("abc")
        vm.setSocMin("40"); vm.setSocMax("60")
        vm.apply(); advanceUntilIdle()
        assertEquals("Введіть число", vm.form.value.errors[SettingsValidator.FIELD_MANUAL])
        assertEquals(ControlSettings(), engine.settings.value)

        vm.setManualPower("100"); vm.apply(); advanceUntilIdle()
        assertNotNull(vm.form.value.errors[SettingsValidator.FIELD_SOC_MAX]) // вікно SoC < 30 п. п.
        assertTrue(repo.commands.value.isEmpty())
    }

    @Test
    fun controlAppliesValidCommandAndLogsIt() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        val engine = FakeEngine(repo)
        val vm = ControlViewModel(engine, repo)
        backgroundScope.launch { vm.commands.collect {} }
        vm.selectMode(OperatingMode.TIME_OF_USE)
        vm.setPeakThreshold("280,5")
        assertTrue(vm.form.value.dirty)
        vm.apply(); advanceUntilIdle()
        assertEquals(OperatingMode.TIME_OF_USE, engine.settings.value.mode)
        assertEquals(280.5, engine.settings.value.peakThresholdKw, 1e-9)
        assertFalse(vm.form.value.dirty)
        assertTrue(vm.form.value.message!!.contains("За тарифом"))
        assertEquals(1, vm.commands.value.size)

        vm.setUnitEnabled(3, false); advanceUntilIdle()
        assertEquals(listOf(3 to false), engine.enabledCalls)
    }

    // ---------------- Alarms ----------------

    @Test
    fun alarmsTabsSeverityFilterAndAcknowledge() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units)
        repo.alarms.value = listOf(alarm(1, Severity.CRITICAL), alarm(2, Severity.WARNING), alarm(3, Severity.WARNING, cleared = 1, ack = 2))
        val vm = AlarmsViewModel(repo, FakeSync(), clock = { t0 })
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.alarms.map { it.id })
        assertEquals(2, vm.uiState.value.unacknowledged)

        vm.selectSeverity(Severity.CRITICAL); advanceUntilIdle()
        assertEquals(listOf(1L), vm.uiState.value.alarms.map { it.id })

        vm.selectSeverity(Severity.INFO); vm.selectTab(AlarmTab.HISTORY); advanceUntilIdle()
        assertEquals(3, vm.uiState.value.alarms.size)

        vm.acknowledge(1); advanceUntilIdle()
        assertEquals(t0, repo.alarms.value.first { it.id == 1L }.acknowledgedAt)
        vm.acknowledgeAll(); advanceUntilIdle()
        assertEquals(0, vm.uiState.value.unacknowledged)
    }

    @Test
    fun syncReportsSuccessAndFailure() = runTest(main.dispatcher) {
        val repo = FakeEssRepository(units).apply { unsynced.value = 480 }
        val sync = FakeSync(SyncResult.Success(480, 2))
        val vm = AlarmsViewModel(repo, sync, clock = { t0 })
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(480, vm.uiState.value.sync.pending)

        vm.syncNow(); advanceUntilIdle()
        assertFalse(vm.uiState.value.sync.inProgress)
        assertEquals("Вивантажено 480 записів (2 пакети)", vm.uiState.value.sync.lastMessage)
        assertFalse(vm.uiState.value.sync.lastError)

        sync.result = SyncResult.Failure("Помилка 400: некоректний запит", 0, 1)
        vm.syncNow(); advanceUntilIdle()
        assertTrue(vm.uiState.value.sync.lastError)
        assertEquals(2, sync.calls)
        assertNotNull("час останньої успішної синхронізації зберігається", vm.uiState.value.sync.lastSyncAt)
    }
}
