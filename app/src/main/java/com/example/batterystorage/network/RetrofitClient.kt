
package com.example.batterystorage.network

import android.content.Context
import com.example.batterystorage.auth.AuthInterceptor
import com.example.batterystorage.auth.AuthTokenStore
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val BASE_URL =
        "https://jsonplaceholder.typicode.com/"

    fun createApiService(
        context: Context
    ): BatteryApiService {

        val tokenStore = AuthTokenStore(context)

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(
                AuthInterceptor(tokenStore)
            )
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(
                GsonConverterFactory.create()
            )
            .build()

        return retrofit.create(
            BatteryApiService::class.java
        )
    }
}
