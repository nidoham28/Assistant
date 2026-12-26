package io.naira.assistant

import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiContentPart
import io.naira.assistant.ai.core.AiFinishReason
import io.naira.assistant.ai.core.AiMessage
import io.naira.assistant.ai.core.AiResponseFormat
import io.naira.assistant.ai.core.AiRole
import io.naira.assistant.ai.core.AiStreamAccumulator
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.ai.core.AiTool
import io.naira.assistant.ai.core.AiToolChoice
import io.naira.assistant.ai.core.AiToolChoiceMode
import io.naira.assistant.ai.core.AiToolFunction
import io.naira.assistant.ai.provider.compatible.gemini.GeminiCodec
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleCodec
import io.naira.assistant.ai.provider.compatible.openrouter.OpenRouterCodec
import io.naira.assistant.ai.provider.providers.meta.MetaCodec
import io.naira.assistant.ai.util.NairaAiJson
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiCodecTest {

    private val openAiCodec = OpenAiCompatibleCodec(providerId = "openai")
    private val openRouterCodec = OpenRouterCodec()
    private val geminiCodec = GeminiCodec()
    private val metaCodec = MetaCodec()

    private val sampleRequest = AiChatRequest(
        model = "gpt-4o-mini",
        systemPrompt = "Be helpful.",
        messages = listOf(
            AiMessage(role = AiRole.User, content = "Hello"),
            AiMessage(
                role = AiRole.Assistant,
                content = "",
                toolCalls = listOf(
                    io.naira.assistant.ai.core.AiToolCall(id = "call_1", name = "weather", arguments = "{\"city\":\"Dhaka\"}"),
                ),
            ),
            AiMessage(role = AiRole.Tool, content = "Sunny", toolCallId = "call_1"),
        ),
        temperature = 0.4,
        maxTokens = 512,
        stop = listOf("END"),
        stream = true,
        tools = listOf(
            AiTool(
                AiToolFunction(
                    name = "weather",
                    description = "Get weather",
                    parameters = buildJsonObject {
                        put("type", "object")
                        putJsonObject("properties") {
                            putJsonObject("city") { put("type", "string") }
                        }
                    },
                ),
            ),
        ),
        toolChoice = AiToolChoice(AiToolChoiceMode.Auto),
        responseFormat = AiResponseFormat(type = "json_object"),
    )

    @Test
    fun openAiEncodesFullRequest() {
        val encoded = openAiCodec.encodeChatRequest(sampleRequest)

        assertEquals("gpt-4o-mini", encoded["model"]?.jsonPrimitive?.content)
        assertEquals(true, encoded["stream"]?.jsonPrimitive?.content?.toBoolean())
        assertEquals(
            true,
            encoded["stream_options"]?.jsonObject?.get("include_usage")?.jsonPrimitive?.content?.toBoolean(),
        )
        assertEquals("512", encoded["max_tokens"]?.jsonPrimitive?.content)

        val messages = encoded["messages"]?.jsonArray ?: error("missing messages")
        assertEquals(4, messages.size)
        assertEquals("system", messages[0].jsonObject["role"]?.jsonPrimitive?.content)
        assertEquals("Be helpful.", messages[0].jsonObject["content"]?.jsonPrimitive?.content)
        assertEquals("user", messages[1].jsonObject["role"]?.jsonPrimitive?.content)

        val assistant = messages[2].jsonObject
        assertTrue(assistant["content"] is kotlinx.serialization.json.JsonNull)
        val toolCall = assistant["tool_calls"]!!.jsonArray.single().jsonObject
        assertEquals("call_1", toolCall["id"]?.jsonPrimitive?.content)
        assertEquals("weather", toolCall["function"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
        assertEquals(
            "{\"city\":\"Dhaka\"}",
            toolCall["function"]?.jsonObject?.get("arguments")?.jsonPrimitive?.content,
        )

        val toolMessage = messages[3].jsonObject
        assertEquals("tool", toolMessage["role"]?.jsonPrimitive?.content)
        assertEquals("call_1", toolMessage["tool_call_id"]?.jsonPrimitive?.content)

        val tool = encoded["tools"]!!.jsonArray.single().jsonObject
        assertEquals("function", tool["type"]?.jsonPrimitive?.content)
        assertEquals("weather", tool["function"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
        assertEquals("auto", encoded["tool_choice"]?.jsonPrimitive?.content)
        assertEquals("json_object", encoded["response_format"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
    }

    @Test
    fun openAiEncodesMultimodalContentAndNamedToolChoice() {
        val request = sampleRequest.copy(
            messages = listOf(
                AiMessage(
                    role = AiRole.User,
                    contentParts = listOf(
                        AiContentPart.Text("What is this?"),
                        AiContentPart.ImageUrl("https://example.com/cat.png", detail = "high"),
                    ),
                ),
            ),
            toolChoice = AiToolChoice(AiToolChoiceMode.Auto, functionName = "weather"),
            responseFormat = AiResponseFormat(type = "json_schema", name = "result", strict = true),
        )
        val encoded = openAiCodec.encodeChatRequest(request)

        val content = encoded["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonArray
        assertEquals("text", content[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("image_url", content[1].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(
            "high",
            content[1].jsonObject["image_url"]?.jsonObject?.get("detail")?.jsonPrimitive?.content,
        )
        assertEquals(
            "weather",
            encoded["tool_choice"]?.jsonObject?.get("function")?.jsonObject?.get("name")?.jsonPrimitive?.content,
        )
        assertEquals(
            "result",
            encoded["response_format"]?.jsonObject?.get("json_schema")?.jsonObject?.get("name")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun openAiDecodesChatResponseAndToolCalls() {
        val json = NairaAiJson.parseToJsonElement(
            """
            {
              "id": "chatcmpl-1",
              "model": "gpt-4o-mini",
              "created": 123,
              "choices": [{
                "index": 0,
                "message": {
                  "role": "assistant",
                  "content": "It is sunny.",
                  "reasoning_content": "Thinking...",
                  "tool_calls": [{
                    "id": "call_9",
                    "type": "function",
                    "function": {"name": "weather", "arguments": "{\"city\":\"Dhaka\"}"}
                  }]
                },
                "finish_reason": "tool_calls"
              }],
              "usage": {
                "prompt_tokens": 10,
                "completion_tokens": 5,
                "total_tokens": 15,
                "prompt_tokens_details": {"cached_tokens": 2},
                "completion_tokens_details": {"reasoning_tokens": 3}
              }
            }
            """.trimIndent(),
        )

        val response = openAiCodec.decodeChatResponse(json)

        assertEquals("chatcmpl-1", response.id)
        assertEquals("gpt-4o-mini", response.model)
        assertEquals(123L, response.created)
        assertEquals("It is sunny.", response.content)
        assertEquals("Thinking...", response.reasoning)
        assertEquals(AiFinishReason.ToolCalls, response.finishReason)
        assertEquals(1, response.toolCalls.size)
        assertEquals("call_9", response.toolCalls.single().id)
        assertEquals("weather", response.toolCalls.single().name)
        assertEquals("{\"city\":\"Dhaka\"}", response.toolCalls.single().arguments)
        assertEquals(10, response.usage?.promptTokens)
        assertEquals(5, response.usage?.completionTokens)
        assertEquals(15, response.usage?.totalTokens)
        assertEquals(2, response.usage?.cachedPromptTokens)
        assertEquals(3, response.usage?.reasoningTokens)
    }

    @Test
    fun openAiDecodesStreamingChunksAndDoneSentinel() {
        val reasoning = openAiCodec.decodeStreamEvent(
            """{"choices":[{"delta":{"reasoning_content":"Let me think"}}]}""",
        )
        assertEquals(listOf(AiStreamEvent.ReasoningDelta("Let me think")), reasoning)

        val text = openAiCodec.decodeStreamEvent(
            """{"choices":[{"delta":{"content":"Hel"}}]}""",
        )
        assertEquals(listOf(AiStreamEvent.TextDelta("Hel")), text)

        val toolDelta = openAiCodec.decodeStreamEvent(
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","function":{"name":"weather","arguments":"{\"ci"}}]}}]}""",
        )
        assertEquals(
            listOf(
                AiStreamEvent.ToolCallDelta(
                    id = "call_1",
                    index = 0,
                    name = "weather",
                    argumentsDelta = "{\"ci",
                ),
            ),
            toolDelta,
        )

        val finish = openAiCodec.decodeStreamEvent(
            """{"choices":[{"delta":{},"finish_reason":"stop"}]}""",
        )
        assertEquals(listOf(AiStreamEvent.Done(AiFinishReason.Stop)), finish)

        val usage = openAiCodec.decodeStreamEvent(
            """{"choices":[],"usage":{"prompt_tokens":4,"completion_tokens":2,"total_tokens":6}}""",
        )
        val usageEvent = usage.single() as AiStreamEvent.UsageReceived
        assertEquals(6, usageEvent.usage.totalTokens)

        assertEquals(listOf(AiStreamEvent.Done()), openAiCodec.decodeStreamEvent("[DONE]"))
        assertEquals(emptyList(), openAiCodec.decodeStreamEvent(""))
    }

    @Test
    fun openAiDecodesErrorPayload() {
        val error = openAiCodec.decodeError(
            429,
            """{"error":{"message":"Rate limit reached","type":"rate_limit_error","code":"rate_limit_exceeded","param":null,"request_id":"req_1"}}""",
        )

        assertEquals("Rate limit reached", error.message)
        assertEquals(429, error.statusCode)
        assertEquals("rate_limit_error", error.type)
        assertEquals("rate_limit_exceeded", error.code)
        assertEquals("req_1", error.requestId)

        val plain = openAiCodec.decodeError(500, "Internal Server Error")
        assertEquals("Internal Server Error", plain.message)
        assertEquals(500, plain.statusCode)
    }

    @Test
    fun openRouterDecodesRichModelCatalog() {
        val json = NairaAiJson.parseToJsonElement(
            """
            {"data":[{
              "id":"anthropic/claude-sonnet-5.6",
              "name":"Anthropic: Claude Sonnet 5.6",
              "created":1700000000,
              "description":"A model",
              "context_length":200000,
              "architecture":{"modality":"text+image->text","input_modalities":["text","image"]},
              "pricing":{"prompt":"0.000003","completion":"0.000015"},
              "top_provider":{"context_length":200000,"max_completion_tokens":64000},
              "supported_parameters":["tools","temperature"]
            }]}
            """.trimIndent(),
        )

        val model = openRouterCodec.decodeModels(json).single()

        assertEquals("anthropic/claude-sonnet-5.6", model.id)
        assertEquals("Anthropic: Claude Sonnet 5.6", model.name)
        assertEquals("anthropic", model.ownedBy)
        assertEquals(200000, model.contextLength)
        assertEquals(64000, model.maxOutputTokens)
        assertEquals(listOf("text", "image"), model.inputModalities)
        assertEquals(true, model.supportsTools)
        assertEquals(listOf("tools", "temperature"), model.supportedParameters)
        assertEquals("0.000003", model.pricing["prompt"])
        assertEquals("0.000015", model.pricing["completion"])
    }

    @Test
    fun geminiStripsModelsPrefixFromCatalog() {
        val json = NairaAiJson.parseToJsonElement(
            """
            {"data":[
              {"id":"models/gemini-2.5-flash","object":"model","owned_by":"google"},
              {"id":"gemini-2.5-pro","object":"model","owned_by":"google"}
            ]}
            """.trimIndent(),
        )

        val models = geminiCodec.decodeModels(json)

        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), models.map { it.id })
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), models.map { it.name })
    }

    @Test
    fun metaCodecEncodesMetaSpecificRequest() {
        val encoded = metaCodec.encodeChatRequest(sampleRequest)

        assertEquals("512", encoded["max_completion_tokens"]?.jsonPrimitive?.content)
        assertNull(encoded["max_tokens"])
        assertNull(encoded["stream_options"])
        assertNull(encoded["stop"])
        assertNull(encoded["presence_penalty"])
        assertNull(encoded["frequency_penalty"])
        assertNull(encoded["seed"])
        assertEquals("weather", encoded["tools"]!!.jsonArray.single().jsonObject["function"]!!.jsonObject["name"]?.jsonPrimitive?.content)
    }

    @Test
    fun metaCodecDecodesNativeResponse() {
        val json = NairaAiJson.parseToJsonElement(
            """
            {
              "id": "chatcmpl-meta",
              "completion_message": {
                "role": "assistant",
                "content": {"type":"text","text":"Hello from Llama"},
                "stop_reason": "stop"
              },
              "metrics": [
                {"metric": "num_prompt_tokens", "value": 12, "unit": "tokens"},
                {"metric": "num_completion_tokens", "value": 8, "unit": "tokens"},
                {"metric": "num_total_tokens", "value": 20, "unit": "tokens"}
              ]
            }
            """.trimIndent(),
        )

        val response = metaCodec.decodeChatResponse(json)

        assertEquals("chatcmpl-meta", response.id)
        assertEquals("Hello from Llama", response.content)
        assertEquals(AiFinishReason.Stop, response.finishReason)
        assertEquals(12, response.usage?.promptTokens)
        assertEquals(8, response.usage?.completionTokens)
        assertEquals(20, response.usage?.totalTokens)
    }

    @Test
    fun metaCodecDecodesNativeStreamingEvents() {
        val progress = metaCodec.decodeStreamEvent(
            """{"id":"1","event":{"event_type":"progress","delta":{"type":"text","text":"Hel"}}}""",
        )
        assertEquals(listOf(AiStreamEvent.TextDelta("Hel")), progress)

        val complete = metaCodec.decodeStreamEvent(
            """{"id":"1","event":{"event_type":"complete","stop_reason":"stop","delta":{"type":"text","text":"lo"}}}""",
        )
        assertEquals(
            listOf(AiStreamEvent.TextDelta("lo"), AiStreamEvent.Done(AiFinishReason.Stop)),
            complete,
        )

        val metrics = metaCodec.decodeStreamEvent(
            """{"id":"1","event":{"event_type":"metrics","metrics":[{"metric":"num_total_tokens","value":9}]}}""",
        )
        assertEquals(9, (metrics.single() as AiStreamEvent.UsageReceived).usage.totalTokens)
    }

    @Test
    fun metaCodecDecodesModelsFromArrayOrObject() {
        val asArray = metaCodec.decodeModels(
            NairaAiJson.parseToJsonElement("""[{"id":"Llama-3.3-70B-Instruct","owned_by":"Meta"}]"""),
        )
        assertEquals("Llama-3.3-70B-Instruct", asArray.single().id)
        assertEquals("Meta", asArray.single().ownedBy)

        val asObject = metaCodec.decodeModels(
            NairaAiJson.parseToJsonElement("""{"data":[{"id":"Llama-4-Maverick-17B-128E-Instruct-FP8"}]}"""),
        )
        assertEquals("Llama-4-Maverick-17B-128E-Instruct-FP8", asObject.single().id)
    }

    @Test
    fun streamAccumulatorBuildsFullResponse() {
        val accumulator = AiStreamAccumulator()
        accumulator.add(AiStreamEvent.TextDelta("Hello"))
        accumulator.add(AiStreamEvent.TextDelta(" world"))
        accumulator.add(AiStreamEvent.ReasoningDelta("hmm"))
        accumulator.add(AiStreamEvent.ToolCallDelta(id = "call_1", index = 0, name = "weather", argumentsDelta = "{\"ci"))
        accumulator.add(AiStreamEvent.ToolCallDelta(id = null, index = 0, name = null, argumentsDelta = "ty\":\"Dhaka\"}"))
        accumulator.add(AiStreamEvent.UsageReceived(io.naira.assistant.ai.core.AiUsage(totalTokens = 7)))
        accumulator.add(AiStreamEvent.Done(AiFinishReason.ToolCalls))

        val response = accumulator.build()

        assertTrue(accumulator.isDone)
        assertEquals("Hello world", response.content)
        assertEquals("hmm", response.reasoning)
        assertEquals(AiFinishReason.ToolCalls, response.finishReason)
        assertEquals(7, response.usage?.totalTokens)
        assertEquals("call_1", response.toolCalls.single().id)
        assertEquals("weather", response.toolCalls.single().name)
        assertEquals("{\"city\":\"Dhaka\"}", response.toolCalls.single().arguments)
    }
}
