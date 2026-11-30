package com.example.batterystorage.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.data.BatteryCalculator
import com.example.batterystorage.database.BatteryDatabase
import com.example.batterystorage.database.BatteryEntity
import com.example.batterystorage.repository.BatteryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import com.example.batterystorage.datasource.BatteryLocalDataSource
import com.example.batterystorage.datasource.BatteryRemoteDataSource
import com.example.batterystorage.network.BatteryApiModel
import com.example.batterystorage.network.RetrofitClient
import kotlinx.coroutines.CancellationException
import com.example.batterystorage.network.NetworkErrorHandler
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

data class BatteryUiState(
    val batteryLevel: Int = 65,
    val capacity: Double = 100.0,
    val power: Double = 25.0,
    val status: String = "Очікування"
)

data class BatteryRemoteUiState(
    val records: List<BatteryApiModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val currentAttempt: Int = 0,
    val maxAttempts: Int = 3
)

class BatteryViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val calculator = BatteryCalculator()

    private val database = BatteryDatabase.getDatabase(application)

    private val localDataSource = BatteryLocalDataSource(
        database.batteryDao()
    )

    private val remoteDataSource = BatteryRemoteDataSource(
        RetrofitClient.createApiService(application)
    )

    private val repository = BatteryRepository(
        localDataSource = localDataSource,
        remoteDataSource = remoteDataSource
    )

    private val _uiState = MutableStateFlow(BatteryUiState())
    val uiState: StateFlow<BatteryUiState> = _uiState.asStateFlow()
    private val _remoteUiState = MutableStateFlow(BatteryRemoteUiState())

    val remoteUiState: StateFlow<BatteryRemoteUiState> =
        _remoteUiState.asStateFlow()

    val batteryHistory = repository.batteryHistory

    fun getHistorySortedByLevel(
        ascending: Boolean = true
    ): Flow<List<BatteryEntity>> {
        return repository.getHistorySortedByLevel(ascending)
    }

    fun getHistoryByStatus(
        status: String
    ): Flow<List<BatteryEntity>> {
        return repository.getHistoryByStatus(status)
    }

    val averageBatteryLevel: Flow<Double> =
        repository.getAverageBatteryLevel()

    init {
        viewModelScope.launch {
            val lastBattery = repository.getLastBatteryState()

            if (lastBattery != null) {
                _uiState.value = BatteryUiState(
                    batteryLevel = lastBattery.batteryLevel,
                    capacity = lastBattery.capacity,
                    power = lastBattery.power,
                    status = lastBattery.status
                )
            }
        }
    }

    private fun saveState(state: BatteryUiState) {
        viewModelScope.launch {
            repository.saveBatteryState(
                batteryLevel = state.batteryLevel,
                capacity = state.capacity,
                power = state.power,
                status = state.status
            )
        }
    }

    fun chargeBattery() {
        val current = _uiState.value

        val updated = current.copy(
            batteryLevel = calculator.chargeBattery(current.batteryLevel),
            status = "Заряджання"
        )

        _uiState.value = updated
        saveState(updated)
    }

    fun dischargeBattery() {
        val current = _uiState.value

        val updated = current.copy(
            batteryLevel = calculator.dischargeBattery(current.batteryLevel),
            status = "Розряджання"
        )

        _uiState.value = updated
        saveState(updated)
    }

    fun resetBattery() {
        val updated = BatteryUiState()

        _uiState.value = updated
        saveState(updated)
    }

    fun updateSettings(
        capacity: Double,
        power: Double,
        batteryLevel: Int
    ) {
        val updated = _uiState.value.copy(
            capacity = capacity,
            power = power,
            batteryLevel = batteryLevel,
            status = "Очікування"
        )

        _uiState.value = updated
        saveState(updated)
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }
    fun loadRemoteRecords() {
        if (_remoteUiState.value.isLoading) return

        viewModelScope.launch {
            val maxAttempts = 3

            _remoteUiState.value = _remoteUiState.value.copy(
                isLoading = true,
                error = null,
                currentAttempt = 0,
                maxAttempts = maxAttempts
            )

            for (attempt in 1..maxAttempts) {
                _remoteUiState.value = _remoteUiState.value.copy(
                    currentAttempt = attempt
                )

                try {
                    val records = repository.getRemoteBatteryRecords()

                    _remoteUiState.value = BatteryRemoteUiState(
                        records = records,
                        isLoading = false,
                        currentAttempt = attempt,
                        maxAttempts = maxAttempts
                    )

                    return@launch

                } catch (e: CancellationException) {
                    throw e

                } catch (e: Exception) {
                    val errorMessage =
                        NetworkErrorHandler.getErrorMessage(e)

                    val canRetry = when (e) {
                        is HttpException ->
                            e.code() == 429 || e.code() in 500..599

                        is IOException -> true

                        else -> false
                    }

                    if (!canRetry || attempt == maxAttempts) {
                        _remoteUiState.value =
                            _remoteUiState.value.copy(
                                isLoading = false,
                                error = errorMessage
                            )

                        return@launch
                    }

                    delay(attempt * 1000L)
                }
            }
        }
    }
}
