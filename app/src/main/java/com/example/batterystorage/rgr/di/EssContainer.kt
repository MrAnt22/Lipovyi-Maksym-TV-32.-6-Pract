package com.example.batterystorage.rgr.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.batterystorage.practice5.notifications.NotifCategory
import com.example.batterystorage.practice5.notifications.NotificationHelper
import com.example.batterystorage.rgr.data.local.EssDatabase
import com.example.batterystorage.rgr.data.remote.EssApi
import com.example.batterystorage.rgr.data.repository.EssEngine
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.data.repository.EssRepositoryImpl
import com.example.batterystorage.rgr.data.repository.SimulatedEssEngine
import com.example.batterystorage.rgr.data.repository.SyncRepository
import com.example.batterystorage.rgr.data.repository.TelemetrySyncRepository
import com.example.batterystorage.rgr.domain.AlarmType
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.ui.alarms.AlarmsViewModel
import com.example.batterystorage.rgr.ui.analytics.AnalyticsViewModel
import com.example.batterystorage.rgr.ui.control.ControlViewModel
import com.example.batterystorage.rgr.ui.dashboard.DashboardViewModel
import com.example.batterystorage.rgr.ui.history.HistoryViewModel
import com.example.batterystorage.rgr.ui.unit.UnitDetailViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import com.example.batterystorage.rgr.settings.DataStoreProductSettings
import com.example.batterystorage.rgr.sites.EssSite
import com.example.batterystorage.rgr.sites.SiteCatalog

/**
 * Контейнер залежностей (ручне впровадження залежностей, Service Locator).
 * Створює один екземпляр бази, репозиторіїв і рушія на процес та фабрики ViewModel.
 * У тестах контейнер збирається з фейкових або in-memory реалізацій.
 */
class EssContainer(
    val repository: EssRepository,
    val sync: SyncRepository,
    val engine: EssEngine
) {
    /** Модельний час: позначка останнього знімка, а до першого знімка — системний час. */
    val clock: () -> Long = { engine.snapshot.value?.timestamp ?: System.currentTimeMillis() }

    val factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { DashboardViewModel(engine, repository) }
        initializer { HistoryViewModel(repository, clock) }
        initializer { AnalyticsViewModel(repository, clock) }
        initializer { ControlViewModel(engine, repository) }
        initializer { AlarmsViewModel(repository, sync, clock) }
    }

    fun unitFactory(unitId: Int): ViewModelProvider.Factory = viewModelFactory {
        initializer { UnitDetailViewModel(unitId, engine, repository, clock) }
    }

    companion object {
        private val instances = mutableMapOf<Int, EssContainer>()

        /** Контейнер основного об'єкта (зворотна сумісність із попередньою версією). */
        fun get(context: Context): EssContainer = get(context, SiteCatalog.primary)

        /** Один контейнер (база, репозиторії, рушій) на об'єкт; створюється при першому зверненні. */
        fun get(context: Context, site: EssSite): EssContainer = synchronized(instances) {
            instances.getOrPut(site.id) { create(context.applicationContext, site) }
        }

        /** Чи існує вже база об'єкта (для фонової синхронізації: не створювати порожні бази). */
        fun hasData(context: Context, site: EssSite): Boolean =
            context.getDatabasePath(EssDatabase.nameForSite(site.id, site.primary)).exists()

        private fun create(app: Context, site: EssSite): EssContainer {
            val db = EssDatabase.get(app, EssDatabase.nameForSite(site.id, site.primary))
            val repository = EssRepositoryImpl(db)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val productSettings = DataStoreProductSettings(app)
            val engine = SimulatedEssEngine(
                repository = repository,
                scope = scope,
                defaultUnits = site.units(),
                initialSoc = site.initialSoc,
                loadScale = site.scale,
                baseSettings = site.baseSettings(),
                onAlarmsRaised = { raised ->
                    // Сповіщення вмикаються в налаштуваннях продукту; системне — лише для аварій і перегріву
                    if (productSettings.settings.first().notificationsEnabled) {
                        raised.filter { it.severity == Severity.CRITICAL || it.type == AlarmType.OVER_TEMPERATURE }
                            .forEach { a ->
                                val category = if (a.type == AlarmType.OVER_TEMPERATURE) NotifCategory.TEMPERATURE else NotifCategory.CHARGE
                                NotificationHelper.show(
                                    app, 6000 + site.id * 64 + (a.key.hashCode() and 0x3F), category,
                                    "${site.name}: ${a.type.title}", a.message
                                )
                            }
                    }
                }
            )
            return EssContainer(
                repository,
                TelemetrySyncRepository(EssApi.create(), db.telemetryDao(), siteId = "ESS-${site.id}"),
                engine
            )
        }
    }
}
