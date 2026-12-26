package io.naira.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.russhwolf.settings.Settings
import io.naira.assistant.data.local.UserSettings
import io.naira.assistant.navigation.AppScaffold
import io.naira.assistant.ui.theme.NairaAssistantTheme
import io.naira.assistant.ui.theme.rememberThemeManager

@Composable
@Preview
fun App() {
    // Fall back to in-memory theme state if persistent settings are unavailable (e.g. previews).
    val userSettings = remember { runCatching { UserSettings(Settings()) }.getOrNull() }
    val themeManager = rememberThemeManager(userSettings = userSettings)
    NairaAssistantTheme(themeManager = themeManager) {
        AppScaffold(themeManager = themeManager)
    }
}
