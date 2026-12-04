package com.example.batterystorage.rgr.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.batterystorage.MainMenuScreen
import com.example.batterystorage.rgr.data.local.EssDatabase
import com.example.batterystorage.rgr.data.remote.EssApi
import com.example.batterystorage.rgr.data.repository.EssRepositoryImpl
import com.example.batterystorage.rgr.data.repository.SimulatedEssEngine
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.data.repository.TelemetrySyncRepository
import com.example.batterystorage.rgr.domain.BatteryPhysics
import com.example.batterystorage.rgr.domain.EssAnalytics
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.ui.EssChrome
import com.example.batterystorage.rgr.ui.EssRoute
import com.example.batterystorage.rgr.ui.alarms.AlarmTab
import com.example.batterystorage.rgr.ui.alarms.AlarmsContent
import com.example.batterystorage.rgr.ui.alarms.AlarmsUiState
import com.example.batterystorage.rgr.ui.alarms.SyncUiState
import com.example.batterystorage.rgr.ui.analytics.AnalyticsContent
import com.example.batterystorage.rgr.ui.analytics.AnalyticsPeriod
import com.example.batterystorage.rgr.ui.analytics.AnalyticsViewModel
import com.example.batterystorage.rgr.ui.components.countUk
import com.example.batterystorage.rgr.ui.control.ControlContent
import com.example.batterystorage.rgr.ui.control.ControlViewModel.Companion.toForm
import com.example.batterystorage.rgr.ui.dashboard.DashboardContent
import com.example.batterystorage.rgr.ui.dashboard.DashboardViewModel
import com.example.batterystorage.rgr.ui.history.HistoryContent
import com.example.batterystorage.rgr.ui.history.HistoryFilter
import com.example.batterystorage.rgr.ui.history.HistoryPeriod
import com.example.batterystorage.rgr.ui.history.HistoryUiState
import com.example.batterystorage.rgr.ui.history.HistoryViewModel
import com.example.batterystorage.rgr.ui.history.RecordFilter
import com.example.batterystorage.rgr.ui.unit.UnitDetailContent
import com.example.batterystorage.rgr.ui.unit.UnitDetailUiState
import com.example.batterystorage.rgr.ui.unit.UnitDetailViewModel
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import com.example.batterystorage.ui.theme.LoginScreen
import com.example.batterystorage.rgr.settings.ProductSettings
import com.example.batterystorage.rgr.sites.SiteCatalog
import com.example.batterystorage.rgr.ui.settings.SettingsContent
import com.example.batterystorage.rgr.ui.sites.SiteFilter
import com.example.batterystorage.rgr.ui.sites.SiteItem
import com.example.batterystorage.rgr.ui.sites.SitesContent
import com.example.batterystorage.rgr.ui.sites.SitesUiState
import com.example.batterystorage.rgr.ui.sites.SitesViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

