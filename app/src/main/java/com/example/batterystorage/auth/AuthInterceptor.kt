package com.example.batterystorage.auth

import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val tokenStore: AuthTokenStore
) : Interceptor {

    override fun intercept(
        chain: Interceptor.Chain
    ): Response {

        val originalRequest = chain.request()
        val token = tokenStore.getToken()

        val requestBuilder = originalRequest
            .newBuilder()

        if (!token.isNullOrBlank()) {
            requestBuilder.header(
                "Authorization",
                "Bearer $token"
            )
        }

        val request = requestBuilder.build()

        return chain.proceed(request)
    }
}
