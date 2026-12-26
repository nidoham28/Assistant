package io.naira.assistant

import androidx.compose.runtime.Composable
import io.naira.assistant.app.AppContainer

@Composable
expect fun rememberAppContainer(): AppContainer
