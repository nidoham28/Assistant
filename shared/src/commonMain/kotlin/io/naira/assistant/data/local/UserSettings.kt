package io.naira.assistant.data.local

import com.russhwolf.settings.Settings
import io.naira.assistant.ui.theme.ThemeMode

/**
 * Persists user preferences via multiplatform-settings.
 */
class UserSettings(private val settings: Settings) {
    var themeMode: String
        get() = settings.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE)
        set(value) {
            settings.putString(KEY_THEME_MODE, value)
        }

    /**
     * Currently selected AI provider id (see `AiProviderRegistry`).
     */
    var aiProviderId: String
        get() = settings.getString(KEY_AI_PROVIDER_ID, DEFAULT_AI_PROVIDER_ID)
        set(value) {
            settings.putString(KEY_AI_PROVIDER_ID, value)
        }

    fun apiKeyFor(providerId: String): String {
        val key = settings.getString(apiKeyKey(providerId), "")
        if (key.isNotBlank()) return key
        // Legacy single-provider key written before multi-provider support.
        return if (providerId == DEFAULT_AI_PROVIDER_ID) {
            settings.getString(LEGACY_OPENAI_API_KEY, "")
        } else {
            ""
        }
    }

    fun setApiKeyFor(providerId: String, apiKey: String) {
        settings.putString(apiKeyKey(providerId), apiKey)
        if (providerId == DEFAULT_AI_PROVIDER_ID) {
            settings.putString(LEGACY_OPENAI_API_KEY, apiKey)
        }
    }

    fun modelFor(providerId: String): String =
        settings.getString(modelKey(providerId), "")

    fun setModelFor(providerId: String, model: String) {
        settings.putString(modelKey(providerId), model)
    }

    fun baseUrlFor(providerId: String): String =
        settings.getString(baseUrlKey(providerId), "")

    fun setBaseUrlFor(providerId: String, baseUrl: String) {
        settings.putString(baseUrlKey(providerId), baseUrl)
    }

    /** Backwards-compatible accessor for the OpenAI key. */
    var openAiApiKey: String
        get() = apiKeyFor(DEFAULT_AI_PROVIDER_ID)
        set(value) = setApiKeyFor(DEFAULT_AI_PROVIDER_ID, value)

    companion object {
        const val DEFAULT_THEME_MODE = ThemeMode.System.name
        const val DEFAULT_AI_PROVIDER_ID = "openai"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AI_PROVIDER_ID = "ai_provider_id"
        private const val LEGACY_OPENAI_API_KEY = "openai_api_key"
        private const val KEY_AI_API_KEY_PREFIX = "ai_api_key_"
        private const val KEY_AI_MODEL_PREFIX = "ai_model_"
        private const val KEY_AI_BASE_URL_PREFIX = "ai_base_url_"

        private fun apiKeyKey(providerId: String) = "$KEY_AI_API_KEY_PREFIX$providerId"
        private fun modelKey(providerId: String) = "$KEY_AI_MODEL_PREFIX$providerId"
        private fun baseUrlKey(providerId: String) = "$KEY_AI_BASE_URL_PREFIX$providerId"
    }
}
