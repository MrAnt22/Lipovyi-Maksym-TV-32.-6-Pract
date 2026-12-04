package com.example.batterystorage.rgr.product

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.settings.ProductSettings
import com.example.batterystorage.rgr.sites.SiteCatalog
import com.example.batterystorage.rgr.sync.EssSyncWorker
import com.example.batterystorage.rgr.ui.FakeSync
import com.example.batterystorage.rgr.ui.settings.SettingsActions
import com.example.batterystorage.rgr.ui.settings.SettingsContent
import com.example.batterystorage.rgr.ui.sites.SiteFilter
import com.example.batterystorage.rgr.ui.sites.SiteItem
import com.example.batterystorage.rgr.ui.sites.SitesActions
import com.example.batterystorage.rgr.ui.sites.SitesContent
import com.example.batterystorage.rgr.ui.sites.SitesUiState
import com.example.batterystorage.rgr.ui.sites.SitesViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** UI-тести продуктових екранів і тест фонової синхронізації WorkManager. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class ProductUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val defaultSources = EssSyncWorker.syncSources

    @After
    fun restore() { EssSyncWorker.syncSources = defaultSources }

    private fun state() = SitesUiState(
        loading = false,
        items = SitesViewModel.apply(SiteCatalog.all().map { SiteItem(it, it.initialSoc.takeIf { _ -> it.monitored }, false, null) }, "", SiteFilter.ALL, false)
    )

    @Test
    fun monitoredSiteOpensMonitoringOtherOpensPassport() {
        var opened = -1
        var passport = -1
        var query = ""
        compose.setContent {
            SitesContent(state(), "Максим", SitesActions(onOpenSite = { opened = it }, onOpenPassport = { passport = it }, onQuery = { query += it }))
        }
        compose.onNodeWithText("Об'єкти СНЕ").assertIsDisplayed()
        compose.onNodeWithTag("site_100").performClick()
        assertEquals(100, opened)
        compose.onNodeWithTag("site_list").assertIsDisplayed()
        compose.onNodeWithTag("site_search").performTextInput("Васильків")
        assertEquals("Васильків", query)
    }

    @Test
    fun passportOnlySiteClick() {
        var passport = -1
        val st = state().copy(items = state().items.filter { it.site.id == 5 })
        compose.setContent { SitesContent(st, "", SitesActions(onOpenPassport = { passport = it })) }
        compose.onNodeWithText("Лише паспорт").assertIsDisplayed()
        compose.onNodeWithTag("site_5").performClick()
        assertEquals(5, passport)
    }

    @Test
    fun settingsSwitchesAndDisabledIntervals() {
        val events = mutableListOf<String>()
        compose.setContent {
            SettingsContent(ProductSettings(backgroundSyncEnabled = false), "Максим", "max@example.com",
                SettingsActions(onBackgroundSync = { events += "sync=$it" }, onNotifications = { events += "notif=$it" },
                    onDemos = { events += "demos" }, onLogout = { events += "logout" }))
        }
        compose.onNodeWithTag("interval_15").assertIsNotEnabled()
        compose.onNodeWithTag("switch_sync").performClick()
        compose.onNodeWithTag("switch_notifications").performClick()
        compose.onNodeWithTag("open_demos").performClick()
        compose.onNodeWithTag("logout").performClick()
        assertEquals(listOf("sync=true", "notif=false", "demos", "logout"), events)
    }

    @Test
    fun workerSumsUploadsAndRetriesOnFailure() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        EssSyncWorker.syncSources = { listOf(FakeSync(SyncResult.Success(240, 1)), FakeSync(SyncResult.NothingToSync)) }
        val ok = TestListenableWorkerBuilder<EssSyncWorker>(ctx).build().doWork()
        assertTrue(ok is ListenableWorker.Result.Success)
        assertEquals(240, (ok as ListenableWorker.Result.Success).outputData.getInt(EssSyncWorker.KEY_UPLOADED, -1))

        EssSyncWorker.syncSources = { listOf(FakeSync(SyncResult.Failure("Немає мережі", 0, 3))) }
        val retry = TestListenableWorkerBuilder<EssSyncWorker>(ctx).build().doWork()
        assertTrue(retry is ListenableWorker.Result.Retry)
    }
}
