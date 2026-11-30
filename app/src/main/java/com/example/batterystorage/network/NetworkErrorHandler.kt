package com.example.batterystorage.network

import retrofit2.HttpException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.io.IOException

object NetworkErrorHandler {

    fun getErrorMessage(exception: Exception): String {
        return when (exception) {

            is SocketTimeoutException ->
                "Час очікування відповіді завершився. Спробуйте ще раз."

            is UnknownHostException ->
                "Не вдалося знайти сервер. Перевірте інтернет-з'єднання."

            is HttpException -> {
                when (exception.code()) {
                    400 -> "Помилка 400: некоректний запит"
                    401 -> "Помилка 401: необхідна авторизація"
                    403 -> "Помилка 403: доступ заборонено"
                    404 -> "Помилка 404: ресурс не знайдено"
                    429 -> "Помилка 429: забагато запитів"
                    in 500..599 ->
                        "Помилка сервера (${exception.code()}). Спробуйте пізніше."
                    else ->
                        "HTTP-помилка: ${exception.code()}"
                }
            }

            is IOException ->
                "Помилка мережі. Перевірте підключення та повторіть спробу."

            else ->
                "Не вдалося завантажити дані. Спробуйте ще раз."
        }
    }
}
