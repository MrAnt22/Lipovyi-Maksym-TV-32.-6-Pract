package com.example.batterystorage.datasource

import com.example.batterystorage.database.BatteryDao
import com.example.batterystorage.database.BatteryEntity
import kotlinx.coroutines.flow.Flow

class BatteryLocalDataSource(
    private val batteryDao: BatteryDao
) {

    fun getBatteryHistory(): Flow<List<BatteryEntity>> {
        return batteryDao.getAllHistory()
    }

    suspend fun getLastBattery(): BatteryEntity? {
        return batteryDao.getLastBattery()
    }

    suspend fun insertBattery(battery: BatteryEntity) {
        batteryDao.insertBattery(battery)
    }

    suspend fun clearHistory() {
        batteryDao.deleteAllHistory()
    }
}
