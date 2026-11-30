
package com.example.batterystorage.auth

import android.content.Context

class AuthTokenStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(
            "battery_auth_preferences",
            Context.MODE_PRIVATE
        )

    fun saveToken(
        token: String,
        expiresAt: Long
    ) {
        preferences.edit()
            .putString("auth_token", token)
            .putLong("token_expires_at", expiresAt)
            .apply()
    }

    fun getToken(): String? {
        val token = preferences.getString(
            "auth_token",
            null
        )

        return if (
            !token.isNullOrBlank() &&
            !isTokenExpired()
        ) {
            token
        } else {
            null
        }
    }

    fun getExpirationTime(): Long {
        return preferences.getLong(
            "token_expires_at",
            0L
        )
    }

    fun isTokenExpired(): Boolean {
        val expiresAt = getExpirationTime()

        return expiresAt <= System.currentTimeMillis()
    }

    fun hasToken(): Boolean {
        return getToken() != null
    }

    fun clearToken() {
        preferences.edit()
            .remove("auth_token")
            .remove("token_expires_at")
            .apply()
    }
}
