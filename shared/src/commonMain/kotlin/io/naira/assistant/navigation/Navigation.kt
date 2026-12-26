package io.naira.assistant.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.naira.assistant.app.AppContainer
import io.naira.assistant.rememberAppContainer
import io.naira.assistant.features.customize.screens.CustomizeScreen
import io.naira.assistant.features.main.screens.MainScreen
import io.naira.assistant.features.splash.screens.SplashScreen
import io.naira.assistant.ui.theme.ThemeManager
import io.naira.assistant.ui.theme.rememberThemeManager

@Composable
fun AppScaffold(
    navController: NavHostController = rememberNavController(),
    themeManager: ThemeManager = rememberThemeManager(),
    container: AppContainer = rememberAppContainer(),
) {
    NavHost(
        navController = navController,
        startDestination = Route.Splash.route,
    ) {
        composable(Route.Splash.route) {
            SplashScreen(
                onSplashFinished = {
                    navController.navigate(Route.Main.route) {
                        popUpTo(Route.Splash.route) { inclusive = true }
                    }
                },
            )
        }
        composable(Route.Main.route) {
            MainScreen(
                themeManager = themeManager,
                container = container,
                onOpenCustomize = { navController.navigate(Route.Customize.route) },
            )
        }
        composable(Route.Customize.route) {
            CustomizeScreen(
                themeMode = themeManager.themeMode,
                onThemeModeChange = themeManager::setThemeMode,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
