package com.appcloner.ui.navigation

sealed class Screen(val route: String) {
    data object AppList : Screen("app_list")
    data object Cloning : Screen("cloning/{packageName}") {
        fun createRoute(packageName: String) = "cloning/$packageName"
    }
    data object CloneManager : Screen("clone_manager")
    data object Settings : Screen("settings")
}
