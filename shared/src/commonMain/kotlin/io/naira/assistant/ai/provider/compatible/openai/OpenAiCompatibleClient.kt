package io.naira.assistant.ai.provider.compatible.openai

import io.ktor.client.HttpClient
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiChatResponse
import io.naira.assistant.ai.core.AiClient
import io.naira.assistant.ai.core.AiCodec
import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.core.AiProviderError
import io.naira.assistant.ai.core.AiProviderException
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.ai.util.NairaAiJson
import io.naira.assistant.ai.util.SseParser
import io.naira.assistant.ai.util.resolveEndpoint
import io.naira.assistant.ai.util.asObjectOrNull
import io.naira.assistant.ai.util.string
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * HTTP client for OpenAI-compatible chat completion APIs. All wire-format work is delegated to
 * [codec], keeping the transport reusable across providers.
 */
open class OpenAiCompatibleClient(
    override val providerId: String,
    private val apiKey: String,
    baseUrl: String,
    private val codec: AiCodec,
    private val httpClient: HttpClient = HttpClient(),
    private val chatPath: String = "chat/completions",
    private val modelsPath: String = "models",
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val knownEndpointSuffixes: List<String> = listOf("chat/completions", "models"),
    private val authHeaderName: String = HttpHeaders.Authorization,
    private val authHeaderPrefix: String = "Bearer ",
) : AiClient {

    private val normalizedBaseUrl = normalizeBaseUrl(baseUrl)

    override suspend fun chat(request: AiChatRequest): AiChatResponse {
        val url = resolveEndpoint(normalizedBaseUrl, chatPath)
        val payload = codec.encodeChatRequest(request.copy(stream = false)).toString()
        val response = httpClient.post(url) {
            applyHeaders()
            setBody(payload)
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw AiProviderException(codec.decodeError(response.status.value, body))
        }
        val element = parseJson(body)
        if (element is JsonObject && element["error"] != null) {
            throw AiProviderException(codec.decodeError(response.status.value, body))
        }
        return codec.decodeChatResponse(element)
    }

    override fun streamChat(request: AiChatRequest): Flow<AiStreamEvent> = flow {
        val url = resolveEndpoint(normalizedBaseUrl, chatPath)
        val payload = codec.encodeChatRequest(request.copy(stream = true)).toString()

        httpClient.preparePost(url) {
            applyHeaders(eventStream = true)
            setBody(payload)
        }.execute { response ->
            if (!response.status.isSuccess()) {
                val body = response.bodyAsText()
                emit(AiStreamEvent.Error(codec.decodeError(response.status.value, body)))
                return@execute
            }

            val contentType = response.headers[HttpHeaders.ContentType].orEmpty()
            val isJson = contentType.contains("application/json", ignoreCase = true) &&
                !contentType.contains("event-stream", ignoreCase = true)
            if (isJson) {
                emitFullJsonBody(response.status.value, response.bodyAsText())
                return@execute
            }

            val parser = SseParser()
            val channel = response.bodyAsChannel()
            var sawDone = false
            var failed = false

            while (true) {
                val line = channel.readUTF8Line() ?: break
                val event = parser.feed(line) ?: continue
                val result = emitDecodedData(event.data, sawDone)
                sawDone = result.first
                failed = result.second
                if (failed) break
            }

            if (!failed) {
                parser.flush()?.let { event ->
                    val result = emitDecodedData(event.data, sawDone)
                    sawDone = result.first
                    failed = result.second
                }
            }

            if (!failed && !sawDone) {
                emit(AiStreamEvent.Done())
            }
        }
    }

    private suspend fun FlowCollector<AiStreamEvent>.emitFullJsonBody(statusCode: Int, body: String) {
        val element = runCatching { parseJson(body) }.getOrNull()
        if (element is JsonObject && element["error"] != null) {
            emit(AiStreamEvent.Error(codec.decodeError(statusCode, body)))
            return
        }
        if (element == null) {
            emit(AiStreamEvent.Error(AiProviderError(message = "Invalid JSON response", statusCode = statusCode, raw = body)))
            return
        }
        emitDecodedResponse(codec.decodeChatResponse(element))
    }

    private suspend fun FlowCollector<AiStreamEvent>.emitDecodedResponse(response: AiChatResponse) {
        response.reasoning?.takeIf { it.isNotEmpty() }?.let { emit(AiStreamEvent.ReasoningDelta(it)) }
        if (response.content.isNotEmpty()) emit(AiStreamEvent.TextDelta(response.content))
        response.toolCalls.forEach { emit(AiStreamEvent.ToolCallComplete(it)) }
        response.usage?.let { emit(AiStreamEvent.UsageReceived(it)) }
        emit(AiStreamEvent.Done(response.finishReason))
    }

    private suspend fun FlowCollector<AiStreamEvent>.emitDecodedData(
        data: String,
        sawDone: Boolean,
    ): Pair<Boolean, Boolean> {
        val events = runCatching { codec.decodeStreamEvent(data) }.getOrElse { return sawDone to false }
        var done = sawDone
        for (event in events) {
            when (event) {
                is AiStreamEvent.Error -> {
                    emit(event)
                    return done to true
                }

                is AiStreamEvent.Done -> {
                    if (done) continue
                    done = true
                    emit(event)
                }

                else -> emit(event)
            }
        }
        return done to false
    }

    override suspend fun listModels(): List<AiModelInfo> {
        val url = resolveEndpoint(normalizedBaseUrl, modelsPath)
        val response = httpClient.get(url) {
            applyHeaders()
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw AiProviderException(codec.decodeError(response.status.value, body))
        }
        val element = parseJson(body)
        if (element is JsonObject && element["error"] != null) {
            throw AiProviderException(codec.decodeError(response.status.value, body))
        }
        return codec.decodeModels(element)
    }

    override fun close() {
        httpClient.close()
    }

    private fun io.ktor.client.request.HttpRequestBuilder.applyHeaders(eventStream: Boolean = false) {
        contentType(ContentType.Application.Json)
        if (eventStream) {
            accept(ContentType.Text.EventStream)
        } else {
            accept(ContentType.Application.Json)
        }
        if (apiKey.isNotBlank()) {
            header(authHeaderName, "$authHeaderPrefix$apiKey")
        }
        extraHeaders.forEach { (name, value) -> header(name, value) }
    }

    private fun parseJson(body: String): JsonElement =
        runCatching { NairaAiJson.parseToJsonElement(body) }.getOrElse { error ->
            throw AiProviderException(AiProviderError(message = error.message ?: "Invalid JSON response", raw = body))
        }

    private fun normalizeBaseUrl(baseUrl: String): String {
        var normalized = baseUrl.trim().trimEnd('/')
        for (suffix in knownEndpointSuffixes) {
            val cleaned = suffix.trim('/')
            if (cleaned.isNotEmpty() && normalized.endsWith("/$cleaned")) {
                normalized = normalized.removeSuffix("/$cleaned").trimEnd('/')
            }
        }
        return normalized
    }
}
