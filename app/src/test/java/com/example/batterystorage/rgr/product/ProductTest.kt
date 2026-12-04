package com.example.batterystorage.rgr.product

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.settings.ProductSettings
import com.example.batterystorage.rgr.settings.ProductSettingsRepository
import com.example.batterystorage.rgr.sites.EssSite
import com.example.batterystorage.rgr.sites.SiteCatalog
import com.example.batterystorage.rgr.ui.MainDispatcherRule
import com.example.batterystorage.rgr.ui.settings.SettingsViewModel
import com.example.batterystorage.rgr.ui.sites.SiteFilter
import com.example.batterystorage.rgr.ui.sites.SiteItem
import com.example.batterystorage.rgr.ui.sites.SitesViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/** Тести продуктового рівня: каталог об'єктів, масштабування моделі, пошук і фільтри, налаштування. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProductTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val sites = SiteCatalog.all()

    @Test
    fun `catalog combines primary site with practice 4 stations`() {
        assertEquals(9, sites.size)
        assertTrue(SiteCatalog.primary.primary)
        assertEquals(setOf(100, 1, 2, 3, 6), sites.filter { it.monitored }.map { it.id }.toSet())
        assertEquals("Білоцерківська BESS", SiteCatalog.byId(1)!!.name)
        assertFalse("проточна батарея — лише паспорт", SiteCatalog.byId(5)!!.monitored)
    }

    @Test
    fun `scaling keeps physics consistent`() {
        val site = SiteCatalog.byId(1)!! // 5000 кВт
        assertEquals(12.5, site.scale, 1e-9)
        assertEquals(860.0 * 12.5, site.energyKwh, 1e-6)
        val base = ControlSettings()
        val s = site.baseSettings()
        assertEquals(base.peakThresholdKw * 12.5, s.peakThresholdKw, 1e-9)
        assertEquals(5000.0, s.maxChargeKw, 1e-9)
        // поріг 4000 кВт допустимий для великого об'єкта, хоч і більший за 1000 кВт
        assertTrue(SettingsValidator.validate(s).isEmpty())
        assertTrue(SettingsValidator.validate(s.copy(peakThresholdKw = 20_000.0)).containsKey(SettingsValidator.FIELD_THRESHOLD))

        // За однакового режиму масштабований об'єкт має ту саму динаміку SoC і температури
        val utc = TimeZone.getTimeZone("UTC")
        val small = EssSimulator(SiteCatalog.primary.units(), timeZone = utc)
        val big = EssSimulator(site.units(), timeZone = utc, loadScale = site.scale)
        repeat(24 * 60) { m ->
            val a = small.step(m * 60_000L, 1 / 60.0, base)
            val b = big.step(m * 60_000L, 1 / 60.0, s)
            assertEquals(a.averageSoc, b.averageSoc, 0.05)
            assertEquals(a.maxTemperature, b.maxTemperature, 0.05)
            // відмінність лише через поріг нечутливості 0,5 кВт в applyLimits, який не масштабується
            assertEquals(a.gridKw * 12.5, b.gridKw, maxOf(1.0, 0.005 * b.gridKw))
        }
    }

    @Test
    fun `site under maintenance starts with racks disabled`() {
        val site = SiteCatalog.byId(6)!!
        assertEquals(StationStatus.MAINTENANCE, site.status)
        assertTrue(site.units().none { it.enabled })
        val sim = EssSimulator(site.units(), loadScale = site.scale)
        val snap = sim.step(0, 1 / 60.0, site.baseSettings().copy(mode = OperatingMode.DISCHARGE))
        assertEquals(0.0, snap.essPowerKw, 1e-9)
    }

    private fun items(live: Map<Int, Double> = emptyMap(), at: Pair<Double, Double>? = null) = sites.map { s ->
        SiteItem(s, live[s.id] ?: s.initialSoc.takeIf { s.monitored }, s.id in live,
            at?.let { SitesViewModel.haversineKm(it.first, it.second, s.latitude, s.longitude) })
    }

    @Test
    fun `search filter and sorting`() {
        val all = SitesViewModel.apply(items(), "", SiteFilter.ALL, false)
        assertEquals(100, all.first().site.id) // основний об'єкт першим
        assertEquals(listOf(3), SitesViewModel.apply(items(), "БРОВАРИ", SiteFilter.ALL, false).map { it.site.id })
        assertEquals(listOf(5), SitesViewModel.apply(items(), "ванадієва", SiteFilter.ALL, false).map { it.site.id })
        assertEquals(5, SitesViewModel.apply(items(), "", SiteFilter.MONITORED, false).size)
        // потребують уваги: об'єкт на обслуговуванні і об'єкт із SoC < 20 %
        val attention = SitesViewModel.apply(items(live = mapOf(2 to 12.0)), "", SiteFilter.ATTENTION, false).map { it.site.id }.toSet()
        assertEquals(setOf(2, 6), attention)
        // сортування за відстанню від Білої Церкви
        val near = SitesViewModel.apply(items(at = 49.81 to 30.11), "", SiteFilter.ALL, true)
        assertEquals(1, near.first().site.id)
        assertTrue(near.zipWithNext().all { (a, b) -> a.distanceKm!! <= b.distanceKm!! })
    }

    @Test
    fun `haversine distance Kyiv to Bila Tserkva`() {
        val d = SitesViewModel.haversineKm(50.4501, 30.5234, 49.8094, 30.1121)
        assertEquals(78.0, d, 3.0)
    }

    @Test
    fun `sites view model marks live SoC from site database`() = runTest(main.dispatcher) {
        val vm = SitesViewModel(sites) { site -> if (site.primary) 83.0 else null }
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value
        assertFalse(s.loading)
        val primary = s.items.first { it.site.primary }
        assertTrue(primary.socIsLive)
        assertEquals(83.0, primary.soc!!, 1e-9)
        assertFalse(s.items.first { it.site.id == 1 }.socIsLive)

        vm.setSortByDistance(true); advanceUntilIdle()
        assertFalse("без геолокації сортування за відстанню не вмикається", vm.uiState.value.sortByDistance)
        vm.setLocation(50.45, 30.52); advanceUntilIdle()
        assertTrue(vm.uiState.value.sortByDistance)
        assertTrue(vm.uiState.value.items.all { it.distanceKm != null })
    }

    private class FakeSettings : ProductSettingsRepository {
        val state = MutableStateFlow(ProductSettings())
        override val settings = state
        override suspend fun setNotifications(enabled: Boolean) { state.value = state.value.copy(notificationsEnabled = enabled) }
        override suspend fun setBackgroundSync(enabled: Boolean) { state.value = state.value.copy(backgroundSyncEnabled = enabled) }
        override suspend fun setSyncInterval(minutes: Int) { state.value = state.value.copy(syncIntervalMinutes = minutes) }
    }

    @Test
    fun `settings reschedule background sync`() = runTest(main.dispatcher) {
        val repo = FakeSettings()
        val calls = mutableListOf<Pair<Boolean, Int>>()
        val vm = SettingsViewModel(repo) { on, min -> calls += on to min }
        backgroundScope.launch { vm.settings.collect {} }
        advanceUntilIdle()

        vm.setInterval(60); advanceUntilIdle()
        assertTrue("синхронізація вимкнена — перепланування немає", calls.isEmpty())
        vm.setBackgroundSync(true); advanceUntilIdle()
        assertEquals(listOf(true to 60), calls)
        vm.setInterval(15); advanceUntilIdle()
        assertEquals(true to 15, calls.last())
        vm.setBackgroundSync(false); advanceUntilIdle()
        assertEquals(false to 15, calls.last())
        vm.setNotifications(false); advanceUntilIdle()
        assertFalse(vm.settings.value.notificationsEnabled)
    }

    @Test
    fun `primary site keeps original database name`() {
        assertEquals("ess_database", com.example.batterystorage.rgr.data.local.EssDatabase.nameForSite(EssSite.PRIMARY_ID, true))
        assertEquals("ess_site_2", com.example.batterystorage.rgr.data.local.EssDatabase.nameForSite(2, false))
    }
}
