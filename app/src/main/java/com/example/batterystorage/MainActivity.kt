package com.example.batterystorage

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.batterystorage.navigation.AppNavigation
import com.example.batterystorage.practice5.notifications.AlertActions
import com.example.batterystorage.practice5.notifications.NotificationHelper
import com.example.batterystorage.ui.theme.BatteryStorageTheme
import com.example.batterystorage.ui.theme.LoginScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAlertIntent(intent)

        setContent {
            BatteryStorageTheme {

                var isLoggedIn by remember {
                    mutableStateOf(false)
                }

                if (isLoggedIn) {
                    AppNavigation(
                        onLogout = {
                            isLoggedIn = false
                        }
                    )
                } else {
                    LoginScreen(
                        onLoginSuccess = {
                            isLoggedIn = true
                        }
                    )
                }
            }
        }
    }

    // Практична №5: дія «Деталі» у сповіщенні відкриває застосунок і позначає тривогу переглянутою
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAlertIntent(intent)
    }

    private fun handleAlertIntent(intent: Intent?) {
        val id = intent?.getIntExtra(NotificationHelper.EXTRA_ALERT_ID, -1) ?: -1
        if (id >= 0) AlertActions.markViewed(this, id)
    }
}
