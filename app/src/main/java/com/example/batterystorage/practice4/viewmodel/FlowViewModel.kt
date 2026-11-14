package com.example.batterystorage.practice4.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.flow.SensorFlows
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------- Стани для середнього рівня ----------
sealed interface MediumState {
    data object Loading : MediumState
    data class Data(val level: Int, val description: String) : MediumState
    data class Error(val message: String) : MediumState
}

// ---------- Стан для просунутого рівня ----------
data class AdvancedState(
    val charge: Int? = null,
    val temperature: Double? = null,
    val alert: String? = null,
    val retryInfo: String? = null,
    val error: String? = null
)

/**
 * Практичне заняття №13: Flow + Coroutines.
 *  - базовий рівень: збір холодного потоку з кнопкою старт/стоп;
 *  - середній: filter / sample / map / catch, дані у ViewModel (StateFlow);
 *  - просунутий: combine двох датчиків, retryWhen, гарячий потік (shareIn).
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class FlowViewModel : ViewModel() {

    // ================= БАЗОВИЙ РІВЕНЬ =================
    private val _basicValues = MutableStateFlow<List<Int>>(emptyList())
    val basicValues: StateFlow<List<Int>> = _basicValues.asStateFlow()

    private val _basicRunning = MutableStateFlow(false)
    val basicRunning: StateFlow<Boolean> = _basicRunning.asStateFlow()

    private var basicJob: Job? = null

    /**
     * Холодний потік не працює, доки його не "зберуть". Тому кожен старт
     * запускає нову корутину з collect, а стоп — скасовує її (cancel).
     */
    fun toggleBasic() {
        if (basicJob?.isActive == true) {
            basicJob?.cancel()
            _basicRunning.value = false
        } else {
            _basicRunning.value = true
            basicJob = viewModelScope.launch {
                SensorFlows.chargeLevelFlow().collect { value ->
                    // зберігаємо 8 останніх значень (найновіше — першим)
                    _basicValues.update { (listOf(value) + it).take(8) }
                }
            }
        }
    }

    // ================= СЕРЕДНІЙ РІВЕНЬ =================
    private val restartKey = MutableStateFlow(0)

    val mediumState: StateFlow<MediumState> = restartKey
        .flatMapLatest {
            // при кожному перезапуску беремо потік заново
            SensorFlows.unstableChargeFlow()
                .filter { it in 0..100 }        // відкидаємо некоректні значення
                .sample(1000)                    // не частіше 1 разу на секунду
                .map<Int, MediumState> { level ->
                    MediumState.Data(level, describe(level))   // трансформація
                }
                .catch { e ->                    // обробка помилки потоку
                    emit(MediumState.Error(e.message ?: "Невідома помилка"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MediumState.Loading)

    fun restartMedium() {
        restartKey.update { it + 1 }
    }

    private fun describe(level: Int) = when {
        level < 20 -> "Критично низький заряд"
        level < 60 -> "Середній заряд"
        else -> "Високий заряд"
    }

    // ================= ПРОСУНУТИЙ РІВЕНЬ =================
    private val retryInfo = MutableStateFlow<String?>(null)

    // ГАРЯЧИЙ потік: shareIn розділяє одне джерело між кількома підписниками
    // і тримає останнє значення (replay = 1).
    private val chargeHot = SensorFlows.chargeLevelFlow()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    private val temperatureHot = SensorFlows.temperatureFlow()
        .retryWhen { cause, attempt ->
            // автоматичне повторне підключення до датчика після збою
            if (attempt < 10) {
                retryInfo.value = "${cause.message}. Повтор №${attempt + 1}…"
                delay(1500)
                true
            } else false
        }
        .onEach { retryInfo.value = null }       // успішне значення — прибираємо повідомлення
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    val advancedState: StateFlow<AdvancedState> =
        combine(chargeHot, temperatureHot, retryInfo) { charge, temp, retry ->
            // combine видає новий результат при зміні БУДЬ-ЯКОГО з потоків
            val alert = when {
                temp > 40 -> "Перегрів: ${"%.1f".format(temp)} °C"
                charge < 20 -> "Низький заряд: $charge%"
                else -> null
            }
            AdvancedState(charge, temp, alert, retry)
        }
            .catch { emit(AdvancedState(error = it.message ?: "Помилка потоку")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdvancedState())
}
