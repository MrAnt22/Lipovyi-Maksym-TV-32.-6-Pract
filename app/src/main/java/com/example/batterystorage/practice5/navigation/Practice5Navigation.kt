package com.example.batterystorage.practice5.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.batterystorage.practice5.charts.ChartsScreen
import com.example.batterystorage.practice5.components.ComponentsScreen
import com.example.batterystorage.practice5.notifications.NotificationsScreen
import com.example.batterystorage.practice5.sensors.SensorScreen

/** Маршрути практичної роботи №5 (заняття 17–20). */
object Practice5Routes {
    const val SENSORS = "p5_sensors"             // №17
    const val NOTIFICATIONS = "p5_notifications" // №18
    const val CHARTS = "p5_charts"               // №19
    const val COMPONENTS = "p5_components"       // №20
}

/** Додає екрани практичної №5 до NavHost. Кожен екран має вкладки трьох рівнів складності. */
fun NavGraphBuilder.practice5Graph(navController: NavController) {
    composable(Practice5Routes.SENSORS) { SensorScreen(onBack = { navController.popBackStack() }) }
    composable(Practice5Routes.NOTIFICATIONS) { NotificationsScreen(onBack = { navController.popBackStack() }) }
    composable(Practice5Routes.CHARTS) { ChartsScreen(onBack = { navController.popBackStack() }) }
    composable(Practice5Routes.COMPONENTS) { ComponentsScreen(onBack = { navController.popBackStack() }) }
}
