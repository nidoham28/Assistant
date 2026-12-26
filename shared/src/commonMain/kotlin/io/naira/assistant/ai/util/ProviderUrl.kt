package io.naira.assistant.ai.util

import io.ktor.client.HttpClient
import io.ktor.http.encodeURLPathPart

/**
 * Normalizes a user-supplied base URL and resolves provider endpoints against it.
 */
fun normalizeBaseUrl(
    baseUrl: String,
    knownEndpointSuffixes: List<String> = emptyList(),
): String {
    var normalized = baseUrl.trim().trimEnd('/')
    if (normalized.isEmpty()) return normalized

    for (suffix in knownEndpointSuffixes) {
        val cleaned = suffix.trim('/')
        if (cleaned.isNotEmpty() && normalized.endsWith("/$cleaned")) {
            normalized = normalized.removeSuffix("/$cleaned").trimEnd('/')
            break
        }
    }
    return normalized
}

fun resolveEndpoint(baseUrl: String, path: String): String {
    val pathTrimmed = path.trim()
    if (pathTrimmed.startsWith("http://") || pathTrimmed.startsWith("https://")) return pathTrimmed
    val base = normalizeBaseUrl(baseUrl)
    val relative = pathTrimmed.trimStart('/')
    if (relative.isEmpty()) return base
    if (base.endsWith("/$relative")) return base
    return "$base/$relative"
}

fun encodePathSegment(value: String): String =
    value.trim().removePrefix("models/").encodeURLPathPart()

fun createDefaultHttpClient(): HttpClient = HttpClient()
