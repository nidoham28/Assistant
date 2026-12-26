package io.naira.assistant.navigation

sealed class Route(val route: String) {
    data object Splash : Route("splash")
    data object Main : Route("main")
    data object Home : Route("home")
    data object Chat : Route("chat")
    data object Space : Route("space")
    data object Recent : Route("recent")
    data object Explore : Route("explore")
    data object Settings : Route("settings")
    data object Customize : Route("customize")
}
