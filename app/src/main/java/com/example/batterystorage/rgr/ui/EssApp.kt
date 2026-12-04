package com.example.batterystorage.rgr.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.batterystorage.rgr.di.EssContainer
import com.example.batterystorage.rgr.ui.alarms.AlarmsScreen
import com.example.batterystorage.rgr.ui.alarms.AlarmsViewModel
import com.example.batterystorage.rgr.ui.analytics.AnalyticsScreen
import com.example.batterystorage.rgr.ui.analytics.AnalyticsViewModel
import com.example.batterystorage.rgr.ui.components.EssTheme
import com.example.batterystorage.rgr.ui.control.ControlScreen
import com.example.batterystorage.rgr.ui.control.ControlViewModel
import com.example.batterystorage.rgr.ui.dashboard.DashboardScreen
import com.example.batterystorage.rgr.ui.dashboard.DashboardViewModel
import com.example.batterystorage.rgr.ui.history.HistoryScreen
import com.example.batterystorage.rgr.ui.history.HistoryViewModel
import com.example.batterystorage.rgr.ui.unit.UnitDetailScreen
import com.example.batterystorage.rgr.ui.unit.UnitDetailViewModel

/** Маршрути навігації модуля РГР. */
sealed class EssRoute(val route: String, val title: String, val icon: ImageVector?) {
    data object Dashboard : EssRoute("ess_dashboard", "Огляд", Icons.Filled.Home)
    data object History : EssRoute("ess_history", "Журнал", Icons.AutoMirrored.Filled.List)
    data object Analytics : EssRoute("ess_analytics", "Аналітика", Icons.Filled.DateRange)
    data object Control : EssRoute("ess_control", "Керування", Icons.Filled.Settings)
    data object Alarms : EssRoute("ess_alarms", "Тривоги", Icons.Filled.Notifications)
    data object UnitDetail : EssRoute("ess_unit/{unitId}", "Стійка", null) {
        fun of(id: Int) = "ess_unit/$id"
    }

    companion object {
        // getter, а не поле: інакше при ініціалізації sealed-класу об'єкти ще null
        val bottom: List<EssRoute> get() = listOf(Dashboard, History, Analytics, Control, Alarms)
    }
}

/**
 * Кореневий екран РГР: Scaffold з верхньою панеллю, нижньою навігацією на 5 розділів
 * і вкладеним NavHost. Рушій моделювання працює, поки екран РГР відкритий.
 */
@Composable
fun EssApp(container: EssContainer, onExit: () -> Unit, startRunning: Boolean = true, siteName: String? = null) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val settings by container.engine.settings.collectAsStateWithLifecycle()
    val unack by container.repository.observeUnacknowledgedCount().collectAsStateWithLifecycle(0)

    DisposableEffect(container) {
        if (startRunning) container.engine.setRunning(true)
        onDispose { container.engine.setRunning(false) }
    }

    val isDetail = current == EssRoute.UnitDetail.route
    EssChrome(
        title = if (isDetail) "Стійка ${backStack?.arguments?.getInt("unitId") ?: ""}"
        else "СНЕ · " + (EssRoute.bottom.firstOrNull { it.route == current }?.title ?: ""),
        currentRoute = current,
        unacknowledged = unack,
        onBack = { if (isDetail) nav.popBackStack() else onExit() },
        onTab = { nav.navigateTab(it.route) },
        subtitle = siteName
    ) { padding ->
        NavHost(nav, startDestination = EssRoute.Dashboard.route, modifier = Modifier.padding(padding)) {
            composable(EssRoute.Dashboard.route) {
                val vm: DashboardViewModel = viewModel(factory = container.factory)
                DashboardScreen(
                    vm, settings,
                    onUnitClick = { nav.navigate(EssRoute.UnitDetail.of(it)) },
                    onAlarmsClick = { nav.navigateTab(EssRoute.Alarms.route) },
                    onToggleRunning = { container.engine.setRunning(it) }
                )
            }
            composable(EssRoute.History.route) {
                HistoryScreen(viewModel<HistoryViewModel>(factory = container.factory))
            }
            composable(EssRoute.Analytics.route) {
                AnalyticsScreen(viewModel<AnalyticsViewModel>(factory = container.factory), settings)
            }
            composable(EssRoute.Control.route) {
                ControlScreen(viewModel<ControlViewModel>(factory = container.factory))
            }
            composable(EssRoute.Alarms.route) {
                AlarmsScreen(viewModel<AlarmsViewModel>(factory = container.factory))
            }
            composable(
                EssRoute.UnitDetail.route,
                arguments = listOf(navArgument("unitId") { type = NavType.IntType })
            ) { entry ->
                val id = entry.arguments?.getInt("unitId") ?: 1
                UnitDetailScreen(viewModel<UnitDetailViewModel>(key = "unit_$id", factory = container.unitFactory(id)))
            }
        }
    }
}

/**
 * «Оболонка» екранів РГР: тема, верхня панель з кнопкою «Назад» і нижня навігація
 * з лічильником непідтверджених тривог. Винесена окремо, щоб її можна було
 * використати і в навігації, і в тестах та знімках екранів.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EssChrome(
    title: String,
    currentRoute: String?,
    unacknowledged: Int,
    onBack: () -> Unit,
    onTab: (EssRoute) -> Unit,
    subtitle: String? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    EssTheme {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(title)
                            subtitle?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    EssRoute.bottom.forEach { r ->
                        NavigationBarItem(
                            selected = currentRoute == r.route,
                            onClick = { onTab(r) },
                            icon = {
                                if (r == EssRoute.Alarms && unacknowledged > 0) {
                                    BadgedBox(badge = { Badge { Text("$unacknowledged") } }) { Icon(r.icon!!, r.title) }
                                } else Icon(r.icon!!, r.title)
                            },
                            label = { Text(r.title, maxLines = 1) },
                            modifier = Modifier.testTag("tab_${r.route}")
                        )
                    }
                }
            },
            content = content
        )
    }
}

/** Перехід між вкладками без накопичення стеку і зі збереженням стану вкладок. */
private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
