package io.naira.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.naira.assistant.data.local.UserSettings

enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
}

@Stable
class ThemeManager(
    initialMode: ThemeMode = ThemeMode.System,
    private val userSettings: UserSettings? = null,
) {
    private var _themeMode by mutableStateOf(initialMode)

    val themeMode: ThemeMode get() = _themeMode

    fun setThemeMode(mode: ThemeMode) {
        _themeMode = mode
        userSettings?.themeMode = mode.name
    }
}

@Composable
fun rememberThemeManager(
    initialMode: ThemeMode = ThemeMode.System,
    userSettings: UserSettings? = null,
): ThemeManager = remember(userSettings) {
    val storedMode = userSettings?.themeMode?.let { stored ->
        ThemeMode.entries.firstOrNull { it.name == stored }
    }
    ThemeManager(initialMode = storedMode ?: initialMode, userSettings = userSettings)
}

@Composable
fun ThemeMode.isDarkTheme(): Boolean = when (this) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}
