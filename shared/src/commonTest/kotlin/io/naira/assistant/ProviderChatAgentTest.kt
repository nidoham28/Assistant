package io.naira.assistant

import io.naira.assistant.ai.agent.ProviderChatAgent
import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiChatResponse
import io.naira.assistant.ai.core.AiClient
import io.naira.assistant.ai.core.AiClientConfig
import io.naira.assistant.ai.core.AiCodec
import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.core.AiProviderError
import io.naira.assistant.ai.core.AiProviderException
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProviderChatAgentTest {

    private class RecordingClient(
        private val events: List<AiStreamEvent>,
    ) : AiClient {
        var lastRequest: AiChatRequest? = null
        var closed = false
        override val providerId: String = "fake"

        override suspend fun chat(request: AiChatRequest): AiChatResponse =
            AiChatResponse(content = "unused")

        override fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> {
            lastRequest = request
            return flowOf(*events.toTypedArray())
        }

        override suspend fun listModels(): List<AiModelInfo> = emptyList()

        override fun close() {
            closed = true
        }
    }

    private class FakeProvider(
        override val defaultModel: String = "default-model",
        private val client: RecordingClient,
    ) : AiProvider {
        override val id: String = "fake"
        override val displayName: String = "Fake"
        override val defaultBaseUrl: String = "https://fake.test/v1"
        override val apiKeyPlaceholder: String = "key"
        override val defaultModels: List<String> = listOf(defaultModel)

        override fun createClient(config: AiClientConfig): AiClient = client
    }

    @Test
    fun streamsOnlyTextDeltasAndBuildsRequest() = runTest {
        val client = RecordingClient(
            listOf(
                AiStreamEvent.ReasoningDelta("thinking"),
                AiStreamEvent.TextDelta("Hello"),
                AiStreamEvent.ToolCallDelta(name = "weather"),
                AiStreamEvent.TextDelta(" world"),
                AiStreamEvent.Done(),
            ),
        )
        val provider = FakeProvider(client = client)
        val agent = ProviderChatAgent(
            provider = provider,
            config = AiClientConfig(apiKey = "k", baseUrl = "https://fake.test/v1", model = "custom-model"),
            client = client,
        )

        val chunks = agent.stream(
            history = listOf(
                ChatMessage("1", ChatRole.User, "Hi", 1L),
                ChatMessage("2", ChatRole.Assistant, "Hello!", 2L),
                ChatMessage("3", ChatRole.User, "How are you?", 3L),
            ),
            systemPrompt = "Be nice.",
        ).toList()

        assertEquals(listOf("Hello", " world"), chunks)
        val request = client.lastRequest!!
        assertEquals("custom-model", request.model)
        assertEquals("Be nice.", request.systemPrompt)
        assertTrue(request.stream)
        assertEquals(listOf("Hi", "Hello!", "How are you?"), request.messages.map { it.content })
    }

    @Test
    fun fallsBackToProviderDefaultModelWhenBlank() = runTest {
        val client = RecordingClient(listOf(AiStreamEvent.TextDelta("ok")))
        val provider = FakeProvider(defaultModel = "provider-default", client = client)
        val agent = ProviderChatAgent(
            provider = provider,
            config = AiClientConfig(apiKey = "k", model = ""),
            client = client,
        )

        agent.stream(emptyList(), "prompt").toList()

        assertEquals("provider-default", client.lastRequest?.model)
    }

    @Test
    fun surfacesProviderErrorsAsExceptions() = runTest {
        val client = RecordingClient(
            listOf(
                AiStreamEvent.Error(
                    AiProviderError(message = "Bad key", statusCode = 401, code = "invalid_api_key"),
                ),
            ),
        )
        val agent = ProviderChatAgent(
            provider = FakeProvider(client = client),
            config = AiClientConfig(apiKey = "k"),
            client = client,
        )

        val error = assertFailsWith<AiProviderException> {
            agent.stream(emptyList(), "prompt").toList()
        }
        assertEquals("Bad key", error.error.message)
        assertEquals(401, error.error.statusCode)
    }

    @Test
    fun closeClosesUnderlyingClient() {
        val client = RecordingClient(emptyList())
        val agent = ProviderChatAgent(
            provider = FakeProvider(client = client),
            config = AiClientConfig(apiKey = "k"),
            client = client,
        )

        agent.close()

        assertTrue(client.closed)
    }
}
