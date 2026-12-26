package io.naira.assistant.features.main.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.naira.assistant.features.chat.screens.ChatScreen
import io.naira.assistant.features.home.screens.HomeScreen
import io.naira.assistant.features.main.components.Drawer
import io.naira.assistant.features.main.components.DrawerAction
import io.naira.assistant.features.main.components.Header
import io.naira.assistant.features.main.components.MainTab
import io.naira.assistant.features.main.components.NairaBottomBar
import io.naira.assistant.features.main.components.NairaNavRail
import io.naira.assistant.features.recent.screens.RecentScreen
import io.naira.assistant.features.settings.screens.SettingsScreen
import io.naira.assistant.navigation.Route
import io.naira.assistant.ui.theme.ThemeManager
import kotlinx.coroutines.launch

private val ExpandedWidthThreshold = 840.dp

@Composable
fun MainScreen(
    themeManager: ThemeManager,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val onMenuClick: () -> Unit = { scope.launch { drawerState.open() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RectangleShape,
                windowInsets = WindowInsets(0),
            ) {
                Drawer(
                    selected = when (currentRoute) {
                        Route.Settings.route -> DrawerAction.SETTINGS
                        else -> null
                    },
                    onAction = { action ->
                        when (action) {
                            DrawerAction.SETTINGS -> navController.navigateToTab(MainTab.Settings)
                            else -> Unit
                        }
                        scope.launch { drawerState.close() }
                    },
                )
            }
        },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= ExpandedWidthThreshold

            if (isExpanded) {
                // Split layout: persistent vertical nav on the left, no floating action button.
                Row(modifier = Modifier.fillMaxSize()) {
                    NairaNavRail(
                        currentRoute = currentRoute,
                        onTabSelected = { tab -> navController.navigateToTab(tab) },
                        onMicClick = { navController.navigateToTab(MainTab.Chat) },
                    )
                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.background,
                        topBar = {
                            Header(
                                modifier = Modifier.statusBarsPadding(),
                                onMenuClick = onMenuClick,
                            )
                        },
                    ) { innerPadding ->
                        MainNavHost(
                            navController = navController,
                            themeManager = themeManager,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        )
                    }
                }
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        Header(
                            modifier = Modifier.statusBarsPadding(),
                            onMenuClick = onMenuClick,
                        )
                    },
                    bottomBar = {
                        NairaBottomBar(
                            currentRoute = currentRoute,
                            onTabSelected = { tab -> navController.navigateToTab(tab) },
                            onFabClick = { navController.navigateToTab(MainTab.Chat) },
                        )
                    },
                ) { innerPadding ->
                    MainNavHost(
                        navController = navController,
                        themeManager = themeManager,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun MainNavHost(
    navController: NavHostController,
    themeManager: ThemeManager,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Route.Home.route,
        modifier = modifier,
    ) {
        composable(Route.Home.route) { HomeScreen() }
        composable(Route.Chat.route) { ChatScreen() }
        composable(Route.Recent.route) { RecentScreen() }
        composable(Route.Settings.route) { SettingsScreen(themeManager = themeManager) }
    }
}

private fun NavHostController.navigateToTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
