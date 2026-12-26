package io.naira.assistant.ai.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

val NairaAiJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    encodeDefaults = false
}

fun JsonElement?.asStringOrNull(): String? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.content
}

fun JsonElement?.asIntOrNull(): Int? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() }
}

fun JsonElement?.asLongOrNull(): Long? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.let { it.longOrNull ?: it.content.toLongOrNull() }
}

fun JsonElement?.asDoubleOrNull(): Double? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
}

fun JsonElement?.asBooleanOrNull(): Boolean? {
    if (this == null || this is JsonNull) return null
    return (this as? JsonPrimitive)?.let { it.booleanOrNull ?: it.content.toBooleanStrictOrNull() }
}

fun JsonObject.string(key: String): String? = this[key].asStringOrNull()

fun JsonObject.int(key: String): Int? = this[key].asIntOrNull()

fun JsonObject.long(key: String): Long? = this[key].asLongOrNull()

fun JsonObject.double(key: String): Double? = this[key].asDoubleOrNull()

fun JsonObject.boolean(key: String): Boolean? = this[key].asBooleanOrNull()

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

fun JsonObject.objects(key: String): List<JsonObject> =
    array(key)?.mapNotNull { it as? JsonObject }.orEmpty()

fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject
