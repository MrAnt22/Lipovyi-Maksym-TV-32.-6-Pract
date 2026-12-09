package com.example.batterystorage.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.example.batterystorage.practice6.navigation.practice6Graph
import com.example.batterystorage.rgr.di.EssContainer
import com.example.batterystorage.rgr.ui.EssApp
import com.example.batterystorage.UserPreferences
import com.example.batterystorage.rgr.settings.DataStoreProductSettings
import com.example.batterystorage.rgr.sites.EssSite
import com.example.batterystorage.rgr.sites.SiteCatalog
import com.example.batterystorage.rgr.sync.EssSyncWorker
import com.example.batterystorage.rgr.ui.settings.SettingsActions
import com.example.batterystorage.rgr.ui.settings.SettingsScreen
import com.example.batterystorage.rgr.ui.settings.SettingsViewModel
import com.example.batterystorage.rgr.ui.sites.SitesScreen
import com.example.batterystorage.rgr.ui.sites.SitesViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.first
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

    val context = LocalContext.current
    val productSettings = remember { DataStoreProductSettings(context) }
    val userPreferences = remember { UserPreferences(context) }
    val userName by produceState("") { value = userPreferences.getName() }
    val userEmail by produceState("") { value = userPreferences.getEmail() }

    // Фонова синхронізація відновлюється за збереженими налаштуваннями при кожному вході
    LaunchedEffect(Unit) {
        val s = productSettings.settings.first()
        EssSyncWorker.schedule(context, s.backgroundSyncEnabled, s.syncIntervalMinutes)
    }

    NavHost(
        navController = navController,
        startDestination = ProductRoutes.SITES
    ) {
        // ---------------- Продукт ----------------
        composable(ProductRoutes.SITES) {
            val vm: SitesViewModel = viewModel(factory = viewModelFactory {
                initializer {
                    SitesViewModel(SiteCatalog.all()) { site ->
                        if (EssContainer.hasData(context, site)) EssContainer.get(context, site).repository.lastAverageSoc() else null
                    }
                }
            })
            SitesScreen(
                viewModel = vm, userName = userName,
                onOpenSite = { navController.navigate(ProductRoutes.site(it)) },
                onOpenPassport = { navController.navigate("p4_detail/$it") },
                onSettings = { navController.navigate(ProductRoutes.SETTINGS) }
            )
        }
        composable(
            ProductRoutes.SITE,
            arguments = listOf(navArgument("siteId") { type = NavType.IntType })
        ) { entry ->
            val site = SiteCatalog.byId(entry.arguments?.getInt("siteId") ?: EssSite.PRIMARY_ID) ?: SiteCatalog.primary
            EssApp(
                container = EssContainer.get(context, site),
                onExit = { navController.popBackStack() },
                siteName = site.name
            )
        }
        composable(ProductRoutes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
                initializer {
                    SettingsViewModel(productSettings) { enabled, minutes -> EssSyncWorker.schedule(context, enabled, minutes) }
                }
            })
            SettingsScreen(
                vm, userName, userEmail,
                SettingsActions(
                    onBack = { navController.popBackStack() },
                    onDemos = { navController.navigate(Screen.MainMenu.route) },
                    onLogout = onLogout,
                    showDemos = com.example.batterystorage.BuildConfig.SHOW_DEMOS
                )
            )
        }

        // ---------------- Для розробника: екрани практичних робіт № 1–6 ----------------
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
                onLogout = { navController.popBackStack() },
                onPractice6 = { navController.navigate(it) }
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
        practice6Graph(navController)
    }
}
