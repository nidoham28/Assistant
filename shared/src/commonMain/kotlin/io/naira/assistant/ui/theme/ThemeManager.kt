package io.naira.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
}

@Stable
class ThemeManager(initialMode: ThemeMode = ThemeMode.System) {
    private var _themeMode by mutableStateOf(initialMode)

    val themeMode: ThemeMode get() = _themeMode

    fun setThemeMode(mode: ThemeMode) {
        _themeMode = mode
    }
}

@Composable
fun rememberThemeManager(initialMode: ThemeMode = ThemeMode.System): ThemeManager =
    remember { ThemeManager(initialMode) }

@Composable
fun ThemeMode.isDarkTheme(): Boolean = when (this) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}
