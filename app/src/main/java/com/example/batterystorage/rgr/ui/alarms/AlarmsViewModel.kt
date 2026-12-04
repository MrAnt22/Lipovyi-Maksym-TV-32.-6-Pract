package com.example.batterystorage.rgr.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.local.Alarm
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.data.repository.SyncRepository
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.domain.Severity
import com.example.batterystorage.rgr.ui.components.countUk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AlarmTab(val title: String) { ACTIVE("Активні"), HISTORY("Журнал") }

data class SyncUiState(
    val inProgress: Boolean = false,
    val pending: Int = 0,
    val lastMessage: String? = null,
    val lastError: Boolean = false,
    val lastSyncAt: Long? = null
)

data class AlarmsUiState(
    val tab: AlarmTab = AlarmTab.ACTIVE,
    val minSeverity: Severity = Severity.INFO,
    val alarms: List<Alarm> = emptyList(),
    val unacknowledged: Int = 0,
    val sync: SyncUiState = SyncUiState()
)

/**
 * Модуль 5 — тривоги та обмін із сервером. Список тривог фільтрується за вкладкою
 * і мінімальною критичністю; підтвердження записується в Room, тому стан
 * зберігається між запусками. Кнопка синхронізації вивантажує телеметрію через Retrofit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AlarmsViewModel(
    private val repository: EssRepository,
    private val sync: SyncRepository,
    private val clock: () -> Long
) : ViewModel() {

    private val tab = MutableStateFlow(AlarmTab.ACTIVE)
    private val minSeverity = MutableStateFlow(Severity.INFO)
    private val syncState = MutableStateFlow(SyncUiState())

    private val list = tab.flatMapLatest { t ->
        if (t == AlarmTab.ACTIVE) repository.observeActiveAlarms() else repository.observeAlarmHistory(HISTORY_LIMIT)
    }

    val uiState: StateFlow<AlarmsUiState> = combine(
        tab, minSeverity, list, repository.observeUnacknowledgedCount(),
        combine(syncState, repository.observeUnsyncedCount()) { s, pending -> s.copy(pending = pending) }
    ) { t, sev, alarms, unack, s ->
        AlarmsUiState(t, sev, alarms.filter { it.severity.weight >= sev.weight }, unack, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsUiState())

    fun selectTab(t: AlarmTab) { tab.value = t }
    fun selectSeverity(s: Severity) { minSeverity.value = s }

    fun acknowledge(id: Long) = viewModelScope.launch { repository.acknowledgeAlarm(id, clock()) }
    fun acknowledgeAll() = viewModelScope.launch { repository.acknowledgeAll(clock()) }

    fun syncNow() {
        if (syncState.value.inProgress) return
        syncState.update { it.copy(inProgress = true, lastMessage = null, lastError = false) }
        viewModelScope.launch {
            val result = sync.syncPending()
            syncState.update {
                when (result) {
                    is SyncResult.Success -> it.copy(
                        inProgress = false, lastError = false, lastSyncAt = System.currentTimeMillis(),
                        lastMessage = "Вивантажено ${countUk(result.uploaded, "запис", "записи", "записів")} " +
                            "(${countUk(result.batches, "пакет", "пакети", "пакетів")})"
                    )
                    SyncResult.NothingToSync -> it.copy(inProgress = false, lastError = false, lastMessage = "Нових даних немає")
                    is SyncResult.Failure -> it.copy(
                        inProgress = false, lastError = true,
                        lastMessage = "${result.message} (спроб: ${result.attempts}, вивантажено: ${result.uploaded})"
                    )
                }
            }
        }
    }

    companion object { const val HISTORY_LIMIT = 200 }
}
