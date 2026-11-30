package com.example.batterystorage.practice5.screenshots

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.batterystorage.practice5.charts.AdvancedChartContent
import com.example.batterystorage.practice5.charts.BarGrouping
import com.example.batterystorage.practice5.charts.BasicChartContent
import com.example.batterystorage.practice5.charts.ChartInterval
import com.example.batterystorage.practice5.charts.CombinedState
import com.example.batterystorage.practice5.charts.EnergyPoint
import com.example.batterystorage.practice5.charts.EnergyRepository
import com.example.batterystorage.practice5.charts.MediumChartContent
import com.example.batterystorage.practice5.charts.SeriesStats
import com.example.batterystorage.practice5.components.AdvancedComponentContent
import com.example.batterystorage.practice5.components.BasicComponentContent
import com.example.batterystorage.practice5.components.COMPONENT_PALETTE
import com.example.batterystorage.practice5.components.MediumComponentContent
import com.example.batterystorage.practice5.components.PlotSource
import com.example.batterystorage.practice5.components.ScopeStyle
import com.example.batterystorage.practice5.notifications.AdvancedNotificationsContent
import com.example.batterystorage.practice5.notifications.AlertActionReceiver
import com.example.batterystorage.practice5.notifications.AlertStatus
import com.example.batterystorage.practice5.notifications.AlertStore
import com.example.batterystorage.practice5.notifications.BasicNotificationsContent
import com.example.batterystorage.practice5.notifications.LogEntry
import com.example.batterystorage.practice5.notifications.MediumNotificationsContent
import com.example.batterystorage.practice5.notifications.NotifCategory
import com.example.batterystorage.practice5.notifications.NotificationHelper
import com.example.batterystorage.practice5.notifications.NotificationLog
import com.example.batterystorage.practice5.notifications.NotificationPrefs
import com.example.batterystorage.practice5.notifications.ScheduledItem
import com.example.batterystorage.practice5.notifications.ScheduledNotificationWorker
import com.example.batterystorage.practice5.sensors.AdvancedPanelContent
import com.example.batterystorage.practice5.sensors.BasicSensorContent
import com.example.batterystorage.practice5.sensors.BasicSensorState
import com.example.batterystorage.practice5.sensors.MediumSensorContent
import com.example.batterystorage.practice5.sensors.RangeFilter
import com.example.batterystorage.practice5.sensors.SensorGroup
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorMonitorViewModel
import com.example.batterystorage.practice5.sensors.SensorReading
import com.example.batterystorage.practice5.sensors.SortMode
import com.example.batterystorage.practice5.sensors.Vec3
import com.example.batterystorage.practice5.ui.LevelScaffold
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import kotlin.random.Random

