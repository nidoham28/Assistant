package io.naira.assistant.features.main.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import io.naira.assistant.navigation.Route

enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(Route.Home.route, "Home", Icons.Filled.Home),
    Chat(Route.Chat.route, "Chat", Icons.AutoMirrored.Filled.Message),
    Recent(Route.Recent.route, "Recent", Icons.Filled.History),
    Settings(Route.Settings.route, "Settings", Icons.Filled.Settings),
}
