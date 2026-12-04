package com.example.batterystorage.rgr.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.batterystorage.rgr.data.local.EssDatabase
import com.example.batterystorage.rgr.data.local.TelemetryEntity
import com.example.batterystorage.rgr.data.remote.EssApi
import com.example.batterystorage.rgr.data.repository.EssRepositoryImpl
import com.example.batterystorage.rgr.data.repository.InvalidSettingsException
import com.example.batterystorage.rgr.data.repository.SimulatedEssEngine
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.data.repository.TelemetrySyncRepository
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.OperatingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Інтеграційні тести: синхронізація з сервером (MockWebServer імітує REST API)
 * і рушій моделювання з базою Room у пам'яті.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncAndEngineTest {

    private lateinit var db: EssDatabase
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), EssDatabase::class.java)
            .allowMainThreadQueries().build()
        server = MockWebServer().apply { start() }
        runBlocking { EssRepositoryImpl(db).ensureUnits(EssSimulator.DEFAULT_UNITS) }
    }

    @After
    fun tearDown() {
        server.shutdown()
        db.close()
    }

    private fun syncRepo(batch: Int = 240) = TelemetrySyncRepository(
        api = EssApi.create(server.url("/").toString()),
        telemetryDao = db.telemetryDao(), batchSize = batch, baseDelayMs = 1
    )

    private fun insertRows(n: Int) = runBlocking {
        db.telemetryDao().insertAll((0 until n).map {
            TelemetryEntity(unitId = it % 4 + 1, timestamp = it * 60_000L, soc = 50.0, voltage = 790.0, current = 0.0,
                powerKw = 0.0, temperature = 25.0, cellMaxV = 3.31, cellMinV = 3.30)
        })
    }

    private fun created() = MockResponse().setResponseCode(201).setBody("""{"id":101}""")

    @Test
    fun uploadsAllPendingRowsInBatches() = runBlocking {
        insertRows(500)
        repeat(3) { server.enqueue(created()) }
        val result = syncRepo().syncPending()
        assertEquals(SyncResult.Success(uploaded = 500, batches = 3), result)
        assertEquals(0, db.telemetryDao().observeUnsyncedCount().first())
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/posts", req.path)
        assertTrue(req.body.readUtf8().contains("\"siteId\":\"ESS-KYIV-01\""))
    }

    @Test
    fun retriesTransientServerError() = runBlocking {
        insertRows(10)
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(created())
        val result = syncRepo().syncPending()
        assertEquals(SyncResult.Success(10, 1), result)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun permanentErrorStopsWithoutMarkingRows() = runBlocking {
        insertRows(10)
        server.enqueue(MockResponse().setResponseCode(400))
        val result = syncRepo().syncPending()
        assertTrue(result is SyncResult.Failure)
        result as SyncResult.Failure
        assertEquals(1, result.attempts)
        assertTrue(result.message.contains("400"))
        assertEquals(10, db.telemetryDao().observeUnsyncedCount().first())
    }

    @Test
    fun givesUpAfterMaxAttempts() = runBlocking {
        insertRows(5)
        repeat(3) { server.enqueue(MockResponse().setResponseCode(500)) }
        val result = syncRepo().syncPending() as SyncResult.Failure
        assertEquals(3, result.attempts)
        assertEquals(5, db.telemetryDao().observeUnsyncedCount().first())
    }

    @Test
    fun nothingToSync() = runBlocking {
        assertEquals(SyncResult.NothingToSync, syncRepo().syncPending())
        assertEquals(0, server.requestCount)
    }

    // ---------------- рушій ----------------

    private fun engine(repo: EssRepositoryImpl) = SimulatedEssEngine(
        repository = repo, scope = CoroutineScope(Job()),
        now = { 1_796_000_000_000L }, seedHours = 2, seedStepMinutes = 5
    )

    @Test
    fun engineSeedsHistoryAndTicks() = runBlocking {
        val repo = EssRepositoryImpl(db)
        val e = engine(repo)
        e.initialize()
        assertNotNull(e.snapshot.value)
        assertEquals(25, repo.observeSamples(0, Long.MAX_VALUE).first().size) // 2 год / 5 хв + 1
        assertEquals("історія позначена як вивантажена", 0, repo.observeUnsyncedCount().first())

        val s1 = e.tick()
        val s2 = e.tick()
        assertEquals(60_000L, s2.timestamp - s1.timestamp)
        assertEquals(8, repo.observeUnsyncedCount().first())
        assertEquals(4, s2.units.size)
    }

    @Test
    fun engineValidatesAndLogsCommands() = runBlocking {
        val repo = EssRepositoryImpl(db)
        val e = engine(repo)
        e.initialize()
        val bad = e.applySettings(e.settings.value.copy(socMin = 50.0, socMax = 60.0), "тест")
        assertTrue(bad.exceptionOrNull() is InvalidSettingsException)
        assertEquals(OperatingMode.PEAK_SHAVING, e.settings.value.mode)

        assertTrue(e.applySettings(e.settings.value.copy(mode = OperatingMode.DISCHARGE, manualPowerKw = 200.0), "тест").isSuccess)
        assertEquals(OperatingMode.DISCHARGE, repo.lastSettings()!!.mode)
        val snap = e.tick()
        assertEquals(-200.0, snap.acPowerKw, 1.0)
    }

    @Test
    fun disabledUnitCarriesNoPower() = runBlocking {
        val repo = EssRepositoryImpl(db)
        val e = engine(repo)
        e.initialize()
        e.applySettings(e.settings.value.copy(mode = OperatingMode.DISCHARGE, manualPowerKw = 150.0), "тест")
        e.setUnitEnabled(2, false)
        val snap = e.tick()
        assertEquals(0.0, snap.units.first { it.unitId == 2 }.powerKw, 1e-9)
        assertEquals(-150.0, snap.acPowerKw, 1.0)
    }
}
