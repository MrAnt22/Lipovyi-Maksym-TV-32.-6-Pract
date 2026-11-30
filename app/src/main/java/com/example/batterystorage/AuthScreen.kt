package com.example.batterystorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.batterystorage.viewmodel.AuthViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuthScreen(
    authViewModel: AuthViewModel,
    onBackClick: () -> Unit
) {
    val authState by authViewModel.uiState
        .collectAsStateWithLifecycle()

    var username by remember {
        mutableStateOf("")
    }

    var password by remember {
        mutableStateOf("")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Авторизація API",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Тестова токен-авторизація BatteryStorage",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedButton(
            onClick = onBackClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Повернутися до меню")
        }

        if (!authState.isAuthenticated) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Вхід до API",
                        style = MaterialTheme.typography.titleLarge
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Логін") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        visualTransformation =
                            PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            authViewModel.login(
                                username,
                                password
                            )
                        },
                        enabled = !authState.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Увійти")
                    }

                    if (authState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(
                                Alignment.CenterHorizontally
                            )
                        )

                        Text("Перевірка даних...")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Тестові облікові дані",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text("Логін: admin")
                    Text("Пароль: 123456")
                    Text("Термін дії токена: 60 хвилин")
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Авторизація успішна",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text("Статус: Авторизований")

                    Text(
                        text = "Тип токена: Mock Bearer Token"
                    )

                    Text(
                        text = "Токен збережено локально"
                    )

                    val expirationDate = remember(
                        authState.expiresAt
                    ) {
                        SimpleDateFormat(
                            "dd.MM.yyyy HH:mm:ss",
                            Locale.getDefault()
                        ).format(
                            Date(authState.expiresAt)
                        )
                    }

                    Text(
                        text = "Дійсний до: $expirationDate"
                    )

                    Button(
                        onClick = {
                            authViewModel.checkAuthentication()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Перевірити токен")
                    }


                    Button(
                        onClick = {
                            authViewModel.loadProtectedData()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Отримати захищені дані")
                    }

                    authState.protectedData?.let { data ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Захищена інформація",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(data)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            authViewModel.logout()
                            password = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Вийти з API")
                    }
                }
            }
        }

        authState.error?.let { error ->
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        authState.message?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
