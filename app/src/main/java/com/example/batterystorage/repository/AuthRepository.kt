package com.example.batterystorage.repository

import com.example.batterystorage.auth.AuthTokenStore
import java.util.UUID

class AuthRepository(
    private val tokenStore: AuthTokenStore
) {

    fun login(
        username: String,
        password: String
    ): Result<String> {

        if (username.isBlank() || password.isBlank()) {
            return Result.failure(
                IllegalArgumentException(
                    "Заповніть логін та пароль"
                )
            )
        }

        if (
            username != "admin" ||
            password != "123456"
        ) {
            return Result.failure(
                IllegalArgumentException(
                    "Неправильний логін або пароль"
                )
            )
        }

        val token = UUID.randomUUID().toString()

        val expiresAt =
            System.currentTimeMillis() + 60 * 60 * 1000L

        tokenStore.saveToken(
            token = token,
            expiresAt = expiresAt
        )

        return Result.success(token)
    }

    fun getCurrentToken(): String? {
        return tokenStore.getToken()
    }

    fun isAuthenticated(): Boolean {
        return tokenStore.hasToken()
    }

    fun getExpirationTime(): Long {
        return tokenStore.getExpirationTime()
    }

    fun logout() {
        tokenStore.clearToken()
    }
}
