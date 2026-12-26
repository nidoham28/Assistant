package io.naira.assistant

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.russhwolf.settings.Settings
import io.naira.assistant.app.AppContainer
import io.naira.assistant.data.local.AndroidDatabaseDriverFactory
import io.naira.assistant.data.local.UserSettings
import io.naira.assistant.data.local.createDatabase
import io.naira.assistant.features.chat.data.InMemoryChatRepository
import io.naira.assistant.features.chat.data.SqlDelightChatRepository

@Composable
actual fun rememberAppContainer(): AppContainer {
    val context: Context = LocalContext.current.applicationContext
    return remember(context) {
        val userSettings = runCatching { UserSettings(Settings()) }.getOrNull()
        val database = runCatching {
            createDatabase(AndroidDatabaseDriverFactory(context))
        }.getOrNull()
        AppContainer(
            userSettings = userSettings,
            chatRepository = database?.let(::SqlDelightChatRepository) ?: InMemoryChatRepository(),
        )
    }
}
