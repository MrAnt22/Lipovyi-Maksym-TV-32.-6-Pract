package com.example.batterystorage.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.batterystorage.AuthScreen
import com.example.batterystorage.BatteryHistoryScreen
import com.example.batterystorage.BatteryInformationScreen
import com.example.batterystorage.BatteryRemoteScreen
import com.example.batterystorage.BatterySettingsScreen
import com.example.batterystorage.MainMenuScreen
import com.example.batterystorage.practice4.navigation.Practice4Routes
import com.example.batterystorage.practice4.navigation.practice4Graph
import com.example.batterystorage.practice4.viewmodel.StationsViewModel
import com.example.batterystorage.practice5.navigation.Practice5Routes
import com.example.batterystorage.practice5.navigation.practice5Graph
import com.example.batterystorage.ui.theme.BatteryStorageScreen
import com.example.batterystorage.viewmodel.AuthViewModel
import com.example.batterystorage.viewmodel.BatteryViewModel

@Composable
fun AppNavigation(

    onLogout: () -> Unit
) {
    val navController = rememberNavController()

    val batteryViewModel: BatteryViewModel = viewModel()
    val authViewModel: AuthViewModel = viewModel()
    val stationsViewModel: StationsViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = Screen.MainMenu.route
    ) {
        composable(Screen.MainMenu.route) {
            MainMenuScreen(
                onBatteryClick = {
                    navController.navigate(Screen.Battery.route)
                },
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                },
                onHistoryClick = {
                    navController.navigate(Screen.History.route)
                },
                onInformationClick = {
                    navController.navigate(Screen.Information.route)
                },
                onRemoteClick = {
                    navController.navigate(Screen.Remote.route)
                },
                onAuthClick = {
                    navController.navigate(Screen.Auth.route)
                },
                onFlowClick = {
                    navController.navigate(Practice4Routes.FLOW)
                },
                onStationsBasicClick = { navController.navigate(Practice4Routes.LIST_BASIC) },
                onStationsClick = { navController.navigate(Practice4Routes.LIST) },
                onStationsMapClick = { navController.navigate(Practice4Routes.MAP) },
                onSearchClick = { navController.navigate(Practice4Routes.SEARCH) },
                onFilterClick = { navController.navigate(Practice4Routes.FILTER) },
                onAdvancedClick = { navController.navigate(Practice4Routes.ADVANCED) },
                onGpsBasicClick = { navController.navigate(Practice4Routes.GPS_BASIC) },
                onGpsMediumClick = { navController.navigate(Practice4Routes.GPS_MEDIUM) },
                onGpsAdvancedClick = { navController.navigate(Practice4Routes.GPS_ADVANCED) },
                onSensorsClick = { navController.navigate(Practice5Routes.SENSORS) },
                onNotificationsClick = { navController.navigate(Practice5Routes.NOTIFICATIONS) },
                onChartsClick = { navController.navigate(Practice5Routes.CHARTS) },
                onComponentsClick = { navController.navigate(Practice5Routes.COMPONENTS) },
                onLogout = onLogout
            )
        }

        composable(Screen.Battery.route) {
            Column {
                Button(
                    onClick = {
                        navController.popBackStack()
                    },
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("Повернутися до меню")
                }

                BatteryStorageScreen(
                    onLogout = onLogout,
                    batteryViewModel = batteryViewModel
                )
            }
        }

        composable(Screen.Settings.route) {
            BatterySettingsScreen(
                onBackClick = {
                    navController.popBackStack()
                },
                batteryViewModel = batteryViewModel
            )
        }

        composable(Screen.History.route) {
            BatteryHistoryScreen(
                batteryViewModel = batteryViewModel,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Information.route) {
            BatteryInformationScreen(
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Remote.route) {
            BatteryRemoteScreen(
                batteryViewModel = batteryViewModel,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Auth.route) {
            AuthScreen(
                authViewModel = authViewModel,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        practice4Graph(navController, stationsViewModel)
        practice5Graph(navController)
    }
}
