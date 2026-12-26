package io.naira.assistant.features.chat

import io.naira.assistant.ai.agent.ChatAgent
import io.naira.assistant.ai.core.AiProviderConfig
import io.naira.assistant.features.chat.data.ChatRepository
import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val isStreaming: Boolean = false,
    val isSending: Boolean = false,
    val error: String? = null,
    val activeConversationId: String? = null,
)

class ChatViewModel(
    private val repository: ChatRepository,
    private val createAgent: (AiProviderConfig) -> ChatAgent,
    private val getProviderConfig: () -> AiProviderConfig,
    private val getSystemPrompt: () -> String = { DEFAULT_SYSTEM_PROMPT },
    private val scope: CoroutineScope,
    private val now: () -> Long = { currentTimeMillis() },
) {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var agent: ChatAgent? = null
    private var agentConfig: AiProviderConfig? = null
    private var sendJob: Job? = null
    private var messagesJob: Job? = null
    private var streamingMessageId: String? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            val conversation = repository.getLatestConversation()
                ?: repository.createConversation(DEFAULT_CONVERSATION_TITLE, now())
            _state.update { it.copy(activeConversationId = conversation.id) }
            observeMessages(conversation.id)
        }
    }

    private fun observeMessages(conversationId: String) {
        messagesJob?.cancel()
        messagesJob = scope.launch {
            repository.observeMessages(conversationId).collect { stored ->
                _state.update { current ->
                    val streaming = streamingMessageId
                    if (streaming == null) {
                        current.copy(messages = stored)
                    } else {
                        val placeholder = current.messages.firstOrNull { it.id == streaming }
                        current.copy(
                            messages = stored +
                                listOfNotNull(placeholder ?: streamingPlaceholder(streaming)),
                        )
                    }
                }
            }
        }
    }

    fun onDraftChange(value: String) {
        _state.update { it.copy(draft = value, error = null) }
    }

    fun send() {
        val text = _state.value.draft.trim()
        if (text.isEmpty() || _state.value.isSending || _state.value.isStreaming) return

        val conversationId = _state.value.activeConversationId ?: return
        val existingHistory = _state.value.messages
        _state.update { it.copy(draft = "", isSending = true, error = null) }

        sendJob = scope.launch {
            try {
                val createdAt = now()
                repository.addMessage(
                    conversationId = conversationId,
                    role = ChatRole.User,
                    content = text,
                    createdAt = createdAt,
                )
                val providerConfig = getProviderConfig()
                if (providerConfig.apiKey.trim().isEmpty()) {
                    _state.update {
                        it.copy(isSending = false, error = missingApiKeyError(providerConfig.providerName))
                    }
                    return@launch
                }
                val history = existingHistory + ChatMessage(
                    id = "pending-user",
                    role = ChatRole.User,
                    content = text,
                    createdAt = createdAt,
                )
                streamAssistantReply(conversationId, history, providerConfig)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update {
                    it.copy(isSending = false, isStreaming = false, error = t.message ?: GENERIC_ERROR)
                }
            }
        }
    }

    private suspend fun streamAssistantReply(
        conversationId: String,
        history: List<ChatMessage>,
        providerConfig: AiProviderConfig,
    ) {
        val streamingId = "streaming-${now()}"
        streamingMessageId = streamingId
        _state.update { current ->
            current.copy(
                isSending = false,
                isStreaming = true,
                messages = current.messages + ChatMessage(
                    id = streamingId,
                    role = ChatRole.Assistant,
                    content = "",
                    createdAt = now(),
                ),
            )
        }

        val chatAgent = agentFor(providerConfig)
        val reply = StringBuilder()
        try {
            chatAgent.stream(history, getSystemPrompt()).collect { chunk ->
                reply.append(chunk)
                _state.update { current ->
                    current.copy(
                        messages = current.messages.map { message ->
                            if (message.id == streamingId) {
                                message.copy(content = reply.toString())
                            } else {
                                message
                            }
                        },
                    )
                }
            }
            val text = reply.toString().trim()
            if (text.isNotEmpty()) {
                repository.addMessage(conversationId, ChatRole.Assistant, text, now())
            }
            removeStreamingMessage(streamingId)
        } catch (cancel: CancellationException) {
            val partial = reply.toString().trim()
            if (partial.isNotEmpty()) {
                withContext(NonCancellable) {
                    repository.addMessage(conversationId, ChatRole.Assistant, partial, now())
                }
            }
            removeStreamingMessage(streamingId)
            throw cancel
        } catch (t: Throwable) {
            removeStreamingMessage(streamingId)
            _state.update { it.copy(error = t.message ?: GENERIC_ERROR) }
        } finally {
            if (streamingMessageId == streamingId) streamingMessageId = null
            _state.update { it.copy(isSending = false, isStreaming = false) }
        }
    }

    private fun removeStreamingMessage(id: String) {
        if (streamingMessageId == id) streamingMessageId = null
        _state.update { current ->
            current.copy(messages = current.messages.filterNot { it.id == id })
        }
    }

    private fun streamingPlaceholder(id: String): ChatMessage =
        ChatMessage(id = id, role = ChatRole.Assistant, content = "", createdAt = now())

    fun stop() {
        if (!_state.value.isStreaming && !_state.value.isSending) return
        sendJob?.cancel()
        sendJob = null
        _state.update { it.copy(isSending = false, isStreaming = false) }
    }

    fun retry() {
        val current = _state.value
        if (current.isSending || current.isStreaming) return
        val conversationId = current.activeConversationId ?: return
        val lastMessage = current.messages.lastOrNull()
        if (lastMessage == null || lastMessage.role != ChatRole.User) {
            _state.update { it.copy(error = null) }
            return
        }
        val providerConfig = getProviderConfig()
        if (providerConfig.apiKey.trim().isEmpty()) {
            _state.update { it.copy(error = missingApiKeyError(providerConfig.providerName)) }
            return
        }
        _state.update { it.copy(isSending = true, error = null) }
        sendJob = scope.launch {
            try {
                streamAssistantReply(conversationId, current.messages, providerConfig)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update {
                    it.copy(isSending = false, isStreaming = false, error = t.message ?: GENERIC_ERROR)
                }
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun close() {
        sendJob?.cancel()
        messagesJob?.cancel()
        agent?.close()
        agent = null
    }

    private fun agentFor(providerConfig: AiProviderConfig): ChatAgent {
        val existing = agent
        if (existing != null && agentConfig == providerConfig) return existing
        existing?.close()
        return createAgent(providerConfig).also {
            agent = it
            agentConfig = providerConfig
        }
    }

    companion object {
        const val DEFAULT_CONVERSATION_TITLE = "New chat"
        const val MISSING_API_KEY_ERROR = "Add your OpenAI API key in Settings to start chatting."
        const val GENERIC_ERROR = "Something went wrong. Please try again."
        const val DEFAULT_SYSTEM_PROMPT = "You are Naira, a helpful and friendly personal assistant."

        fun missingApiKeyError(providerName: String): String =
            "Add your $providerName API key in Settings to start chatting."
    }
}

internal fun currentTimeMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
