package com.example.batterystorage.practice4.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.batterystorage.practice4.ui.FlowScreen
import com.example.batterystorage.practice4.ui.GpsMapAdvancedScreen
import com.example.batterystorage.practice4.ui.GpsMapBasicScreen
import com.example.batterystorage.practice4.ui.GpsMapMediumScreen
import com.example.batterystorage.practice4.ui.StationAdvancedScreen
import com.example.batterystorage.practice4.ui.StationBasicListScreen
import com.example.batterystorage.practice4.ui.StationDetailScreen
import com.example.batterystorage.practice4.ui.StationFilterScreen
import com.example.batterystorage.practice4.ui.StationListScreen
import com.example.batterystorage.practice4.ui.StationMapScreen
import com.example.batterystorage.practice4.ui.StationSearchScreen
import com.example.batterystorage.practice4.viewmodel.StationsViewModel

/** Маршрути практичної роботи №4. */
object Practice4Routes {
    // №13
    const val FLOW = "p4_flow"
    // №14
    const val LIST_BASIC = "p4_list_basic"
    const val LIST = "p4_list"
    const val DETAIL = "p4_detail/{id}"
    const val MAP = "p4_map"
    fun detail(id: Int) = "p4_detail/$id"
    // №15
    const val SEARCH = "p4_search"
    const val FILTER = "p4_filter"
    const val ADVANCED = "p4_advanced"
    // №16
    const val GPS_BASIC = "p4_gps_basic"
    const val GPS_MEDIUM = "p4_gps_medium"
    const val GPS_ADVANCED = "p4_gps_advanced"
}

/**
 * Додає екрани практичної №4 до NavHost.
 * stationsViewModel — спільний екземпляр для списків і мап (№14, №16 базовий/середній).
 * Екрани №15 та №16 (просунутий) створюють власну StationFilterViewModel.
 */
fun NavGraphBuilder.practice4Graph(
    navController: NavController,
    stationsViewModel: StationsViewModel
) {
    composable(Practice4Routes.FLOW) {
        FlowScreen(onBack = { navController.popBackStack() })
    }
    composable(Practice4Routes.LIST_BASIC) {
        StationBasicListScreen(
            viewModel = stationsViewModel,
            onBack = { navController.popBackStack() }
        )
    }
    composable(Practice4Routes.LIST) {
        StationListScreen(
            viewModel = stationsViewModel,
            onOpenDetails = { navController.navigate(Practice4Routes.detail(it)) },
            onBack = { navController.popBackStack() }
        )
    }
    composable(
        route = Practice4Routes.DETAIL,
        arguments = listOf(navArgument("id") { type = NavType.IntType })
    ) { entry ->
        StationDetailScreen(
            stationId = entry.arguments?.getInt("id") ?: -1,
            onBack = { navController.popBackStack() }
        )
    }
    composable(Practice4Routes.MAP) {
        StationMapScreen(
            viewModel = stationsViewModel,
            onBack = { navController.popBackStack() }
        )
    }

    // ----- №15 -----
    composable(Practice4Routes.SEARCH) {
        StationSearchScreen(onBack = { navController.popBackStack() })
    }
    composable(Practice4Routes.FILTER) {
        StationFilterScreen(onBack = { navController.popBackStack() })
    }
    composable(Practice4Routes.ADVANCED) {
        StationAdvancedScreen(onBack = { navController.popBackStack() })
    }

    // ----- №16 -----
    composable(Practice4Routes.GPS_BASIC) {
        GpsMapBasicScreen(
            viewModel = stationsViewModel,
            onBack = { navController.popBackStack() }
        )
    }
    composable(Practice4Routes.GPS_MEDIUM) {
        GpsMapMediumScreen(
            viewModel = stationsViewModel,
            onBack = { navController.popBackStack() }
        )
    }
    composable(Practice4Routes.GPS_ADVANCED) {
        GpsMapAdvancedScreen(onBack = { navController.popBackStack() })
    }
}
