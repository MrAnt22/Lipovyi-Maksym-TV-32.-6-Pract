package com.example.batterystorage.practice6.integration

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice5.sensors.Vec3
import com.example.batterystorage.practice6.animation.EssLiveViewModel
import com.example.batterystorage.practice6.animation.MotionViewModel
import com.example.batterystorage.practice6.files.EnergyFileStore
import com.example.batterystorage.practice6.files.FileFormat
import com.example.batterystorage.practice6.files.FilesViewModel
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordForm
import com.example.batterystorage.practice6.files.SortField
import com.example.batterystorage.practice6.logic.FakeSensorSource
import com.example.batterystorage.practice6.logic.FakeSnapshots
import com.example.batterystorage.practice6.logic.InMemoryUiSettings
import com.example.batterystorage.practice6.resources.ResourceSampler
import com.example.batterystorage.practice6.resources.ResourceViewModel
import com.example.batterystorage.practice6.resources.ThemeMode
import com.example.batterystorage.practice6.resources.UiSettings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.rules.Timeout
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * №25 · інтеграційні тести ViewModel з асинхронними процесами.
 * Усі диспетчери (Main, IO, Default) підміняються одним StandardTestDispatcher,
 * тому затримки (delay, sample) виконуються у віртуальному часі — тести
 * детерміновані й швидкі, а файлові операції йдуть у справжню тимчасову теку.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsAsyncTest {
    @get:Rule val tmp = TemporaryFolder()
    @get:Rule val timeout: Timeout = Timeout.seconds(60)       // зависання — це провал, а не нескінченна збірка
    private val dispatcher = StandardTestDispatcher()
    private val now = 1_796_000_000_000L

    /**
     * ViewModel створюються через ViewModelStore, який очищується наприкінці
     * кожного тесту — так само, як система очищує ViewModel при закритті екрана.
     * Це скасовує viewModelScope з нескінченними циклами опитування; без цього
     * runTest чекав би їх завершення вічно.
     */
    private val vmStore = ViewModelStore()
    private inline fun <reified T : ViewModel> vm(crossinline create: () -> T): T =
        ViewModelProvider(vmStore, viewModelFactory { initializer { create() } })[T::class.java]

    private fun vmTest(body: suspend TestScope.() -> Unit): TestResult = runTest(dispatcher) {
        try { body() } finally { vmStore.clear() }
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun filesVm(): Pair<FilesViewModel, EnergyFileStore> {
        val store = EnergyFileStore(tmp.newFolder("energy"), dispatcher)
        return vm { FilesViewModel(store, { now }, dispatcher) } to store
    }

    // ---------------- №22 ----------------

    @Test fun files_invalidForm_showsErrors_andWritesNothing() = vmTest {
        val (vm, store) = filesVm()
        vm.updateForm { it.copy(powerKw = "x", socPercent = "500") }
        vm.submit(FileFormat.CSV)
        advanceUntilIdle()
        assertEquals(setOf("powerKw", "energyKwh", "socPercent"), vm.formErrors.value.keys)
        assertFalse(store.file(FileFormat.CSV).exists())
        // Будь-яка зміна форми прибирає старі помилки
        vm.updateForm { it.copy(note = "a") }
        assertTrue(vm.formErrors.value.isEmpty())
    }

    @Test fun files_validForm_isSavedToCsvAndJson_andFormResets() = vmTest {
        val (vm, store) = filesVm()
        val form = RecordForm(stationId = 3, powerKw = "1200", energyKwh = "2400", socPercent = "64", temperatureC = "27,5", note = "тест, «лапки»")
        vm.updateForm { form }; vm.submit(FileFormat.CSV); advanceUntilIdle()
        vm.updateForm { form }; vm.submit(FileFormat.JSON); advanceUntilIdle()
        val csv = vm.files.value.getValue(FileFormat.CSV)
        val json = vm.files.value.getValue(FileFormat.JSON)
        assertEquals(1, csv.records.size)
        assertEquals(1, json.records.size)
        assertEquals(StationStatus.CHARGING, csv.records[0].status)
        assertEquals("тест, «лапки»", json.records[0].note)
        assertEquals(27.5, csv.records[0].temperatureC!!, 1e-9)
        assertEquals(RecordForm(stationId = 3), vm.form.value)
        assertTrue(vm.message.value!!.contains("JSON"))
        // повторне читання з диска новим екземпляром сховища дає ті самі дані
        assertEquals(csv.records, store.load(FileFormat.CSV).records)
    }

    @Test fun files_analytics_reactsToFiltersAndSource() = vmTest {
        val (vm, _) = filesVm()
        backgroundScope.launch(dispatcher) { vm.analytics.collect {} }
        vm.generateDemo(FileFormat.JSON); advanceUntilIdle()
        val week = vm.analytics.value
        assertTrue(week.filtered.isNotEmpty())
        assertTrue(week.filtered.all { it.timestamp >= now - 7 * 24 * 3_600_000L })
        vm.setPeriod(Period.ALL); advanceUntilIdle()
        assertTrue(vm.analytics.value.filtered.size > week.filtered.size)
        vm.toggleType("Проточна"); advanceUntilIdle()
        assertTrue(vm.analytics.value.filtered.all { it.stationType == "Проточна" })
        vm.setSort(SortField.SOC); vm.setSort(SortField.SOC); advanceUntilIdle()       // другий дотик — за зростанням
        val socs = vm.analytics.value.filtered.map { it.socPercent }
        assertEquals(socs.sorted(), socs)
        vm.setSource(FileFormat.CSV); advanceUntilIdle()
        assertTrue(vm.analytics.value.filtered.isEmpty())                              // CSV ще порожній
    }

    @Test fun files_corruptedFile_isReadPartially_andImportSkipsBadRows() = vmTest {
        val (vm, _) = filesVm()
        vm.generateDemo(FileFormat.CSV); advanceUntilIdle()
        val before = vm.files.value.getValue(FileFormat.CSV).records.size
        vm.corrupt(FileFormat.CSV); advanceUntilIdle()
        val after = vm.files.value.getValue(FileFormat.CSV)
        assertEquals(before, after.records.size)
        assertEquals(2, after.errors.size)
        vm.import(FileFormat.JSON, "{\"stations\":[{\"id\":1,\"name\":\"A\",\"readings\":[{\"id\":5,\"timestamp\":1,\"powerKw\":1,\"energyKwh\":1,\"socPercent\":5,\"status\":\"IDLE\"},{\"id\":6}]}]}")
        advanceUntilIdle()
        assertEquals(1, vm.files.value.getValue(FileFormat.JSON).records.size)
        assertTrue(vm.message.value!!.contains("пропущено з помилками: 1"))
    }

    // ---------------- №21 ----------------

    @Test fun motion_realSensors_flowThroughReducer_andPauseFreezes() = vmTest {
        val src = FakeSensorSource(available = true)
        val vm = vm { MotionViewModel(src, nanoTime = { testScheduler.currentTime * 1_000_000 }) }
        assertFalse(vm.simulate.value)
        backgroundScope.launch(dispatcher) { vm.motion.collect {} }
        advanceTimeBy(100); runCurrent()
        src.accel.value = Vec3(-6.94f, 0f, 6.94f)          // нахил 45° вправо
        repeat(20) { advanceTimeBy(40); runCurrent() }
        val m = vm.motion.value
        assertTrue("samples=${m.samples}", m.samples > 0)
        assertTrue(m.tilt.totalDeg > 30f)
        vm.togglePause(); runCurrent()
        val frozen = vm.motion.value.samples
        src.accel.value = Vec3(0f, 0f, 9.81f)
        repeat(10) { advanceTimeBy(40); runCurrent() }
        assertEquals(frozen, vm.motion.value.samples)
        vm.togglePause()
    }

    @Test fun motion_noSensors_startsInSimulation_andStyleUpdates() = vmTest {
        val vm = vm { MotionViewModel(FakeSensorSource(available = false), nanoTime = { testScheduler.currentTime * 1_000_000 }) }
        assertTrue(vm.simulate.value)
        backgroundScope.launch(dispatcher) { vm.motion.collect {} }
        advanceTimeBy(1_000); runCurrent()
        assertTrue(vm.motion.value.simulated)
        assertTrue(vm.motion.value.samples >= 20)
        vm.setRange(100f); vm.toggleSeries('g'); vm.setPalette(2)
        assertEquals(30f, vm.style.value.range, 0f)            // обмеження діапазону
        assertFalse(vm.style.value.showGyro)
        assertEquals(2, vm.style.value.paletteIndex)
    }

    @Test fun essLive_ticksOnSchedule_andCommandsApply() = vmTest {
        val vm = vm { EssLiveViewModel(periodMs = 1_000) }
        advanceTimeBy(3_500); runCurrent()
        assertEquals(3, vm.state.value.tick)
        val idle = vm.state.value.stations.first { it.status == StationStatus.IDLE }
        vm.command(idle.id, StationStatus.CHARGING)
        assertTrue(vm.state.value.stations.first { it.id == idle.id }.powerKw > 0)
        vm.toggleSelected(idle.id); assertEquals(idle.id, vm.selectedId.value)
        vm.toggleSelected(idle.id); assertNull(vm.selectedId.value)
    }

    // ---------------- №26 ----------------

    @Test fun resources_pollsWithInterval_pauses_andPersistsTheme() = vmTest {
        var calls = 0
        val sampler = ResourceSampler { calls++; FakeSnapshots.snapshot(cpu = 10f + calls) }
        val prefs = InMemoryUiSettings(UiSettings(intervalMs = 1_000, adaptiveInterval = false))
        val vm = vm { ResourceViewModel(sampler, prefs, dispatcher) }
        backgroundScope.launch(dispatcher) { vm.snapshot.collect {} }
        advanceTimeBy(3_500); runCurrent()
        assertEquals(4, calls)                                   // t = 0, 1, 2, 3 с
        assertEquals(4, vm.history.value.cpu.size)
        assertNotNull(vm.snapshot.value)

        vm.setInterval(500); runCurrent()
        val c0 = calls
        advanceTimeBy(2_100); runCurrent()
        assertTrue(calls - c0 >= 4)                              // удвічі частіше

        vm.toggleRunning(); runCurrent()
        val c1 = calls
        advanceTimeBy(5_000); runCurrent()
        assertEquals(c1, calls)                                  // на паузі опитування не відбувається

        vm.setTheme(ThemeMode.DARK); runCurrent()
        assertEquals(ThemeMode.DARK, prefs.state.value.theme)
        assertEquals(ThemeMode.DARK, vm.settings.value.theme)
    }

    @Test fun resources_adaptiveIntervalOnLowBattery() = vmTest {
        var calls = 0
        val sampler = ResourceSampler { calls++; FakeSnapshots.snapshot(battery = 8f, charging = false) }
        val vm = vm { ResourceViewModel(sampler, InMemoryUiSettings(UiSettings(intervalMs = 500, adaptiveInterval = true)), dispatcher) }
        backgroundScope.launch(dispatcher) { vm.snapshot.collect {} }
        advanceTimeBy(9_000); runCurrent()
        assertEquals(5_000L, vm.effectiveInterval.value)
        assertEquals(2, calls)                                   // 0 с і 5 с замість 18 опитувань
    }

}
