package com.example.batterystorage.datasource

import com.example.batterystorage.network.BatteryApiModel
import com.example.batterystorage.network.BatteryApiService

class BatteryRemoteDataSource(
    private val apiService: BatteryApiService
) {

    suspend fun getRemoteRecords(
        userId: Int = 1
    ): List<BatteryApiModel> {
        return apiService.getBatteryRecords(userId)
    }

    suspend fun getRemoteRecordById(
        id: Int
    ): BatteryApiModel {
        return apiService.getBatteryRecordById(id)
    }
}
