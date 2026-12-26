package io.naira.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.russhwolf.settings.Settings
import io.naira.assistant.app.AppContainer
import io.naira.assistant.data.local.DesktopDatabaseDriverFactory
import io.naira.assistant.data.local.UserSettings
import io.naira.assistant.data.local.createDatabase
import io.naira.assistant.features.chat.data.InMemoryChatRepository
import io.naira.assistant.features.chat.data.SqlDelightChatRepository
import java.io.File

@Composable
actual fun rememberAppContainer(): AppContainer = remember {
    val userSettings = runCatching { UserSettings(Settings()) }.getOrNull()
    val databaseDirectory = File(System.getProperty("user.home"), ".naira-assistant")
    val database = runCatching {
        createDatabase(DesktopDatabaseDriverFactory(databaseDirectory))
    }.getOrNull()
    AppContainer(
        userSettings = userSettings,
        chatRepository = database?.let(::SqlDelightChatRepository) ?: InMemoryChatRepository(),
    )
}
