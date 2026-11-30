package com.example.batterystorage.repository

import com.example.batterystorage.database.BatteryEntity
import com.example.batterystorage.datasource.BatteryLocalDataSource
import com.example.batterystorage.datasource.BatteryRemoteDataSource
import com.example.batterystorage.network.BatteryApiModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BatteryRepository(
    private val localDataSource: BatteryLocalDataSource,
    private val remoteDataSource: BatteryRemoteDataSource
) {

    val batteryHistory: Flow<List<BatteryEntity>> =
        localDataSource.getBatteryHistory()

    suspend fun saveBatteryState(
        batteryLevel: Int,
        capacity: Double,
        power: Double,
        status: String
    ) {
        val battery = BatteryEntity(
            batteryLevel = batteryLevel,
            capacity = capacity,
            power = power,
            status = status
        )

        localDataSource.insertBattery(battery)
    }

    suspend fun getLastBatteryState(): BatteryEntity? {
        return localDataSource.getLastBattery()
    }

    suspend fun clearHistory() {
        localDataSource.clearHistory()
    }

    fun getHistorySortedByLevel(
        ascending: Boolean = true
    ): Flow<List<BatteryEntity>> {
        return batteryHistory.map { history ->
            if (ascending) {
                history.sortedBy { it.batteryLevel }
            } else {
                history.sortedByDescending { it.batteryLevel }
            }
        }
    }

    fun getHistoryByStatus(
        status: String
    ): Flow<List<BatteryEntity>> {
        return batteryHistory.map { history ->
            history.filter {
                it.status.equals(status, ignoreCase = true)
            }
        }
    }

    fun getAverageBatteryLevel(): Flow<Double> {
        return batteryHistory.map { history ->
            if (history.isEmpty()) {
                0.0
            } else {
                history.map { it.batteryLevel }.average()
            }
        }
    }

    suspend fun getRemoteBatteryRecords(
        userId: Int = 1
    ): List<BatteryApiModel> {
        return remoteDataSource.getRemoteRecords(userId)
    }

    suspend fun getRemoteBatteryRecordById(
        id: Int
    ): BatteryApiModel {
        return remoteDataSource.getRemoteRecordById(id)
    }
}
