package com.example.batterystorage.network

import com.google.gson.annotations.SerializedName

data class BatteryApiModel(
    @SerializedName("userId")
    val userId: Int,

    @SerializedName("id")
    val id: Int,

    @SerializedName("title")
    val title: String,

    @SerializedName("completed")
    val completed: Boolean
)
