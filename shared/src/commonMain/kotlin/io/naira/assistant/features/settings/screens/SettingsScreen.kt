package io.naira.assistant.features.settings.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.naira.assistant.app.AppContainer
import io.naira.assistant.ai.core.AiProvider

@Composable
fun SettingsScreen(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val userSettings = container.userSettings
    val providers = container.aiProviders.all
    val initialProvider = container.aiProviders.get(userSettings?.aiProviderId)

    var selectedProviderId by remember(userSettings) { mutableStateOf(initialProvider.id) }
    val selectedProvider: AiProvider = container.aiProviders.get(selectedProviderId)

    var apiKey by remember(selectedProviderId, userSettings) {
        mutableStateOf(userSettings?.apiKeyFor(selectedProviderId).orEmpty())
    }
    var model by remember(selectedProviderId, userSettings) {
        mutableStateOf(
            userSettings?.modelFor(selectedProviderId).orEmpty().ifBlank { selectedProvider.defaultModel },
        )
    }
    var baseUrl by remember(selectedProviderId, userSettings) {
        mutableStateOf(
            userSettings?.baseUrlFor(selectedProviderId).orEmpty().ifBlank { selectedProvider.defaultBaseUrl },
        )
    }
    var saved by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                Text(
                    text = "AI provider",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(providers, key = { it.id }) { provider ->
                        FilterChip(
                            selected = provider.id == selectedProviderId,
                            onClick = {
                                selectedProviderId = provider.id
                                saved = false
                            },
                            label = { Text(provider.displayName) },
                        )
                    }
                }
            }

            item {
                Text(
                    text = "${selectedProvider.displayName} API key",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Used for chat responses. Stored locally on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        saved = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text(selectedProvider.apiKeyPlaceholder) },
                )
            }

            item {
                Text(
                    text = "Model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                OutlinedTextField(
                    value = model,
                    onValueChange = {
                        model = it
                        saved = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(selectedProvider.defaultModel) },
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(selectedProvider.defaultModels) { suggestion ->
                        FilterChip(
                            selected = model == suggestion,
                            onClick = {
                                model = suggestion
                                saved = false
                            },
                            label = { Text(suggestion) },
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Base URL (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Leave as default unless you use a custom or proxy endpoint.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        saved = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(selectedProvider.defaultBaseUrl) },
                )
            }

            item {
                Button(
                    onClick = {
                        userSettings?.aiProviderId = selectedProviderId
                        userSettings?.setApiKeyFor(selectedProviderId, apiKey.trim())
                        userSettings?.setModelFor(selectedProviderId, model.trim())
                        userSettings?.setBaseUrlFor(selectedProviderId, baseUrl.trim())
                        saved = true
                    },
                    enabled = userSettings != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Save")
                }
            }

            if (saved) {
                item {
                    Text(
                        text = "Settings saved",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
