package io.naira.assistant

import com.russhwolf.settings.MapSettings
import io.naira.assistant.data.local.UserSettings
import io.naira.assistant.ui.theme.ThemeManager
import io.naira.assistant.ui.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals

class UserSettingsTest {

    @Test
    fun themeModeDefaultsToSystem() {
        val userSettings = UserSettings(MapSettings())

        assertEquals(UserSettings.DEFAULT_THEME_MODE, userSettings.themeMode)
    }

    @Test
    fun themeModeRoundTrips() {
        val settings = MapSettings()
        val userSettings = UserSettings(settings)

        userSettings.themeMode = ThemeMode.Dark.name

        assertEquals("Dark", settings.getString("theme_mode", ""))
        assertEquals("Dark", UserSettings(settings).themeMode)
    }

    @Test
    fun setThemeModePersistsSelection() {
        val userSettings = UserSettings(MapSettings())
        val manager = ThemeManager(userSettings = userSettings)

        manager.setThemeMode(ThemeMode.Light)

        assertEquals(ThemeMode.Light, manager.themeMode)
        assertEquals(ThemeMode.Light.name, userSettings.themeMode)
    }
}
