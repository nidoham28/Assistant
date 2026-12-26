package io.naira.assistant

import io.naira.assistant.ai.agent.ChatAgent
import io.naira.assistant.ai.core.AiProviderConfig
import io.naira.assistant.features.chat.ChatViewModel
import io.naira.assistant.features.chat.data.InMemoryChatRepository
import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private class FakeChatAgent(
        private val chunks: List<String> = listOf("Hello", " there!"),
        private val failure: Throwable? = null,
    ) : ChatAgent {
        var streamedHistory: List<ChatMessage>? = null
        var streamedSystemPrompt: String? = null
        var closed = false

        override fun stream(history: List<ChatMessage>, systemPrompt: String): Flow<String> {
            streamedHistory = history
            streamedSystemPrompt = systemPrompt
            return if (failure != null) flow { throw failure } else flowOf(*chunks.toTypedArray())
        }

        override fun close() {
            closed = true
        }
    }

    private fun createViewModel(
        repository: InMemoryChatRepository,
        agent: FakeChatAgent,
        apiKey: String = "test-key",
        scope: kotlinx.coroutines.CoroutineScope,
    ): ChatViewModel = ChatViewModel(
        repository = repository,
        createAgent = { agent },
        getProviderConfig = {
            AiProviderConfig(
                providerId = "openai",
                apiKey = apiKey,
                model = "test-model",
                baseUrl = "https://example.test",
                providerName = "OpenAI",
            )
        },
        getSystemPrompt = { "Test system prompt" },
        scope = scope,
        now = { 1_000L },
    )

    @Test
    fun startCreatesConversationWhenNoneExists() = runTest {
        val repository = InMemoryChatRepository()
        val viewModel = createViewModel(repository, FakeChatAgent(), scope = this)

        viewModel.start()
        advanceUntilIdle()

        val activeId = viewModel.state.value.activeConversationId
        assertNotNull(activeId)
        assertNotNull(repository.getLatestConversation())
        viewModel.close()
    }

    @Test
    fun sendStreamsAssistantReplyAndPersistsMessages() = runTest {
        val repository = InMemoryChatRepository()
        val agent = FakeChatAgent(chunks = listOf("Hi", "!"))
        val viewModel = createViewModel(repository, agent, scope = this)
        viewModel.start()
        advanceUntilIdle()

        viewModel.onDraftChange("Hello")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isStreaming)
        assertFalse(state.isSending)
        assertEquals("", state.draft)
        assertEquals(2, state.messages.size)
        assertEquals(ChatRole.User, state.messages[0].role)
        assertEquals("Hello", state.messages[0].content)
        assertEquals(ChatRole.Assistant, state.messages[1].role)
        assertEquals("Hi!", state.messages[1].content)
        assertEquals("Test system prompt", agent.streamedSystemPrompt)
        assertEquals(listOf("Hello"), agent.streamedHistory?.map { it.content })
        val stored = repository.observeMessages(state.activeConversationId!!).first()
        assertEquals(listOf("Hello", "Hi!"), stored.map { it.content })
        viewModel.close()
    }

    @Test
    fun sendWithoutApiKeyShowsErrorAndKeepsUserMessage() = runTest {
        val repository = InMemoryChatRepository()
        val viewModel = createViewModel(repository, FakeChatAgent(), apiKey = "", scope = this)
        viewModel.start()
        advanceUntilIdle()

        viewModel.onDraftChange("Hello")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChatViewModel.MISSING_API_KEY_ERROR, state.error)
        assertEquals(1, state.messages.size)
        assertEquals("Hello", state.messages[0].content)
        assertFalse(state.isSending)
        viewModel.close()
    }

    @Test
    fun agentFailureShowsErrorAndRemovesPlaceholder() = runTest {
        val repository = InMemoryChatRepository()
        val agent = FakeChatAgent(failure = IllegalStateException("Network down"))
        val viewModel = createViewModel(repository, agent, scope = this)
        viewModel.start()
        advanceUntilIdle()

        viewModel.onDraftChange("Hello")
        viewModel.send()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("Network down", state.error)
        assertFalse(state.isStreaming)
        assertEquals(1, state.messages.size)
        assertEquals(ChatRole.User, state.messages[0].role)
        viewModel.close()
    }

    @Test
    fun retryResendsLastUserMessage() = runTest {
        val repository = InMemoryChatRepository()
        val agent = FakeChatAgent(failure = IllegalStateException("Boom"))
        val viewModel = createViewModel(repository, agent, scope = this)
        viewModel.start()
        advanceUntilIdle()
        viewModel.onDraftChange("Hello")
        viewModel.send()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.error != null)

        viewModel.retry()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isSending)
        assertFalse(viewModel.state.value.isStreaming)
        viewModel.close()
    }

    @Test
    fun stopCancelsStreaming() = runTest {
        val repository = InMemoryChatRepository()
        val agent = FakeChatAgent()
        val viewModel = createViewModel(repository, agent, scope = this)
        viewModel.start()
        advanceUntilIdle()

        viewModel.stop()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isStreaming)
        assertFalse(viewModel.state.value.isSending)
        viewModel.close()
    }
}
