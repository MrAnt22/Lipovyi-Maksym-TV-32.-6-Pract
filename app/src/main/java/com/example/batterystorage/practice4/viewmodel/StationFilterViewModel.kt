package com.example.batterystorage.practice4.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.practice4.data.BatteryStation
import com.example.batterystorage.practice4.data.StationRepository
import com.example.batterystorage.practice4.data.StationStatus
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Критерії сортування списку. */
enum class SortOption(val label: String) {
    NAME("За назвою"),
    TYPE("За типом"),
    POWER("За потужністю"),
    CHARGE("За зарядом"),
    DATE("За датою оновлення")
}

enum class PowerFilter(val label: String, val minKw: Int) {
    ALL("Будь-яка", 0),
    FROM_2000("від 2000 кВт", 2000),
    FROM_5000("від 5000 кВт", 5000)
}

data class StationFilters(
    val type: String? = null,
    val status: StationStatus? = null,
    val power: PowerFilter = PowerFilter.ALL,
    val sort: SortOption = SortOption.NAME
)

data class FilteredUiState(
    val stations: List<BatteryStation> = emptyList(),
    val totalCount: Int = 0,
    val isLoading: Boolean = true
)


@OptIn(FlowPreview::class)
class StationFilterViewModel : ViewModel() {

    private val allStations = MutableStateFlow<List<BatteryStation>>(emptyList())
    private val isLoading = MutableStateFlow(true)

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filters = MutableStateFlow(StationFilters())
    val filters: StateFlow<StationFilters> = _filters.asStateFlow()

    private val _selectedId = MutableStateFlow<Int?>(null)
    val selectedId: StateFlow<Int?> = _selectedId.asStateFlow()

    init {
        viewModelScope.launch {
            StationRepository.stations().collect {
                allStations.value = it
                isLoading.value = false
            }
        }
    }

    /** Типи технологій для чипів фільтра. */
    val availableTypes: StateFlow<List<String>> = allStations
        .map { list -> list.map { it.type }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState: StateFlow<FilteredUiState> = combine(
        allStations,
        _query.debounce(300),      // пошук не запускається на кожну літеру
        _filters,
        isLoading
    ) { all, query, filters, loading ->
        val filtered = all
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            .filter { filters.type == null || it.type == filters.type }
            .filter { filters.status == null || it.status == filters.status }
            .filter { it.powerKw >= filters.power.minKw }
            .let { list ->
                when (filters.sort) {
                    SortOption.NAME -> list.sortedBy { it.name }
                    SortOption.TYPE -> list.sortedWith(compareBy({ it.type }, { it.name }))
                    SortOption.POWER -> list.sortedByDescending { it.powerKw }
                    SortOption.CHARGE -> list.sortedByDescending { it.chargePercent }
                    SortOption.DATE -> list.sortedByDescending { it.lastUpdateMillis }
                }
            }
        FilteredUiState(filtered, all.size, loading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FilteredUiState())

    // ---------- Події від UI ----------
    fun onQueryChange(text: String) { _query.value = text }
    fun onTypeFilter(type: String?) { _filters.update { it.copy(type = type) } }
    fun onStatusFilter(status: StationStatus?) { _filters.update { it.copy(status = status) } }
    fun onPowerFilter(power: PowerFilter) { _filters.update { it.copy(power = power) } }
    fun onSortChange(sort: SortOption) { _filters.update { it.copy(sort = sort) } }

    /** Повторне натискання на вибрану станцію знімає вибір. */
    fun toggleSelect(id: Int) {
        _selectedId.update { if (it == id) null else id }
    }

    fun resetFilters() {
        _query.value = ""
        _filters.update { StationFilters(sort = it.sort) }
        _selectedId.value = null
    }
}
