package com.example.batterystorage.practice6.resources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel моніторингу ресурсів (заняття №26).
 *
 * Потік знімків запускається лише поки екран видимий (WhileSubscribed),
 * опитування йде на фоновому диспетчері [worker] (flowOn), а UI отримує
 * готові StateFlow. Інтервал і пауза змінюються «на льоту»: flatMapLatest
 * перезапускає цикл опитування з новими параметрами.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ResourceViewModel(
    private val sampler: ResourceSampler,
    private val prefs: UiSettingsStore,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    val settings: StateFlow<UiSettings> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UiSettings())

    private val _running = MutableStateFlow(true)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _history = MutableStateFlow(ResourceHistory())
    val history: StateFlow<ResourceHistory> = _history.asStateFlow()

    /** Фактичний інтервал з урахуванням адаптивного режиму (для показу користувачу). */
    private val _effectiveInterval = MutableStateFlow(1_000L)
    val effectiveInterval: StateFlow<Long> = _effectiveInterval.asStateFlow()

    val snapshot: StateFlow<ResourceSnapshot?> = combine(_running, settings) { run, s -> run to s }
        .flatMapLatest { (run, s) ->
            if (!run) emptyFlow()
            else flow {
                while (true) {
                    val snap = sampler.sample()
                    emit(snap)
                    val interval = if (s.adaptiveInterval) ResourceMath.adaptiveInterval(s.intervalMs, snap.batteryPercent, snap.charging) else s.intervalMs
                    _effectiveInterval.value = interval
                    delay(interval)
                }
            }
        }
        .flowOn(worker)
        .onEach { s -> _history.value = _history.value.add(s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), null)

    fun toggleRunning() { _running.value = !_running.value }
    fun setInterval(ms: Long) = viewModelScope.launch { prefs.update { it.copy(intervalMs = ms) } }
    fun setTheme(t: ThemeMode) = viewModelScope.launch { prefs.update { it.copy(theme = t) } }
    fun setDynamicColor(on: Boolean) = viewModelScope.launch { prefs.update { it.copy(dynamicColor = on) } }
    fun setAdaptive(on: Boolean) = viewModelScope.launch { prefs.update { it.copy(adaptiveInterval = on) } }
    fun clearHistory() { _history.value = ResourceHistory() }
}
