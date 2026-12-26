package io.naira.assistant.features.settings.screens

import androidx.compose.runtime.Composable
import io.naira.assistant.features.settings.components.SettingsContent
import io.naira.assistant.ui.theme.ThemeManager

@Composable
fun SettingsScreen(
    themeManager: ThemeManager,
) {
    SettingsContent(
        themeMode = themeManager.themeMode,
        onThemeModeChange = themeManager::setThemeMode,
    )
}
