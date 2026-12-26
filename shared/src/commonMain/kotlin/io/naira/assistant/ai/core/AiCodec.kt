package io.naira.assistant.ai.core

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Translates the provider-agnostic AI models to and from a provider's wire format.
 * Every payload kind (request, response, stream event, error, model list) has an encode/decode path.
 */
interface AiCodec {
    val providerId: String

    fun encodeChatRequest(request: AiChatRequest): JsonObject

    fun decodeChatResponse(json: JsonElement): AiChatResponse

    /**
     * Decodes one streaming payload (the data part of an SSE event or a raw JSON line).
     * A `[DONE]` sentinel returns [AiStreamEvent.Done].
     */
    fun decodeStreamEvent(data: String): List<AiStreamEvent>

    fun decodeError(statusCode: Int, body: String): AiProviderError

    fun decodeModels(json: JsonElement): List<AiModelInfo>
}

/**
 * Low-level client for one provider endpoint.
 */
interface AiClient : AutoCloseable {
    val providerId: String

    suspend fun chat(request: AiChatRequest): AiChatResponse

    fun streamChat(request: AiChatRequest): Flow<AiStreamEvent>

    suspend fun listModels(): List<AiModelInfo>

    override fun close()
}

/**
 * Describes a provider, its defaults, and how to create a client for it.
 */
interface AiProvider {
    val id: String
    val displayName: String
    val defaultBaseUrl: String
    val defaultModel: String
    val apiKeyPlaceholder: String
    val defaultModels: List<String>
    val supportsModelListing: Boolean get() = true

    fun createClient(config: AiClientConfig): AiClient
}
