package com.appcloner.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.appcloner.ui.applist.AppListScreen
import com.appcloner.ui.clonemanager.CloneManagerScreen
import com.appcloner.ui.cloning.CloningScreen

@Composable
fun AppNavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Screen.AppList.route
    ) {
        composable(Screen.AppList.route) {
            AppListScreen(
                onAppSelected = { packageName ->
                    navController.navigate(Screen.Cloning.createRoute(packageName))
                },
                onNavigateToClones = {
                    navController.navigate(Screen.CloneManager.route)
                }
            )
        }

        composable(
            route = Screen.Cloning.route,
            arguments = listOf(
                navArgument("packageName") { type = NavType.StringType }
            )
        ) {
            CloningScreen(
                onCloningComplete = { navController.popBackStack() },
                onCancel = { navController.popBackStack() }
            )
        }

        composable(Screen.CloneManager.route) {
            CloneManagerScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
