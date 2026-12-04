package com.example.batterystorage.navigation

sealed class Screen(val route: String) {
    data object MainMenu : Screen("main_menu")
    data object Battery : Screen("battery")
    data object Settings : Screen("settings")
    data object History : Screen("history")
    data object Information : Screen("information")
    data object Remote : Screen("remote")
    data object Auth : Screen("auth")
}

/** Маршрути продукту (РГР). Екрани практичних робіт лишаються доступними з розділу «Для розробника». */
object ProductRoutes {
    const val SITES = "product_sites"
    const val SITE = "product_site/{siteId}"
    const val SETTINGS = "product_settings"
    fun site(id: Int) = "product_site/$id"
}
