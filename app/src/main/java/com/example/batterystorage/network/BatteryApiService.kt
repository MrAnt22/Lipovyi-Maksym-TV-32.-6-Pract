
package com.example.batterystorage.network

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface BatteryApiService {

    @GET("todos")
    suspend fun getBatteryRecords(
        @Query("userId") userId: Int = 1
    ): List<BatteryApiModel>

    @GET("todos/{id}")
    suspend fun getBatteryRecordById(
        @Path("id") id: Int
    ): BatteryApiModel
}
