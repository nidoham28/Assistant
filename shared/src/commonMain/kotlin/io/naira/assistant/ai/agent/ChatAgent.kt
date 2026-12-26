package io.naira.assistant.ai.agent

import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiClient
import io.naira.assistant.ai.core.AiClientConfig
import io.naira.assistant.ai.core.AiMessage
import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.core.AiProviderException
import io.naira.assistant.ai.core.AiRole
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull

/**
 * Provider-agnostic chat agent consumed by the chat feature.
 */
interface ChatAgent {
    /**
     * Streams the assistant reply for [history] (which includes the newest user message).
     * Emits incremental text chunks.
     */
    fun stream(history: List<ChatMessage>, systemPrompt: String): Flow<String>

    fun close()
}

/**
 * [ChatAgent] backed by an [AiProvider] and its [AiClient]. All wire-format encoding/decoding is
 * delegated to the provider's codec; this class only maps app chat models to provider-agnostic AI
 * models and surfaces text deltas.
 */
class ProviderChatAgent(
    private val provider: AiProvider,
    private val config: AiClientConfig,
    private val client: AiClient = provider.createClient(config),
) : ChatAgent {

    private val effectiveModel: String = config.model.ifBlank { provider.defaultModel }

    override fun stream(history: List<ChatMessage>, systemPrompt: String): Flow<String> = flow {
        val request = AiChatRequest(
            model = effectiveModel,
            systemPrompt = systemPrompt.takeIf { it.isNotBlank() },
            messages = history.map { it.toAiMessage() },
            stream = true,
        )
        emitAll(
            client.streamChat(request).mapNotNull { event ->
                handleEvent(event)
            },
        )
    }

    private fun handleEvent(event: AiStreamEvent): String? = when (event) {
        is AiStreamEvent.TextDelta -> event.text.takeIf { it.isNotEmpty() }
        is AiStreamEvent.Error -> throw AiProviderException(event.error)
        else -> null
    }

    override fun close() {
        client.close()
    }

    private fun ChatMessage.toAiMessage(): AiMessage = AiMessage(
        role = when (role) {
            ChatRole.User -> AiRole.User
            ChatRole.Assistant -> AiRole.Assistant
            ChatRole.System -> AiRole.System
        },
        content = content,
    )
}
