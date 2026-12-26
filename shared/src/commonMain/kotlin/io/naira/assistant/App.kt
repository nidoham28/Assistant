package io.naira.assistant

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.naira.assistant.navigation.AppScaffold
import io.naira.assistant.ui.theme.NairaAssistantTheme
import io.naira.assistant.ui.theme.rememberThemeManager

@Composable
@Preview
fun App() {
    val container = rememberAppContainer()
    val themeManager = rememberThemeManager(userSettings = container.userSettings)
    NairaAssistantTheme(themeManager = themeManager) {
        AppScaffold(themeManager = themeManager, container = container)
    }
}
