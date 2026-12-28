package dev.martinvergara.capturas.settings

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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

/** Hand that holds the phone: main buttons go on its side. */
enum class Hand { Right, Left }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val accent: Accent = Accent.Lagoon,
    val haptics: Boolean = true,
    val hand: Hand = Hand.Right,
    /** Thumbnails per row on a phone in portrait (pinch to change). */
    val gridColumns: Int = 3,
    val onboarded: Boolean = false,
    /** Folders indexed besides the screenshot ones, as MediaStore relative paths ("Pictures/Recortes/"). */
    val extraFolders: List<String> = emptyList(),
    /** Analyze the history only while charging; new screenshots are always analyzed right away. */
    val backlogOnlyCharging: Boolean = false,
    /** Notification with quick actions right after a screenshot. */
    val notifyNew: Boolean = true,
    /** Days a screenshot marked temporary lives before going to the trash. */
    val temporaryDays: Int = 7,
    /** Classifier version the index was last sorted with (see Classifier.VERSION). */
    val classifierVersion: Int = 1,
    /** Whether the index already stores its duplicate groups (since 0.3; see DuplicateIndex). */
    val duplicatesGrouped: Boolean = false,
    /** A notification the day before temporary screenshots go to the trash. */
    val warnBeforeTrash: Boolean = true,
    /** The next screenshot (from the Quick Settings tile) is born temporary. */
    val nextIsTemporary: Boolean = false,
    /** Obsidian vault folder (SAF tree URI). */
    val vaultUri: String? = null,
    /** Paths inside the vault; blank = the default in the app's language (see Obsidian). */
    val linksNote: String = "",
    val notesFolder: String = "",
    val attachmentsFolder: String = "",
)

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val accent = stringPreferencesKey("accent")
        val haptics = booleanPreferencesKey("haptics")
        val hand = stringPreferencesKey("hand")
        val gridColumns = intPreferencesKey("grid_columns")
        val onboarded = booleanPreferencesKey("onboarded")
        val extraFolders = stringPreferencesKey("extra_folders")
        val backlogOnlyCharging = booleanPreferencesKey("backlog_only_charging")
        val notifyNew = booleanPreferencesKey("notify_new")
        val temporaryDays = intPreferencesKey("temporary_days")
        val classifierVersion = intPreferencesKey("classifier_version")
        val duplicatesGrouped = booleanPreferencesKey("duplicates_grouped")
        val warnBeforeTrash = booleanPreferencesKey("warn_before_trash")
        val nextIsTemporary = booleanPreferencesKey("next_is_temporary")
        val vaultUri = stringPreferencesKey("vault_uri")
        val linksNote = stringPreferencesKey("links_note")
        val notesFolder = stringPreferencesKey("notes_folder")
        val attachmentsFolder = stringPreferencesKey("attachments_folder")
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
            hand = this[Keys.hand].toEnum(defaults.hand),
            gridColumns = this[Keys.gridColumns] ?: defaults.gridColumns,
            onboarded = this[Keys.onboarded] ?: defaults.onboarded,
            extraFolders = this[Keys.extraFolders]?.split('\n')?.filter { it.isNotBlank() } ?: defaults.extraFolders,
            backlogOnlyCharging = this[Keys.backlogOnlyCharging] ?: defaults.backlogOnlyCharging,
            notifyNew = this[Keys.notifyNew] ?: defaults.notifyNew,
            temporaryDays = this[Keys.temporaryDays] ?: defaults.temporaryDays,
            classifierVersion = this[Keys.classifierVersion] ?: defaults.classifierVersion,
            duplicatesGrouped = this[Keys.duplicatesGrouped] ?: defaults.duplicatesGrouped,
            warnBeforeTrash = this[Keys.warnBeforeTrash] ?: defaults.warnBeforeTrash,
            nextIsTemporary = this[Keys.nextIsTemporary] ?: defaults.nextIsTemporary,
            vaultUri = this[Keys.vaultUri] ?: defaults.vaultUri,
            linksNote = this[Keys.linksNote] ?: defaults.linksNote,
            notesFolder = this[Keys.notesFolder] ?: defaults.notesFolder,
            attachmentsFolder = this[Keys.attachmentsFolder] ?: defaults.attachmentsFolder,
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.theme] = s.themeMode.name
        this[Keys.dynamicColor] = s.dynamicColor
        this[Keys.accent] = s.accent.name
        this[Keys.haptics] = s.haptics
        this[Keys.hand] = s.hand.name
        this[Keys.gridColumns] = s.gridColumns
        this[Keys.onboarded] = s.onboarded
        this[Keys.extraFolders] = s.extraFolders.joinToString("\n")
        this[Keys.backlogOnlyCharging] = s.backlogOnlyCharging
        this[Keys.notifyNew] = s.notifyNew
        this[Keys.temporaryDays] = s.temporaryDays
        this[Keys.classifierVersion] = s.classifierVersion
        this[Keys.duplicatesGrouped] = s.duplicatesGrouped
        this[Keys.warnBeforeTrash] = s.warnBeforeTrash
        this[Keys.nextIsTemporary] = s.nextIsTemporary
        if (s.vaultUri != null) this[Keys.vaultUri] = s.vaultUri else remove(Keys.vaultUri)
        this[Keys.linksNote] = s.linksNote
        this[Keys.notesFolder] = s.notesFolder
        this[Keys.attachmentsFolder] = s.attachmentsFolder
    }
}

/** Stored enum name back to its value; unknown or missing names (renamed in an update) fall back to [default]. */
internal inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
