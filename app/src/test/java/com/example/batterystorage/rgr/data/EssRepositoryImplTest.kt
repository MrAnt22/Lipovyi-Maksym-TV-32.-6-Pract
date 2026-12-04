package com.example.batterystorage.rgr.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.batterystorage.rgr.data.local.EssDatabase
import com.example.batterystorage.rgr.data.repository.EssRepositoryImpl
import com.example.batterystorage.rgr.domain.AlarmCandidate
import com.example.batterystorage.rgr.domain.AlarmType
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.Severity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Інтеграційні тести репозиторію з реальною базою Room у пам'яті. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EssRepositoryImplTest {

    private lateinit var db: EssDatabase
    private lateinit var repo: EssRepositoryImpl
    private val settings = ControlSettings()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), EssDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = EssRepositoryImpl(db)
    }

    @After
    fun tearDown() = db.close()

    private fun candidate(type: AlarmType, severity: Severity, unit: Int? = 1) =
        AlarmCandidate(type, severity, unit, 0.0, 0.0, "${type.title} $unit")

    @Test
    fun ensureUnitsSeedsOnlyOnce() = runTest {
        repo.ensureUnits(EssSimulator.DEFAULT_UNITS)
        repo.ensureUnits(EssSimulator.DEFAULT_UNITS.take(1))
        assertEquals(4, repo.getUnits().size)
        repo.setUnitEnabled(2, false)
        assertEquals(false, repo.observeUnits().first().first { it.id == 2 }.enabled)
    }

    @Test
    fun snapshotsAreStoredAndQueriedByUnitAndRange() = runTest {
        repo.ensureUnits(EssSimulator.DEFAULT_UNITS)
        val sim = EssSimulator(EssSimulator.DEFAULT_UNITS)
        val snaps = (0 until 10).map { sim.step(1_000_000L + it * 60_000L, 1 / 60.0, settings) }
        repo.saveSnapshots(snaps.take(5), synced = true)
        snaps.drop(5).forEach { repo.saveSnapshot(it) }

        assertEquals(10, repo.observeSamples(0, Long.MAX_VALUE).first().size)
        val unit3 = repo.observeTelemetry(3, 0, Long.MAX_VALUE, 100).first()
        assertEquals(10, unit3.size)
        assertTrue(unit3.all { it.unitId == 3 })
        assertTrue("сортування за спаданням часу", unit3.first().timestamp > unit3.last().timestamp)

        val stats = repo.observeTelemetryStats(null, 0, Long.MAX_VALUE).first()
        assertEquals(40, stats.count)
        assertEquals(20, repo.observeUnsyncedCount().first()) // 5 знімків × 4 стійки
        assertEquals(snaps.last().timestamp, repo.lastSampleTime())
        assertEquals(4, repo.lastTelemetry().size)

        repo.prune(before = snaps[5].timestamp)
        assertEquals(5, repo.observeSamples(0, Long.MAX_VALUE).first().size)
    }

    @Test
    fun alarmsAreDeduplicatedEscalatedAndCleared() = runTest {
        val warn = candidate(AlarmType.OVER_TEMPERATURE, Severity.WARNING)
        val r1 = repo.processAlarms(listOf(warn), at = 100)
        assertEquals(1, r1.raised.size)

        // та сама умова на наступному кроці — нової тривоги немає
        assertTrue(repo.processAlarms(listOf(warn), at = 200).raised.isEmpty())
        assertEquals(1, repo.observeAlarmHistory(10).first().size)

        // посилення до аварії: попередня закривається, створюється нова
        val r3 = repo.processAlarms(listOf(candidate(AlarmType.OVER_TEMPERATURE, Severity.CRITICAL)), at = 300)
        assertEquals(1, r3.raised.size)
        assertEquals(1, r3.clearedIds.size)

        // умова зникла — тривога закривається, але лишається активною до підтвердження
        val r4 = repo.processAlarms(emptyList(), at = 400)
        assertEquals(1, r4.clearedIds.size)
        val active = repo.observeActiveAlarms().first()
        assertEquals(2, active.size)
        assertEquals(Severity.CRITICAL, active.first().severity) // аварійні — першими
        assertNotNull(active.first().clearedAt)

        repo.acknowledgeAll(at = 500)
        assertTrue(repo.observeActiveAlarms().first().isEmpty())
        assertEquals(0, repo.observeUnacknowledgedCount().first())
        assertTrue(repo.openAlarmKeys().isEmpty())
    }

    @Test
    fun acknowledgedButStillOpenAlarmStaysActive() = runTest {
        repo.processAlarms(listOf(candidate(AlarmType.CELL_IMBALANCE, Severity.WARNING, 3)), at = 10)
        val id = repo.observeActiveAlarms().first().single().id
        repo.acknowledgeAlarm(id, at = 20)
        val a = repo.observeActiveAlarms().first().single()
        assertEquals(20L, a.acknowledgedAt)
        assertNull(a.clearedAt)
        assertEquals(setOf("CELL_IMBALANCE:3"), repo.openAlarmKeys())
    }

    @Test
    fun commandsAreLoggedAndRestored() = runTest {
        assertNull(repo.lastSettings())
        repo.logCommand(settings.copy(mode = OperatingMode.TIME_OF_USE, peakThresholdKw = 280.0), at = 1, note = "тест")
        repo.logCommand(settings.copy(mode = OperatingMode.DISCHARGE, manualPowerKw = 90.0), at = 2, note = "тест")
        val restored = repo.lastSettings()!!
        assertEquals(OperatingMode.DISCHARGE, restored.mode)
        assertEquals(90.0, restored.manualPowerKw, 1e-9)
        val log = repo.observeCommands(10).first()
        assertEquals(listOf(OperatingMode.DISCHARGE, OperatingMode.TIME_OF_USE), log.map { it.mode })
    }
}
