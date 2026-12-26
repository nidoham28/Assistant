package io.naira.assistant

import io.naira.assistant.navigation.AppScaffold
import io.naira.assistant.ui.theme.NairaAssistantTheme
import io.naira.assistant.ui.theme.rememberThemeManager
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun App() {
    val themeManager = rememberThemeManager()
    NairaAssistantTheme(themeManager = themeManager) {
        AppScaffold(themeManager = themeManager)
    }
}