/**
 * Знімки екранів РГР. Дані не намальовані вручну: рушій моделювання генерує
 * 48 год історії в базу Room (у пам'яті), після чого виконується 90 тактів
 * «наживо», а стани екранів будуються з репозиторію так само, як у ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class EssScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val out = "build/rgrshots"
    private lateinit var db: EssDatabase
    private lateinit var repo: EssRepositoryImpl
    private lateinit var engine: SimulatedEssEngine

    private val now: Long = run {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv"))
        Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 17, 52, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), EssDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = EssRepositoryImpl(db)
        engine = SimulatedEssEngine(repo, CoroutineScope(Job()), now = { now }, seedHours = 48, seedStepMinutes = 5)
        engine.initialize()
        repeat(90) { engine.tick() }
    }

    @After
    fun tearDown() = db.close()

    private val clock get() = engine.snapshot.value!!.timestamp

    private fun shot(name: String, route: EssRoute, title: String = "СНЕ · ${route.title}", scroll: Pair<String, Int>? = null, content: @Composable () -> Unit) {
        val unack = runBlocking { repo.observeUnacknowledgedCount().first() }
        compose.setContent {
            EssChrome(title, route.route, unack, {}, {}) { padding ->
                Box(Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        scroll?.let { (tag, index) -> compose.onNodeWithTag(tag).performScrollToIndex(index); compose.waitForIdle() }
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    private fun dashboardState() = runBlocking {
        val samples = repo.observeSamples(clock - 3_600_000L, Long.MAX_VALUE).first().takeLast(60)
        DashboardViewModel.build(
            engine.snapshot.value, engine.settings.value, repo.getUnits(), repo.observeActiveAlarms().first(), true,
            Pair(samples.map { it.averageSoc.toFloat() }, samples.map { it.gridKw.toFloat() })
        )
    }

    @Test
    fun s01_menu() {
        compose.setContent {
            BatteryStorageTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    MainMenuScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/15_dev_menu.png")
    }

    @Test
    fun s02_dashboard() = shot("02_dashboard", EssRoute.Dashboard) { DashboardContent(dashboardState(), engine.settings.value) }

    @Test
    fun s03_dashboard_units() = shot("03_dashboard_units", EssRoute.Dashboard, scroll = "dashboard" to 4) {
        DashboardContent(dashboardState(), engine.settings.value)
    }

    private fun historyState(unit: Int?, period: HistoryPeriod, records: RecordFilter) = runBlocking {
        val from = clock - period.hours * 3_600_000L
        HistoryUiState(
            loading = false,
            filter = HistoryFilter(unit, period, records, clock),
            units = repo.getUnits(),
            rows = HistoryViewModel.applyRecordFilter(repo.observeTelemetry(unit, from, Long.MAX_VALUE, 300).first(), records),
            stats = repo.observeTelemetryStats(unit, from, Long.MAX_VALUE).first()
        )
    }

    @Test
    fun s04_history() = shot("04_history", EssRoute.History) { HistoryContent(historyState(null, HistoryPeriod.H6, RecordFilter.ALL)) }

    @Test
    fun s05_history_unit3() = shot("05_history_unit3", EssRoute.History) {
        HistoryContent(historyState(3, HistoryPeriod.H48, RecordFilter.ANOMALIES))
    }

    private fun analyticsState(period: AnalyticsPeriod) = runBlocking {
        AnalyticsViewModel.compute(repo.observeSamples(clock - period.hours * 3_600_000L, Long.MAX_VALUE).first(), repo.getUnits(), period)
    }

    @Test
    fun s06_analytics() = shot("06_analytics", EssRoute.Analytics) { AnalyticsContent(analyticsState(AnalyticsPeriod.H24), engine.settings.value) }

    @Test
    fun s07_analytics_charts() = shot("07_analytics_charts", EssRoute.Analytics, scroll = "analytics" to 2) {
        AnalyticsContent(analyticsState(AnalyticsPeriod.H48), engine.settings.value)
    }

    @Test
    fun s08_control() = runBlocking {
        engine.applySettings(engine.settings.value.copy(mode = OperatingMode.TIME_OF_USE), "Оператор: За тарифом")
        engine.applySettings(engine.settings.value.copy(mode = OperatingMode.PEAK_SHAVING, peakThresholdKw = 320.0), "Оператор: Зрізання піків")
        val commands = repo.observeCommands(20).first()
        val units = repo.getUnits()
        shot("08_control", EssRoute.Control) { ControlContent(engine.settings.value.toForm(), engine.settings.value, commands, units) }
    }

    @Test
    fun s09_control_errors() = runBlocking {
        val units = repo.getUnits()
        val form = engine.settings.value.toForm().copy(
            mode = OperatingMode.DISCHARGE, manualPower = "650", socMin = "45", dirty = true,
            errors = mapOf("manualPowerKw" to "Не більше 400 кВт (межа перетворювача)", "socMin" to "Мінімальний SoC: від 5 до 40 %")
        )
        shot("09_control_errors", EssRoute.Control, scroll = "control" to 1) { ControlContent(form, engine.settings.value, emptyList(), units) }
    }

    @Test
    fun s10_alarms() = runBlocking {
        val state = AlarmsUiState(
            tab = AlarmTab.ACTIVE, alarms = repo.observeActiveAlarms().first(),
            unacknowledged = repo.observeUnacknowledgedCount().first(),
            sync = SyncUiState(pending = repo.observeUnsyncedCount().first())
        )
        shot("10_alarms", EssRoute.Alarms) { AlarmsContent(state) }
    }

    @Test
    fun s11_alarms_history_sync() = runBlocking {
        // Реальний обмін через Retrofit із MockWebServer у ролі сервера моніторингу
        val server = MockWebServer().apply { start() }
        repeat(3) { server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":101}""")) }
        val result = TelemetrySyncRepository(EssApi.create(server.url("/").toString()), db.telemetryDao(), baseDelayMs = 1).syncPending()
        server.shutdown()
        repo.acknowledgeAll(clock)
        val msg = (result as SyncResult.Success).let {
            "Вивантажено ${countUk(it.uploaded, "запис", "записи", "записів")} (${countUk(it.batches, "пакет", "пакети", "пакетів")})"
        }
        val state = AlarmsUiState(
            tab = AlarmTab.HISTORY, alarms = repo.observeAlarmHistory(200).first(),
            unacknowledged = 0, sync = SyncUiState(pending = repo.observeUnsyncedCount().first(), lastMessage = msg)
        )
        shot("11_alarms_history_sync", EssRoute.Alarms) { AlarmsContent(state) }
    }

    @Test
    fun s12_unit_detail() = runBlocking {
        val unit = repo.getUnits().first { it.id == 3 }
        val latest = engine.snapshot.value!!.units.first { it.unitId == 3 }
        val from = clock - 24 * 3_600_000L
        val history = repo.observeTelemetry(3, from, Long.MAX_VALUE, 2880).first()
        val state = UnitDetailUiState(
            unit, latest, BatteryPhysics.cRate(latest.powerKw, unit), BatteryPhysics.cellOcv(latest.soc),
            EssAnalytics.cyclesToEndOfLife(unit.stateOfHealth),
            UnitDetailViewModel.thin(history.reversed(), 160), repo.observeTelemetryStats(3, from, Long.MAX_VALUE).first()
        )
        shot("12_unit_detail", EssRoute.Dashboard, title = "Стійка 3") { UnitDetailContent(state) }
    }

    @Test
    fun s13_sites() = runBlocking {
        val live = repo.lastAverageSoc()
        val items = SitesViewModel.apply(
            SiteCatalog.all().map { s ->
                val soc = if (s.primary) live else s.initialSoc.takeIf { s.monitored }
                SiteItem(s, soc, s.primary, SitesViewModel.haversineKm(50.4501, 30.5234, s.latitude, s.longitude))
            }, "", SiteFilter.ALL, false
        )
        compose.setContent { SitesContent(SitesUiState(loading = false, items = items, hasLocation = true), "Липовий Максим") }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/13_sites.png")
    }

    @Test
    fun s14_settings() {
        compose.setContent {
            SettingsContent(ProductSettings(notificationsEnabled = true, backgroundSyncEnabled = true, syncIntervalMinutes = 30),
                "Липовий Максим", "maksym.lypovyi@example.com")
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/14_settings.png")
    }

    @Test
    fun s00_login() {
        compose.setContent { BatteryStorageTheme(darkTheme = false, dynamicColor = false) { LoginScreen(onLoginSuccess = {}) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/00_login.png")
    }
}
