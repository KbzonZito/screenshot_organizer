package dev.martinvergara.capturas.settings

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

/** Hand that holds the phone: main buttons go on its side. */
enum class Hand { Right, Left }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val style: BoxStyle = BoxStyle(),
    /** The combination saved with "Save mine". */
    val myStyle: BoxStyle? = null,
    val haptics: Boolean = true,
    val hand: Hand = Hand.Right,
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
    /** Folder for the weekly backup (SAF tree URI); null = off. */
    val backupUri: String? = null,
    val lastBackupAt: Long = 0,
    /** Whether the last weekly backup could not be written. */
    val backupFailed: Boolean = false,
    /** Version whose news were last seen; blank before 0.6. */
    val seenVersion: String = "",
    val firstUsedAt: Long = 0,
    /** The one-time "Is Shoebox useful?" card was answered. */
    val supportAsked: Boolean = false,
    /** Obsidian note, with {{variables}}; blank = the usual one (see NoteTemplate). */
    val noteTemplate: String = "",
    /** A note in Obsidian every week with what was kept. */
    val weeklyNote: Boolean = false,
    /** Remind of a coupon the day before it runs out. */
    val couponReminders: Boolean = true,
    /** Newest first. */
    val recentSearches: List<String> = emptyList(),
    /** Apps the user changed from what [dev.martinvergara.capturas.ai.AiApps] decides on its own. */
    val aiAllowed: List<String> = emptyList(),
    val aiBlocked: List<String> = emptyList(),
    /** Last week written to Obsidian ("2026-W52"). */
    val weekNoted: String = "",
)

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val style = stringPreferencesKey("style")
        val myStyle = stringPreferencesKey("my_style")
        // Before 0.6: only read, to carry the old look over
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
        val backupUri = stringPreferencesKey("backup_uri")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val backupFailed = booleanPreferencesKey("backup_failed")
        val seenVersion = stringPreferencesKey("seen_version")
        val firstUsedAt = longPreferencesKey("first_used_at")
        val supportAsked = booleanPreferencesKey("support_asked")
        val noteTemplate = stringPreferencesKey("note_template")
        val weeklyNote = booleanPreferencesKey("weekly_note")
        val couponReminders = booleanPreferencesKey("coupon_reminders")
        val recentSearches = stringPreferencesKey("recent_searches")
        val aiAllowed = stringPreferencesKey("ai_allowed")
        val aiBlocked = stringPreferencesKey("ai_blocked")
        val weekNoted = stringPreferencesKey("week_noted")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.read() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p -> p.write(transform(p.read())) }
    }

    private fun Preferences.read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[Keys.theme].toEnum(defaults.themeMode),
            style = BoxStyle.decode(this[Keys.style])
                ?: BoxStyle.from(this[Keys.accent].takeIf { this[Keys.dynamicColor] == false }, this[Keys.gridColumns]),
            myStyle = BoxStyle.decode(this[Keys.myStyle]),
            haptics = this[Keys.haptics] ?: defaults.haptics,
            hand = this[Keys.hand].toEnum(defaults.hand),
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
            backupUri = this[Keys.backupUri],
            lastBackupAt = this[Keys.lastBackupAt] ?: defaults.lastBackupAt,
            backupFailed = this[Keys.backupFailed] ?: defaults.backupFailed,
            seenVersion = this[Keys.seenVersion] ?: defaults.seenVersion,
            firstUsedAt = this[Keys.firstUsedAt] ?: defaults.firstUsedAt,
            supportAsked = this[Keys.supportAsked] ?: defaults.supportAsked,
            noteTemplate = this[Keys.noteTemplate] ?: defaults.noteTemplate,
            weeklyNote = this[Keys.weeklyNote] ?: defaults.weeklyNote,
            couponReminders = this[Keys.couponReminders] ?: defaults.couponReminders,
            recentSearches = this[Keys.recentSearches]?.split('\n')?.filter { it.isNotBlank() } ?: defaults.recentSearches,
            aiAllowed = this[Keys.aiAllowed]?.split('\n')?.filter { it.isNotBlank() } ?: defaults.aiAllowed,
            aiBlocked = this[Keys.aiBlocked]?.split('\n')?.filter { it.isNotBlank() } ?: defaults.aiBlocked,
            weekNoted = this[Keys.weekNoted] ?: defaults.weekNoted,
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.theme] = s.themeMode.name
        this[Keys.style] = s.style.encode()
        s.myStyle?.let { this[Keys.myStyle] = it.encode() }
        this[Keys.haptics] = s.haptics
        this[Keys.hand] = s.hand.name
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
        if (s.backupUri != null) this[Keys.backupUri] = s.backupUri else remove(Keys.backupUri)
        this[Keys.lastBackupAt] = s.lastBackupAt
        this[Keys.backupFailed] = s.backupFailed
        this[Keys.seenVersion] = s.seenVersion
        this[Keys.firstUsedAt] = s.firstUsedAt
        this[Keys.supportAsked] = s.supportAsked
        this[Keys.noteTemplate] = s.noteTemplate
        this[Keys.weeklyNote] = s.weeklyNote
        this[Keys.couponReminders] = s.couponReminders
        this[Keys.recentSearches] = s.recentSearches.joinToString("\n")
        this[Keys.aiAllowed] = s.aiAllowed.joinToString("\n")
        this[Keys.aiBlocked] = s.aiBlocked.joinToString("\n")
        this[Keys.weekNoted] = s.weekNoted
    }
}

/** Stored enum name back to its value; unknown or missing names (renamed in an update) fall back to [default]. */
internal inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
