package com.example.batterystorage.rgr.ui.control

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.rgr.data.repository.ControlCommand
import com.example.batterystorage.rgr.data.repository.EssEngine
import com.example.batterystorage.rgr.data.repository.EssRepository
import com.example.batterystorage.rgr.data.repository.InvalidSettingsException
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.OperatingMode
import com.example.batterystorage.rgr.domain.SettingsValidator
import com.example.batterystorage.rgr.domain.StorageUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/** Стан форми: значення полів як текст (щоб показувати помилки введення) і помилки по полях. */
data class ControlForm(
    val mode: OperatingMode = OperatingMode.PEAK_SHAVING,
    val manualPower: String = "150",
    val peakThreshold: String = "320",
    val socMin: String = "10",
    val socMax: String = "95",
    val errors: Map<String, String> = emptyMap(),
    val dirty: Boolean = false,
    val message: String? = null
)

/**
 * Модуль 4 — керування режимами. Форма редагується локально, а при натисканні
 * «Застосувати» значення перевіряються [SettingsValidator], передаються в [EssEngine]
 * і записуються в журнал команд (таблиця control_commands).
 */
class ControlViewModel(
    private val engine: EssEngine,
    repository: EssRepository
) : ViewModel() {

    private val _form = MutableStateFlow(engine.settings.value.toForm())
    val form: StateFlow<ControlForm> = _form.asStateFlow()

    val applied: StateFlow<ControlSettings> = engine.settings
    val commands: StateFlow<List<ControlCommand>> =
        repository.observeCommands(20).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val units: StateFlow<List<StorageUnit>> =
        repository.observeUnits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectMode(mode: OperatingMode) = _form.update { it.copy(mode = mode, dirty = true, message = null) }
    fun setManualPower(v: String) = _form.update { it.copy(manualPower = v, dirty = true, errors = it.errors - SettingsValidator.FIELD_MANUAL) }
    fun setPeakThreshold(v: String) = _form.update { it.copy(peakThreshold = v, dirty = true, errors = it.errors - SettingsValidator.FIELD_THRESHOLD) }
    fun setSocMin(v: String) = _form.update { it.copy(socMin = v, dirty = true, errors = it.errors - SettingsValidator.FIELD_SOC_MIN) }
    fun setSocMax(v: String) = _form.update { it.copy(socMax = v, dirty = true, errors = it.errors - SettingsValidator.FIELD_SOC_MAX) }

    /** Скидає форму до чинних налаштувань. */
    fun reset() = _form.update { engine.settings.value.toForm() }

    fun apply() {
        val f = _form.value
        val parseErrors = linkedMapOf<String, String>()
        fun num(text: String, field: String): Double =
            SettingsValidator.parse(text) ?: run { parseErrors[field] = "Введіть число"; Double.NaN }

        val candidate = engine.settings.value.copy(
            mode = f.mode,
            manualPowerKw = num(f.manualPower, SettingsValidator.FIELD_MANUAL),
            peakThresholdKw = num(f.peakThreshold, SettingsValidator.FIELD_THRESHOLD),
            socMin = num(f.socMin, SettingsValidator.FIELD_SOC_MIN),
            socMax = num(f.socMax, SettingsValidator.FIELD_SOC_MAX)
        )
        if (parseErrors.isNotEmpty()) {
            _form.update { it.copy(errors = parseErrors, message = null) }
            return
        }
        viewModelScope.launch {
            engine.applySettings(candidate, note = "Оператор: ${candidate.mode.title}")
                .onSuccess { _form.update { candidate.toForm().copy(message = "Команду застосовано: ${candidate.mode.title}") } }
                .onFailure { e ->
                    val errors = (e as? InvalidSettingsException)?.errors ?: mapOf("general" to (e.message ?: "Помилка"))
                    _form.update { it.copy(errors = errors, message = null) }
                }
        }
    }

    fun setUnitEnabled(unitId: Int, enabled: Boolean) {
        viewModelScope.launch { engine.setUnitEnabled(unitId, enabled) }
    }

    fun consumeMessage() = _form.update { it.copy(message = null) }

    companion object {
        private fun Double.plain(): String =
            if (this % 1.0 == 0.0) this.toLong().toString() else String.format(Locale.US, "%.1f", this)

        fun ControlSettings.toForm() = ControlForm(
            mode = mode,
            manualPower = manualPowerKw.plain(),
            peakThreshold = peakThresholdKw.plain(),
            socMin = socMin.plain(),
            socMax = socMax.plain()
        )
    }
}
