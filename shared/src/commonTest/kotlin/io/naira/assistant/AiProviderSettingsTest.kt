package io.naira.assistant

import com.russhwolf.settings.MapSettings
import io.naira.assistant.app.AppContainer
import io.naira.assistant.data.local.UserSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiProviderSettingsTest {

    @Test
    fun apiKeysModelsAndBaseUrlsAreStoredPerProvider() {
        val settings = UserSettings(MapSettings())

        settings.setApiKeyFor("openai", "sk-openai")
        settings.setApiKeyFor("gemini", "gem-key")
        settings.setModelFor("gemini", "gemini-2.5-pro")
        settings.setBaseUrlFor("openrouter", "https://proxy.example/v1")

        assertEquals("sk-openai", settings.apiKeyFor("openai"))
        assertEquals("gem-key", settings.apiKeyFor("gemini"))
        assertEquals("", settings.apiKeyFor("groq"))
        assertEquals("gemini-2.5-pro", settings.modelFor("gemini"))
        assertEquals("", settings.modelFor("openai"))
        assertEquals("https://proxy.example/v1", settings.baseUrlFor("openrouter"))
        assertEquals("", settings.baseUrlFor("openai"))
    }

    @Test
    fun legacyOpenAiApiKeyIsStillReadAndWritten() {
        val raw = MapSettings().apply { putString("openai_api_key", "legacy-key") }
        val fromLegacy = UserSettings(raw)
        assertEquals("legacy-key", fromLegacy.apiKeyFor("openai"))
        assertEquals("legacy-key", fromLegacy.openAiApiKey)

        val fresh = UserSettings(MapSettings())
        fresh.openAiApiKey = "sk-new"
        assertEquals("sk-new", fresh.apiKeyFor("openai"))
        assertEquals("", fresh.apiKeyFor("gemini"))
    }

    @Test
    fun containerResolvesProviderConfigWithDefaultsAndOverrides() {
        val settings = UserSettings(MapSettings())
        val container = AppContainer(userSettings = settings)

        val defaultConfig = container.providerConfig()
        assertEquals("openai", defaultConfig.providerId)
        assertEquals("gpt-4o-mini", defaultConfig.model)
        assertEquals("https://api.openai.com/v1", defaultConfig.baseUrl)
        assertEquals("OpenAI", defaultConfig.providerName)
        assertEquals("", defaultConfig.apiKey)

        settings.aiProviderId = "tokensbd"
        settings.setApiKeyFor("tokensbd", "tb-key")
        settings.setModelFor("tokensbd", "anthropic/claude-sonnet-5.5")

        val selected = container.providerConfig()
        assertEquals("tokensbd", selected.providerId)
        assertEquals("tb-key", selected.apiKey)
        assertEquals("anthropic/claude-sonnet-5.5", selected.model)
        assertEquals("https://tokens.bd/v1", selected.baseUrl)
        assertEquals("TokensBD", selected.providerName)

        val gemini = container.providerConfig("gemini")
        assertEquals("gemini-2.5-flash", gemini.model)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai", gemini.baseUrl)
    }

    @Test
    fun saveProviderConfigPersistsSelection() {
        val settings = UserSettings(MapSettings())
        val container = AppContainer(userSettings = settings)

        container.saveProviderConfig(
            container.providerConfig("groq").copy(
                apiKey = "  gsk_key  ",
                model = "openai/gpt-oss-120b",
            ),
        )

        assertEquals("groq", settings.aiProviderId)
        assertEquals("gsk_key", settings.apiKeyFor("groq"))
        assertEquals("openai/gpt-oss-120b", settings.modelFor("groq"))
        assertEquals("https://api.groq.com/openai/v1", settings.baseUrlFor("groq"))
    }

    @Test
    fun registryFallsBackToDefaultForUnknownProvider() {
        val container = AppContainer(userSettings = UserSettings(MapSettings()))
        val config = container.providerConfig("does-not-exist")
        assertEquals("openai", config.providerId)
        assertTrue(container.aiProviders.all.size == 7)
    }
}
