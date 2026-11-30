package com.example.batterystorage.practice4.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.data.BatteryStation
import com.example.batterystorage.practice4.data.StationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Стан списку станцій для UI. */
data class StationsUiState(
    val stations: List<BatteryStation> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * ViewModel для списків і мапи станцій накопичення енергії (заняття №14).
 * selectedId спільний для списку та мапи — на ньому тримається
 * двостороння синхронізація.
 */
class StationsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(StationsUiState())
    val uiState: StateFlow<StationsUiState> = _uiState.asStateFlow()

    private val _selectedId = MutableStateFlow<Int?>(null)
    val selectedId: StateFlow<Int?> = _selectedId.asStateFlow()

    init {
        // Дані надходять як холодний Flow із репозиторію
        viewModelScope.launch {
            StationRepository.stations().collect { list ->
                _uiState.value = StationsUiState(stations = list, isLoading = false)
            }
        }
    }

    fun select(id: Int?) {
        _selectedId.value = id
    }
}
