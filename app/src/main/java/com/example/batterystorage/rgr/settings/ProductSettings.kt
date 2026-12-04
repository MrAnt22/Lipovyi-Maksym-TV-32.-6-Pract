package com.example.batterystorage.rgr.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Налаштування продукту, які змінює користувач. */
data class ProductSettings(
    val notificationsEnabled: Boolean = true,
    val backgroundSyncEnabled: Boolean = false,
    val syncIntervalMinutes: Int = 30
) {
    companion object {
        /** WorkManager не запускає періодичні задачі частіше ніж раз на 15 хв. */
        val INTERVALS = listOf(15, 30, 60, 180)
    }
}

interface ProductSettingsRepository {
    val settings: Flow<ProductSettings>
    suspend fun setNotifications(enabled: Boolean)
    suspend fun setBackgroundSync(enabled: Boolean)
    suspend fun setSyncInterval(minutes: Int)
}

private val Context.essSettingsStore by preferencesDataStore(name = "ess_settings")

/** Зберігання налаштувань у Preferences DataStore — той самий механізм, що й профіль у практичній № 2. */
class DataStoreProductSettings(context: Context) : ProductSettingsRepository {
    private val store = context.applicationContext.essSettingsStore

    private object Keys {
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val BACKGROUND_SYNC = booleanPreferencesKey("background_sync_enabled")
        val SYNC_INTERVAL = intPreferencesKey("sync_interval_min")
    }

    override val settings: Flow<ProductSettings> = store.data.map { p ->
        ProductSettings(
            notificationsEnabled = p[Keys.NOTIFICATIONS] ?: true,
            backgroundSyncEnabled = p[Keys.BACKGROUND_SYNC] ?: false,
            syncIntervalMinutes = p[Keys.SYNC_INTERVAL] ?: 30
        )
    }

    override suspend fun setNotifications(enabled: Boolean) { store.edit { it[Keys.NOTIFICATIONS] = enabled } }
    override suspend fun setBackgroundSync(enabled: Boolean) { store.edit { it[Keys.BACKGROUND_SYNC] = enabled } }
    override suspend fun setSyncInterval(minutes: Int) {
        require(minutes in ProductSettings.INTERVALS) { "Непідтримуваний інтервал: $minutes" }
        store.edit { it[Keys.SYNC_INTERVAL] = minutes }
    }
}
