package com.example.batterystorage.auth

class ProtectedBatteryResource(
    private val tokenStore: AuthTokenStore
) {

    fun getBatteryData(token: String?): Result<String> {
        val savedToken = tokenStore.getToken()

        if (savedToken == null) {
            return Result.failure(
                IllegalStateException(
                    "Доступ заборонено. Необхідно авторизуватися"
                )
            )
        }

        if (token.isNullOrBlank() || token != savedToken) {
            return Result.failure(
                IllegalStateException(
                    "Помилка 401: недійсний токен"
                )
            )
        }

        return Result.success(
            """
            Система: Battery Storage
            Тип: Накопичувач електроенергії
            Ємність: 100 кВт·год
            Номінальна потужність: 25 кВт
            Режим: Моніторинг
            Доступ: Дозволено
            """.trimIndent()
        )
    }
}
