package dev.martinvergara.capturas.settings

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

/** Accent colors offered when wallpaper colors are off. */
enum class Accent(val seed: Color) {
    Lagoon(Color(0xFF00696D)),
    Indigo(Color(0xFF3F51B5)),
    Crimson(Color(0xFFC62828)),
    Amber(Color(0xFFF9A825)),
    Violet(Color(0xFF7E57C2)),
    Graphite(Color(0xFF546E7A)),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val accent: Accent = Accent.Lagoon,
    val haptics: Boolean = true,
)

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val accent = stringPreferencesKey("accent")
        val haptics = booleanPreferencesKey("haptics")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.read() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p -> p.write(transform(p.read())) }
    }

    private fun Preferences.read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[Keys.theme].toEnum(defaults.themeMode),
            dynamicColor = this[Keys.dynamicColor] ?: defaults.dynamicColor,
            accent = this[Keys.accent].toEnum(defaults.accent),
            haptics = this[Keys.haptics] ?: defaults.haptics,
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.theme] = s.themeMode.name
        this[Keys.dynamicColor] = s.dynamicColor
        this[Keys.accent] = s.accent.name
        this[Keys.haptics] = s.haptics
    }
}

/** Stored enum name back to its value; unknown or missing names (renamed in an update) fall back to [default]. */
internal inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
