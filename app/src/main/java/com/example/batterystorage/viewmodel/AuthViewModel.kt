package com.example.batterystorage.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterystorage.auth.AuthTokenStore
import com.example.batterystorage.repository.AuthRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.example.batterystorage.auth.ProtectedBatteryResource

data class AuthUiState(
    val isAuthenticated: Boolean = false,
    val isLoading: Boolean = false,
    val token: String? = null,
    val expiresAt: Long = 0L,
    val error: String? = null,
    val message: String? = null,
    val protectedData: String? = null
)

class AuthViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val tokenStore = AuthTokenStore(application)

    private val repository = AuthRepository(tokenStore)

    private val protectedResource = ProtectedBatteryResource(
        tokenStore
    )

    private val _uiState = MutableStateFlow(
        AuthUiState(
            isAuthenticated = repository.isAuthenticated(),
            token = repository.getCurrentToken(),
            expiresAt = repository.getExpirationTime()
        )
    )

    val uiState: StateFlow<AuthUiState> =
        _uiState.asStateFlow()

    fun login(
        username: String,
        password: String
    ) {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null,
                message = null
            )

            delay(600)

            val result = repository.login(
                username,
                password
            )

            result.onSuccess { token ->
                _uiState.value = AuthUiState(
                    isAuthenticated = true,
                    isLoading = false,
                    token = token,
                    expiresAt = repository.getExpirationTime(),
                    message = "Авторизація успішна"
                )
            }

            result.onFailure { exception ->
                _uiState.value = AuthUiState(
                    isAuthenticated = false,
                    isLoading = false,
                    error = exception.message
                        ?: "Помилка авторизації"
                )
            }
        }
    }

    fun logout() {
        repository.logout()

        _uiState.value = AuthUiState(
            message = "Вихід виконано"
        )
    }

    fun checkAuthentication() {
        val token = repository.getCurrentToken()

        if (token == null) {
            _uiState.value = AuthUiState(
                error = "Токен відсутній або термін його дії закінчився"
            )
        } else {
            _uiState.value = _uiState.value.copy(
                isAuthenticated = true,
                token = token,
                expiresAt = repository.getExpirationTime(),
                error = null,
                message = "Токен дійсний"
            )
        }
    }
    fun loadProtectedData() {
        val token = repository.getCurrentToken()

        val result = protectedResource.getBatteryData(token)

        result.onSuccess { data ->
            _uiState.value = _uiState.value.copy(
                protectedData = data,
                error = null,
                message = "Доступ до захищеного ресурсу дозволено"
            )
        }

        result.onFailure { exception ->
            _uiState.value = AuthUiState(
                error = exception.message
                    ?: "Помилка доступу до ресурсу"
            )
        }
    }
}
