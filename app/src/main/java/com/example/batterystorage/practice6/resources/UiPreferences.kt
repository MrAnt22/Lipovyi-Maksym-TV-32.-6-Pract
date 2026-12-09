package com.example.batterystorage.practice6.resources

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("Як у системі"), LIGHT("Світла"), DARK("Темна") }

/** Налаштування інтерфейсу, які переживають перезапуск застосунку. */
data class UiSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val intervalMs: Long = 1_000L,
    val adaptiveInterval: Boolean = true
)

/** Абстракція сховища налаштувань — у тестах замінюється реалізацією в пам’яті. */
interface UiSettingsStore {
    val settings: Flow<UiSettings>
    suspend fun update(transform: (UiSettings) -> UiSettings)
}

private val Context.p6UiStore: DataStore<Preferences> by preferencesDataStore(name = "p6_ui_settings")

/**
 * Збереження вибору теми та параметрів моніторингу в DataStore (Preferences).
 * MainActivity підписується на [settings], тому зміна теми застосовується
 * до ВСЬОГО застосунку миттєво, без перезапуску.
 */
class DataStoreUiSettings(context: Context) : UiSettingsStore {
    private val store = context.applicationContext.p6UiStore

    private object K {
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val INTERVAL = longPreferencesKey("interval_ms")
        val ADAPTIVE = booleanPreferencesKey("adaptive_interval")
    }

    override val settings: Flow<UiSettings> = store.data.map { p ->
        UiSettings(
            theme = p[K.THEME]?.let { v -> ThemeMode.entries.firstOrNull { it.name == v } } ?: ThemeMode.SYSTEM,
            dynamicColor = p[K.DYNAMIC] ?: true,
            intervalMs = p[K.INTERVAL] ?: 1_000L,
            adaptiveInterval = p[K.ADAPTIVE] ?: true
        )
    }

    override suspend fun update(transform: (UiSettings) -> UiSettings) {
        store.edit { p ->
            val cur = UiSettings(
                ThemeMode.entries.firstOrNull { it.name == p[K.THEME] } ?: ThemeMode.SYSTEM,
                p[K.DYNAMIC] ?: true, p[K.INTERVAL] ?: 1_000L, p[K.ADAPTIVE] ?: true
            )
            val n = transform(cur)
            p[K.THEME] = n.theme.name; p[K.DYNAMIC] = n.dynamicColor
            p[K.INTERVAL] = n.intervalMs; p[K.ADAPTIVE] = n.adaptiveInterval
        }
    }
}
