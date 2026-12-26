package io.naira.assistant.data.local

import com.russhwolf.settings.Settings

/**
 * Persists user preferences via multiplatform-settings.
 */
class UserSettings(private val settings: Settings) {
    var themeMode: String
        get() = settings.getString(KEY_THEME_MODE, DEFAULT_THEME_MODE)
        set(value) {
            settings.putString(KEY_THEME_MODE, value)
        }

    companion object {
        const val DEFAULT_THEME_MODE = "System"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
