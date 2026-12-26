package io.naira.assistant

import com.sun.net.httpserver.HttpServer
import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiClientConfig
import io.naira.assistant.ai.core.AiFinishReason
import io.naira.assistant.ai.core.AiMessage
import io.naira.assistant.ai.core.AiProviderException
import io.naira.assistant.ai.core.AiRole
import io.naira.assistant.ai.core.AiStreamAccumulator
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.ai.provider.compatible.gemini.GeminiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiProvider
import io.naira.assistant.ai.provider.providers.meta.MetaProvider
import io.naira.assistant.ai.provider.providers.tokensbd.TokensBdProvider
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AiClientTransportTest {

    private var server: HttpServer? = null

    @AfterTest
    fun tearDown() {
        server?.stop(0)
    }

    private fun startServer(handler: (path: String, method: String, body: String, headers: Map<String, String>) -> Triple<Int, String, String>): String {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        httpServer.createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            val headers = exchange.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.joinToString(",") }
            val requestPath = exchange.requestURI.path
            val (status, contentType, responseBody) = handler(requestPath, exchange.requestMethod, body, headers)
            val bytes = responseBody.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", contentType)
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        httpServer.start()
        server = httpServer
        return "http://127.0.0.1:${httpServer.address.port}"
    }

    @Test
    fun openAiClientSendsEncodedRequestAndDecodesResponse() = runTest {
        val capturedAuth = AtomicReference<String>()
        val capturedBody = AtomicReference<String>()
        val capturedPath = AtomicReference<String>()
        val baseUrl = startServer { path, _, body, headers ->
            capturedPath.set(path)
            capturedAuth.set(headers["authorization"])
            capturedBody.set(body)
            Triple(
                200,
                "application/json",
                """
                {
                  "id": "chatcmpl-1",
                  "model": "gpt-4o-mini",
                  "created": 42,
                  "choices": [{"index":0,"message":{"role":"assistant","content":"Hi there"},"finish_reason":"stop"}],
                  "usage": {"prompt_tokens": 3, "completion_tokens": 2, "total_tokens": 5}
                }
                """.trimIndent(),
            )
        }

        val client = OpenAiProvider().createClient(
            AiClientConfig(apiKey = "sk-test", baseUrl = "$baseUrl/v1", model = "gpt-4o-mini"),
        )
        val response = client.chat(
            AiChatRequest(
                model = "gpt-4o-mini",
                systemPrompt = "Be brief.",
                messages = listOf(AiMessage(role = AiRole.User, content = "Hello")),
                temperature = 0.2,
                maxTokens = 100,
            ),
        )

        assertEquals("/v1/chat/completions", capturedPath.get())
        assertEquals("Bearer sk-test", capturedAuth.get())
        val encoded = capturedBody.get()
        assertTrue(encoded.contains("\"model\":\"gpt-4o-mini\""), encoded)
        assertTrue(encoded.contains("\"role\":\"system\""), encoded)
        assertTrue(encoded.contains("\"role\":\"user\""), encoded)
        assertTrue(encoded.contains("\"max_completion_tokens\":100"), encoded)
        assertTrue(encoded.contains("\"stream\":false"), encoded)

        assertEquals("chatcmpl-1", response.id)
        assertEquals("Hi there", response.content)
        assertEquals(AiFinishReason.Stop, response.finishReason)
        assertEquals(5, response.usage?.totalTokens)
        client.close()
    }

    @Test
    fun openAiClientStreamsSseEventsIncludingToolCallsAndUsage() = runTest {
        val sse = buildString {
            append("data: {\"choices\":[{\"delta\":{\"content\":\"Hel\"}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"content\":\"lo\"}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"function\":{\"name\":\"weather\",\"arguments\":\"{\\\"city\\\"\"}}]}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\":\\\"Dhaka\\\"}\"}}]}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"tool_calls\"}]}\n\n")
            append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":3,\"completion_tokens\":4,\"total_tokens\":7}}\n\n")
            append("data: [DONE]\n\n")
        }
        val baseUrl = startServer { path, _, body, _ ->
            assertEquals("/v1/chat/completions", path)
            assertTrue(body.contains("\"stream\":true"), body)
            assertTrue(body.contains("\"include_usage\":true"), body)
            Triple(200, "text/event-stream", sse)
        }

        val client = OpenAiProvider().createClient(
            AiClientConfig(apiKey = "sk-test", baseUrl = "$baseUrl/v1", model = "gpt-4o-mini"),
        )
        val events = client.streamChat(
            AiChatRequest(
                model = "gpt-4o-mini",
                messages = listOf(AiMessage(role = AiRole.User, content = "Hello")),
                stream = true,
            ),
        ).toList()

        val accumulator = AiStreamAccumulator()
        accumulator.addAll(events)
        val response = accumulator.build()

        assertEquals("Hello", response.content)
        assertEquals(AiFinishReason.ToolCalls, response.finishReason)
        assertEquals(1, response.toolCalls.size)
        assertEquals("call_1", response.toolCalls.single().id)
        assertEquals("weather", response.toolCalls.single().name)
        assertEquals("{\"city\":\"Dhaka\"}", response.toolCalls.single().arguments)
        assertEquals(7, response.usage?.totalTokens)
        assertEquals(1, events.count { it is AiStreamEvent.Done })
        client.close()
    }

    @Test
    fun openAiClientDecodesHttpErrorAndListsModels() = runTest {
        val baseUrl = startServer { path, method, _, headers ->
            when {
                path.endsWith("/models") && method == "GET" -> {
                    assertEquals("Bearer sk-test", headers["authorization"])
                    Triple(
                        200,
                        "application/json",
                        """{"data":[{"id":"gpt-4o-mini","owned_by":"openai"},{"id":"gpt-4o","owned_by":"openai"}]}""",
                    )
                }

                else -> Triple(
                    401,
                    "application/json",
                    """{"error":{"message":"Incorrect API key provided","type":"invalid_request_error","code":"invalid_api_key"}}""",
                )
            }
        }

        val client = OpenAiProvider().createClient(
            AiClientConfig(apiKey = "sk-test", baseUrl = "$baseUrl/v1", model = "gpt-4o-mini"),
        )

        val error = assertFailsWith<AiProviderException> {
            client.chat(AiChatRequest(model = "gpt-4o-mini", messages = listOf(AiMessage(AiRole.User, "Hi"))))
        }
        assertEquals(401, error.error.statusCode)
        assertEquals("Incorrect API key provided", error.error.message)
        assertEquals("invalid_api_key", error.error.code)

        val models = client.listModels()
        assertEquals(listOf("gpt-4o-mini", "gpt-4o"), models.map { it.id })
        client.close()
    }

    @Test
    fun metaProviderEncodesAndDecodesNativeFormatOverHttp() = runTest {
        val capturedBody = AtomicReference<String>()
        val baseUrl = startServer { path, _, body, _ ->
            assertEquals("/v1/chat/completions", path)
            capturedBody.set(body)
            if (body.contains("\"stream\":true")) {
                val sse = buildString {
                    append("data: {\"id\":\"m1\",\"event\":{\"event_type\":\"progress\",\"delta\":{\"type\":\"text\",\"text\":\"Llama\"}}}\n\n")
                    append("data: {\"id\":\"m1\",\"event\":{\"event_type\":\"complete\",\"stop_reason\":\"stop\",\"delta\":{\"type\":\"text\",\"text\":\" says hi\"}}}\n\n")
                }
                Triple(200, "text/event-stream", sse)
            } else {
                Triple(
                    200,
                    "application/json",
                    """{"id":"m1","completion_message":{"role":"assistant","content":{"type":"text","text":"Hello"},"stop_reason":"stop"}}""",
                )
            }
        }

        val client = MetaProvider().createClient(
            AiClientConfig(apiKey = "meta-key", baseUrl = "$baseUrl/v1", model = "Llama-3.3-70B-Instruct"),
        )

        val response = client.chat(
            AiChatRequest(
                model = "Llama-3.3-70B-Instruct",
                messages = listOf(AiMessage(AiRole.User, "Hi")),
                maxTokens = 64,
            ),
        )
        assertEquals("Hello", response.content)
        assertTrue(capturedBody.get().contains("\"max_completion_tokens\":64"))
        assertTrue(!capturedBody.get().contains("max_tokens"))

        val events = client.streamChat(
            AiChatRequest(
                model = "Llama-3.3-70B-Instruct",
                messages = listOf(AiMessage(AiRole.User, "Hi")),
                stream = true,
            ),
        ).toList()
        val accumulator = AiStreamAccumulator().apply { addAll(events) }.build()
        assertEquals("Llama says hi", accumulator.content)
        assertEquals(AiFinishReason.Stop, accumulator.finishReason)
        client.close()
    }

    @Test
    fun geminiAndTokensBdUseTheirDefaultBaseUrlsAndNormalizeSuffixes() = runTest {
        val seenPaths = mutableListOf<String>()
        val baseUrl = startServer { path, _, _, _ ->
            seenPaths += path
            Triple(
                200,
                "application/json",
                """{"data":[{"id":"models/gemini-2.5-flash","owned_by":"google"}]}""",
            )
        }

        val gemini = GeminiProvider().createClient(
            AiClientConfig(
                apiKey = "gem-key",
                baseUrl = "$baseUrl/v1beta/openai/chat/completions",
                model = "gemini-2.5-flash",
            ),
        )
        val geminiModels = gemini.listModels()
        assertEquals(listOf("gemini-2.5-flash"), geminiModels.map { it.id })
        assertEquals("/v1beta/openai/models", seenPaths.last())
        gemini.close()

        val tokensBd = TokensBdProvider().createClient(
            AiClientConfig(
                apiKey = "tb-key",
                baseUrl = "$baseUrl/v1/models",
                model = "auto",
            ),
        )
        tokensBd.listModels()
        assertEquals("/v1/models", seenPaths.last())
        tokensBd.close()
    }

    @Test
    fun providerDefaultsAreConsistent() {
        val registry = io.naira.assistant.ai.registry.AiProviderRegistry()
        assertEquals(
            listOf("openai", "gemini", "openrouter", "grok", "groq", "meta", "tokensbd"),
            registry.all.map { it.id },
        )
        assertEquals("openai", registry.default.id)
        registry.all.forEach { provider ->
            assertTrue(provider.defaultBaseUrl.startsWith("https://"), provider.id)
            assertTrue(provider.defaultModel.isNotBlank(), provider.id)
            assertTrue(provider.defaultModels.contains(provider.defaultModel), provider.id)
        }
        assertEquals("gpt-4o-mini", registry.get("openai").defaultModel)
        assertEquals("gemini-2.5-flash", registry.get("gemini").defaultModel)
        assertEquals("auto", registry.get("tokensbd").defaultModel)
        assertEquals("Llama-3.3-70B-Instruct", registry.get("meta").defaultModels[2])
    }
}