/**
 * Знімки екранів практичної №5 та перевірка сповіщень у Robolectric.
 * Показники сенсорів задаються імітацією (у Robolectric немає фізичних датчиків).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class Practice5ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val out = "build/p5shots"
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val base: Long = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 30, 14, 32, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun shot(name: String, title: String, level: Int, content: @Composable () -> Unit) {
        compose.setContent {
            BatteryStorageTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    LevelScaffold(title, {}, initialLevel = level) { content() }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$out/$name.png")
    }

    // ---------------- №17 ----------------
    private val temps = listOf(33.4f, 33.6f, 33.9f, 34.1f, 34.0f, 34.4f, 34.7f, 35.1f, 35.0f, 35.3f, 35.8f, 36.1f)

    @Test
    fun p17_basic() {
        val hist = temps.mapIndexed { i, v -> SensorReading(SensorKind.BATTERY_TEMPERATURE, v, base + i * 1000L) }.reversed()
        shot("17_1_basic", "ПЗ №17 · Сенсори накопичувача", 0) {
            BasicSensorContent(BasicSensorState(running = true, history = hist, rejected = 1)) {}
        }
    }

    private fun latest(t: Long = base + 20_000) = mapOf(
        SensorKind.BATTERY_TEMPERATURE to SensorReading(SensorKind.BATTERY_TEMPERATURE, 41.6f, t),
        SensorKind.BATTERY_VOLTAGE to SensorReading(SensorKind.BATTERY_VOLTAGE, 4.21f, t),
        SensorKind.BATTERY_CURRENT to SensorReading(SensorKind.BATTERY_CURRENT, 1240f, t),
        SensorKind.BATTERY_LEVEL to SensorReading(SensorKind.BATTERY_LEVEL, 78f, t),
        SensorKind.LIGHT to SensorReading(SensorKind.LIGHT, 412f, t),
        SensorKind.ACCELERATION to SensorReading(SensorKind.ACCELERATION, 9.86f, t),
        SensorKind.GYROSCOPE to SensorReading(SensorKind.GYROSCOPE, 0.12f, t)
    )

    private fun history(): Map<SensorKind, List<Float>> {
        val r = Random(3)
        return mapOf(
            SensorKind.BATTERY_TEMPERATURE to (0 until 30).map { 38f + it * 0.12f + r.nextFloat() * 0.3f },
            SensorKind.BATTERY_VOLTAGE to (0 until 30).map { 4.12f + it * 0.003f + r.nextFloat() * 0.01f },
            SensorKind.BATTERY_CURRENT to (0 until 30).map { 1150f + r.nextFloat() * 180f },
            SensorKind.BATTERY_LEVEL to (0 until 30).map { 74f + it / 8 },
            SensorKind.LIGHT to (0 until 30).map { 380f + r.nextFloat() * 70f },
            SensorKind.ACCELERATION to (0 until 30).map { 9.81f + (r.nextFloat() - 0.5f) * 0.6f },
            SensorKind.GYROSCOPE to (0 until 30).map { r.nextFloat() * 0.3f }
        )
    }

    @Test
    fun p17_medium() = shot("17_2_medium", "ПЗ №17 · Сенсори накопичувача", 1) {
        MediumSensorContent(SensorKind.entries, latest(), history())
    }

    private fun log(): List<SensorReading> {
        val r = Random(5)
        return (0 until 12).flatMap { i ->
            val t = base + i * 1000L
            listOf(
                SensorReading(SensorKind.BATTERY_TEMPERATURE, 39.8f + i * 0.17f, t),
                SensorReading(SensorKind.BATTERY_VOLTAGE, 4.18f + i * 0.003f, t + 100),
                SensorReading(SensorKind.BATTERY_CURRENT, 1150f + r.nextFloat() * 150f, t + 200),
                SensorReading(SensorKind.LIGHT, 400f + r.nextFloat() * 30f, t + 300),
                SensorReading(SensorKind.ACCELERATION, 9.81f + (r.nextFloat() - 0.5f) * 0.4f + if (i == 7) 4.5f else 0f, t + 400)
            )
        }.sortedByDescending { it.timestamp }
    }

    @Test
    @Config(qualifiers = "w393dp-h1250dp-xhdpi")
    fun p17_advanced() {
        val state = SensorMonitorViewModel.buildPanel(
            SensorKind.entries, SensorKind.entries.toSet() - SensorKind.GYROSCOPE,
            SensorKind.entries.associateWith { it.defaultThreshold }, latest(),
            null, RangeFilter.ALL, SortMode.TIME, log()
        )
        shot("17_3_advanced", "ПЗ №17 · Сенсори накопичувача", 2) {
            AdvancedPanelContent(state, {}, { _, _ -> }, {}, {}, {}, {}, initiallyShowThresholds = true)
        }
    }

    @Test
    @Config(qualifiers = "w393dp-h1150dp-xhdpi")
    fun p17_advanced_filtered() {
        val thresholds = SensorKind.entries.associateWith { it.defaultThreshold } + (SensorKind.BATTERY_TEMPERATURE to 40.5f)
        val state = SensorMonitorViewModel.buildPanel(
            SensorKind.entries, SensorKind.entries.toSet(), thresholds, latest(),
            SensorGroup.BATTERY, RangeFilter.EXCEEDED, SortMode.VALUE, log()
        )
        shot("17_4_advanced_filter", "ПЗ №17 · Сенсори накопичувача", 2) {
            AdvancedPanelContent(state, {}, { _, _ -> }, {}, {}, {}, {})
        }
    }

    // ---------------- №18 ----------------
    @Test
    fun p18_basic() = shot("18_1_basic", "ПЗ №18 · Сповіщення", 0) {
        BasicNotificationsContent(2, 7, latest(), {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w393dp-h1000dp-xhdpi")
    fun p18_medium() {
        val scheduled = listOf(
            ScheduledItem("1", NotifCategory.TEMPERATURE, base + 10_000, WorkInfo.State.SUCCEEDED),
            ScheduledItem("2", NotifCategory.CHARGE, base + 20_000, WorkInfo.State.SUCCEEDED),
            ScheduledItem("3", NotifCategory.MAINTENANCE, base + 30_000, WorkInfo.State.ENQUEUED),
            ScheduledItem("4", NotifCategory.TEMPERATURE, base + 45_000, WorkInfo.State.ENQUEUED)
        )
        val log = listOf(
            LogEntry(base + 20_000, NotifCategory.CHARGE, "Заряд накопичувача", false),
            LogEntry(base + 10_000, NotifCategory.TEMPERATURE, "Повідомлення про температуру", true),
            LogEntry(base - 60_000, NotifCategory.GENERAL, "Таймер перевірки завершено", true)
        )
        shot("18_2_medium", "ПЗ №18 · Сповіщення", 1) {
            MediumNotificationsContent(setOf(NotifCategory.TEMPERATURE, NotifCategory.MAINTENANCE),
                scheduled, log, {}, { _, _ -> }, {}, {}, {})
        }
    }

    @Test
    fun p18_advanced() {
        val a1 = AlertStore.create(SensorKind.BATTERY_TEMPERATURE, "Температура акумулятора: 41.6 °C",
            "Значення вище порогу 40.0 °C.\nПоточні показники — Рівень заряду: 78 %, температура: 41.6 °C")
        val a2 = AlertStore.create(SensorKind.BATTERY_LEVEL, "Глибокий розряд: 12 %",
            "Рівень заряду накопичувача нижче мінімально допустимого.")
        val a3 = AlertStore.create(SensorKind.BATTERY_VOLTAGE, "Перенапруга комірки: 4,41 В",
            "Напруга комірки перевищує 4,30 В. BMS обмежила заряджання.")
        AlertStore.setStatus(a2.id, AlertStatus.SNOOZED)
        AlertStore.setStatus(a3.id, AlertStatus.ACKNOWLEDGED)
        val ids = setOf(a1.id, a2.id, a3.id)
        val alerts = AlertStore.alerts.value.filter { it.id in ids }
        shot("18_3_advanced", "ПЗ №18 · Сповіщення", 2) {
            AdvancedNotificationsContent(alerts, latest(), SensorKind.entries.associateWith { it.defaultThreshold },
                autoMonitor = true, monitorNotification = true,
                onSimulate = {}, onAuto = {}, onMonitor = {}, onAck = {}, onSnooze = {}, onView = {}, onClear = {})
        }
        assertEquals(a1.id, alerts.last().id) // новіші тривоги — вгорі списку
    }

    /** Показ тривоги → 3 дії; натискання «Підтвердити» в сповіщенні змінює стан UI та знімає сповіщення. */
    @Test
    fun p18_alertActionsSync() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        shadowOf(ctx as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val alert = AlertStore.create(SensorKind.BATTERY_TEMPERATURE, "Перегрів", "Тест")
        assertTrue(NotificationHelper.showAlert(ctx, alert))
        val nm = shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java))
        val posted = nm.getNotification(alert.notificationId)
        assertEquals(3, posted.actions.size)
        assertEquals("Підтвердити", posted.actions[0].title.toString())

        // імітуємо натискання кнопки дії — так само, як це робить система
        AlertActionReceiver().onReceive(ctx, android.content.Intent(AlertActionReceiver.ACTION_ACK)
            .putExtra(NotificationHelper.EXTRA_ALERT_ID, alert.id))
        assertEquals(AlertStatus.ACKNOWLEDGED, AlertStore.get(alert.id)!!.status)
        assertFalse(NotificationManagerCompat.from(ctx).activeNotifications.any { it.id == alert.notificationId })
    }

    /** Worker показує сповіщення лише для увімкненої категорії (фільтрація). */
    @Test
    fun p18_workerFiltersCategories() = runBlocking {
        shadowOf(ctx as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        NotificationLog.clear()
        fun worker(c: NotifCategory) = TestListenableWorkerBuilder<ScheduledNotificationWorker>(ctx)
            .setInputData(workDataOf(
                ScheduledNotificationWorker.KEY_CATEGORY to c.name,
                ScheduledNotificationWorker.KEY_TITLE to "T ${c.name}",
                ScheduledNotificationWorker.KEY_TEXT to "x"))
            .build()
        if (NotificationPrefs.isEnabled(ctx, NotifCategory.CHARGE)) NotificationPrefs.toggle(ctx, NotifCategory.CHARGE)
        assertEquals(ListenableWorker.Result.success(), worker(NotifCategory.TEMPERATURE).doWork())
        assertEquals(ListenableWorker.Result.success(), worker(NotifCategory.CHARGE).doWork())
        val entries = NotificationLog.entries.value
        assertTrue(entries.first { it.category == NotifCategory.TEMPERATURE }.delivered)
        assertFalse(entries.first { it.category == NotifCategory.CHARGE }.delivered)
    }

    // ---------------- №19 ----------------
    @Test
    fun p19_basic() {
        val r = Random(42)
        val start = base - 29 * 2000L
        val pts = (0 until 30).map { i ->
            val t = start + i * 2000L
            EnergyPoint(t, 395f + 25f * kotlin.math.sin(i / 4f) + r.nextFloat() * 18f)
        }
        shot("19_1_basic", "ПЗ №19 · Графіки енергоспоживання", 0) { BasicChartContent(pts, true) {} }
    }

    @Test
    fun p19_medium() = shot("19_2_medium", "ПЗ №19 · Графіки енергоспоживання", 1) {
        MediumChartContent(EnergyRepository.byStation(), BarGrouping.STATION, 1, {}, {})
    }

    @Test
    fun p19_medium_tech() = shot("19_3_medium_tech", "ПЗ №19 · Графіки енергоспоживання", 1) {
        MediumChartContent(EnergyRepository.byTechnology(), BarGrouping.TECHNOLOGY, null, {}, {})
    }

    private fun combined(iv: ChartInterval, zoom: Float = 1f): CombinedState {
        val end = EnergyRepository.alignHour(base)
        val s = EnergyRepository.series(iv, end)
        return CombinedState(iv, s, EnergyRepository.movingAverage(s, if (iv == ChartInterval.DAY) 3 else 4),
            SeriesStats.of(s), zoom = zoom)
    }

    @Test
    fun p19_advanced_day() = shot("19_4_advanced_day", "ПЗ №19 · Графіки енергоспоживання", 2) {
        AdvancedChartContent(combined(ChartInterval.DAY), {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun p19_advanced_week() = shot("19_5_advanced_week", "ПЗ №19 · Графіки енергоспоживання", 2) {
        AdvancedChartContent(combined(ChartInterval.WEEK, zoom = 2.25f), {}, {}, {}, {}, {}, {}, {})
    }

    // ---------------- №20 ----------------
    @Test
    fun p20_basic() = shot("20_1_basic", "ПЗ №20 · Компоненти Compose", 0) {
        BasicComponentContent(Vec3(-1.35f, 1.02f, 9.67f))
    }

    @Test
    fun p20_medium() = shot("20_2_medium", "ПЗ №20 · Компоненти Compose", 1) {
        MediumComponentContent(Vec3(-1.7f, 2.4f, 9.2f))
    }

    @Test
    fun p20_advanced() {
        val trail = (0 until 40).map { i ->
            val a = i / 6f
            Vec3(-1.6f + 1.4f * kotlin.math.cos(a), 1.2f + 1.1f * kotlin.math.sin(a), 9.6f)
        }
        val gyroHist = (0 until 80).map { i -> Vec3(0.4f * kotlin.math.sin(i / 5f), 0.25f * kotlin.math.cos(i / 7f), 0.9f * kotlin.math.sin(i / 11f)) }
        shot("20_3_advanced", "ПЗ №20 · Компоненти Compose", 2) {
            AdvancedComponentContent(
                accel = Vec3(-2.1f, 1.6f, 9.4f), gyro = Vec3(0.35f, 0.6f, 0.8f), heading = 37f,
                accelHistory = trail, gyroHistory = gyroHist,
                style = ScopeStyle(accelColor = COMPONENT_PALETTE[0], gyroColor = COMPONENT_PALETTE[3], scale = 1.5f),
                plot = PlotSource.GYRO, onStyle = {}, onPlot = {}
            )
        }
    }
}
