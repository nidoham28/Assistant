package io.naira.assistant.features.chat.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.naira.assistant.app.AppContainer
import io.naira.assistant.features.chat.ChatViewModel
import io.naira.assistant.features.chat.components.ChatComposer
import io.naira.assistant.features.chat.components.ChatEmptyState
import io.naira.assistant.features.chat.components.ChatErrorBanner
import io.naira.assistant.features.chat.components.ChatMessageList

@Composable
fun ChatScreen(
    container: AppContainer,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val viewModel = remember(container) {
        ChatViewModel(
            repository = container.chatRepository,
            createAgent = container::createChatAgent,
            getProviderConfig = { container.providerConfig() },
            scope = scope,
            getSystemPrompt = { ChatViewModel.DEFAULT_SYSTEM_PROMPT },
        )
    }
    val activeProvider = container.providerConfig()
    val hasApiKey = activeProvider.apiKey.isNotBlank()

    LaunchedEffect(viewModel) {
        viewModel.start()
    }

    DisposableEffect(viewModel) {
        onDispose { viewModel.close() }
    }

    val state by viewModel.state.collectAsState()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (state.messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ChatEmptyState()
                }
            } else {
                ChatMessageList(
                    messages = state.messages,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.isStreaming) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Naira is thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.error?.let { error ->
                ChatErrorBanner(
                    message = error,
                    onRetry = viewModel::retry,
                    onDismiss = viewModel::dismissError,
                )
            }

            if (!hasApiKey) {
                ApiKeyPrompt(
                    providerName = activeProvider.providerName,
                    onOpenSettings = onOpenSettings,
                )
            }

            ChatComposer(
                value = state.draft,
                onValueChange = viewModel::onDraftChange,
                onSend = viewModel::send,
                onStop = viewModel::stop,
                isStreaming = state.isStreaming,
                isSending = state.isSending,
                enabled = state.activeConversationId != null,
            )
        }
    }
}

@Composable
private fun ApiKeyPrompt(
    providerName: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Add a $providerName API key to chat",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenSettings) {
                Text("Settings")
            }
        }
    }
}
