package dev.martinvergara.capturas.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.IconButton
import dev.martinvergara.capturas.work.Jobs
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.martinvergara.capturas.actions.Backup
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.settings.Hand
import dev.martinvergara.capturas.ui.DuplicatesRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.RulesRoute
import dev.martinvergara.capturas.ui.StatsRoute
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import dev.martinvergara.capturas.BuildConfig
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.settings.Accent
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.settings.ThemeMode
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.rememberTick

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(navigator: Navigator, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val settings = LocalAppSettings.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val tick = rememberTick()
    val update: ((AppSettings) -> AppSettings) -> Unit = { tick(); onUpdate(it) }
    var message by remember { mutableStateOf<String?>(null) }

    // "Media management": checked again whenever the user comes back from system settings
    var canManage by remember { mutableStateOf(MediaStore.canManageMedia(context)) }
    LifecycleResumeEffect(Unit) {
        canManage = MediaStore.canManageMedia(context)
        onPauseOrDispose {}
    }
    val vaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            onUpdate { it.copy(vaultUri = uri.toString()) }
        }
    }
    // Only the folder's path is kept: screenshots are still read through MediaStore
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let { DocumentsContract.getTreeDocumentId(it) }?.takeIf { it.startsWith("primary:") }?.substringAfter(':')?.trim('/')
        if (!path.isNullOrBlank() && path !in settings.extraFolders && !path.contains("Screenshots", ignoreCase = true)) {
            onUpdate { s -> s.copy(extraFolders = s.extraFolders + path) }
            Jobs.syncNow(context)
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = runCatching { Backup.export(context, uri) }
                .fold({ resources.getQuantityString(R.plurals.backup_exported, it, it) }, { resources.getString(R.string.backup_failed) })
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = runCatching { Backup.import(context, uri) }
                .fold({ resources.getQuantityString(R.plurals.backup_imported, it, it) }, { resources.getString(R.string.backup_failed) })
        }
    }

    TabPage(stringResource(R.string.settings)) {
        Section(stringResource(R.string.settings_appearance)) {
            Label(stringResource(R.string.settings_theme))
            Choice(
                options = ThemeMode.entries,
                selected = settings.themeMode,
                label = {
                    when (it) {
                        ThemeMode.System -> R.string.theme_system
                        ThemeMode.Light -> R.string.theme_light
                        ThemeMode.Dark -> R.string.theme_dark
                    }.let { id -> stringResource(id) }
                },
                onSelect = { mode -> update { s -> s.copy(themeMode = mode) } },
            )
            // Wallpaper colors exist on every supported version (minSdk 31)
            SwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_summary),
                checked = settings.dynamicColor,
                onChange = { on -> update { s -> s.copy(dynamicColor = on) } },
            )
            AnimatedVisibility(
                visible = !settings.dynamicColor,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    Label(stringResource(R.string.settings_accent))
                    AccentPicker(settings.accent) { accent -> update { s -> s.copy(accent = accent) } }
                }
            }
            SwitchRow(
                title = stringResource(R.string.settings_haptics),
                summary = stringResource(R.string.settings_haptics_summary),
                checked = settings.haptics,
                // No tick here: turning vibration off should not vibrate
                onChange = { on -> onUpdate { s -> s.copy(haptics = on) } },
            )
        }

        Section(stringResource(R.string.settings_layout)) {
            Label(stringResource(R.string.settings_hand))
            Text(stringResource(R.string.settings_hand_summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Choice(
                options = Hand.entries,
                selected = settings.hand,
                label = { stringResource(if (it == Hand.Right) R.string.hand_right else R.string.hand_left) },
                onSelect = { hand -> update { s -> s.copy(hand = hand) } },
            )
            Label(stringResource(R.string.settings_columns, settings.gridColumns))
            Slider(
                value = settings.gridColumns.toFloat(),
                onValueChange = { v -> if (v.roundToInt() != settings.gridColumns) update { s -> s.copy(gridColumns = v.roundToInt()) } },
                valueRange = 2f..6f,
                steps = 3,
            )
            Text(stringResource(R.string.settings_columns_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Section(stringResource(R.string.settings_screenshots)) {
            SwitchRow(
                title = stringResource(R.string.settings_notify),
                summary = stringResource(R.string.settings_notify_summary),
                checked = settings.notifyNew,
                onChange = { on -> update { s -> s.copy(notifyNew = on) } },
            )
            SwitchRow(
                title = stringResource(R.string.settings_charging),
                summary = stringResource(R.string.settings_charging_summary),
                checked = settings.backlogOnlyCharging,
                onChange = { on -> update { s -> s.copy(backlogOnlyCharging = on) } },
            )
            ActionRow(
                icon = Icons.Outlined.AdminPanelSettings,
                title = stringResource(R.string.settings_manage_media),
                summary = stringResource(if (canManage) R.string.settings_manage_media_on else R.string.settings_manage_media_off),
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:${context.packageName}")))
                },
            )
            Label(stringResource(R.string.settings_folders))
            Text(stringResource(R.string.settings_folders_summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            settings.extraFolders.forEach { folder ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(folder, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 16.dp))
                    IconButton(onClick = {
                        update { s -> s.copy(extraFolders = s.extraFolders - folder) }
                        Jobs.syncNow(context)
                    }) { Icon(Icons.Outlined.Close, stringResource(R.string.settings_folders_remove, folder)) }
                }
            }
            ActionRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.settings_folders_add), null) { folderPicker.launch(null) }
        }

        Section(stringResource(R.string.settings_temporary)) {
            Label(stringResource(R.string.settings_temporary_days))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 7, 14, 30).forEach { days ->
                    FilterChip(
                        selected = settings.temporaryDays == days,
                        onClick = { update { s -> s.copy(temporaryDays = days) } },
                        label = { Text(pluralStringResource(R.plurals.days, days, days)) },
                    )
                }
            }
            SwitchRow(
                title = stringResource(R.string.settings_warn),
                summary = stringResource(R.string.settings_warn_summary),
                checked = settings.warnBeforeTrash,
                onChange = { on -> update { s -> s.copy(warnBeforeTrash = on) } },
            )
            ActionRow(Icons.Outlined.FilterNone, stringResource(R.string.duplicates_title), null) { navigator.open(DuplicatesRoute) }
            ActionRow(Icons.AutoMirrored.Outlined.Rule, stringResource(R.string.rules), null) { navigator.open(RulesRoute) }
        }

        Section(stringResource(R.string.settings_obsidian)) {
            val vault = settings.vaultUri?.let { Uri.parse(it) }
            ActionRow(
                icon = Icons.Outlined.FolderOpen,
                title = stringResource(if (vault == null) R.string.obsidian_pick else R.string.obsidian_change),
                summary = vault?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':') } ?: stringResource(R.string.obsidian_pick_summary),
                onClick = { vaultPicker.launch(null) },
            )
            if (vault != null) {
                val paths = Obsidian.paths(context, settings)
                PathField(stringResource(R.string.obsidian_links_note), settings.linksNote, paths.linksNote) { v -> onUpdate { it.copy(linksNote = v) } }
                PathField(stringResource(R.string.obsidian_notes_folder), settings.notesFolder, paths.notesFolder) { v -> onUpdate { it.copy(notesFolder = v) } }
                PathField(stringResource(R.string.obsidian_attachments), settings.attachmentsFolder, paths.attachmentsFolder) { v -> onUpdate { it.copy(attachmentsFolder = v) } }
                TextButton(onClick = {
                    runCatching { context.contentResolver.releasePersistableUriPermission(vault, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                    onUpdate { it.copy(vaultUri = null) }
                }) { Text(stringResource(R.string.obsidian_disconnect)) }
            }
        }

        Section(stringResource(R.string.settings_more)) {
            ActionRow(Icons.Outlined.BarChart, stringResource(R.string.stats_title), stringResource(R.string.stats_summary)) { navigator.open(StatsRoute) }
            ActionRow(Icons.Outlined.Upload, stringResource(R.string.backup_export), stringResource(R.string.backup_summary)) {
                exporter.launch("shoebox-backup.json")
            }
            ActionRow(Icons.Outlined.Download, stringResource(R.string.backup_import), null) { importer.launch(arrayOf("application/json")) }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        }

        Section(stringResource(R.string.settings_language)) {
            LanguageChoice(tick)
        }

        Section(stringResource(R.string.settings_about)) {
            Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
            Text(
                stringResource(R.string.settings_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.settings_source),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow(Icons.Outlined.Favorite, stringResource(R.string.support), stringResource(R.string.support_summary)) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL))) }
            }
        }
    }
}

private const val KOFI_URL = "https://ko-fi.com/kbzonzito"

@Composable
private fun ActionRow(icon: ImageVector, title: String, summary: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A path inside the vault; empty shows the default as a placeholder. Saved when focus leaves. */
@Composable
private fun PathField(label: String, value: String, default: String, onSave: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        placeholder = { Text(default) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused && text != value) onSave(text.trim().trim('/')) },
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { if (option != selected) onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Accent.entries.forEach { accent ->
            val isSelected = accent == selected
            val scale by animateFloatAsState(
                if (isSelected) 1f else 0.82f,
                spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                label = "accent",
            )
            val ring by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                label = "ring",
            )
            Box(
                Modifier
                    .size(44.dp)
                    .scale(scale)
                    .border(2.dp, ring, CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(accent.seed)
                    .clickable(role = Role.RadioButton) { onSelect(accent) },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(isSelected, enter = fadeIn(), exit = fadeOut()) {
                    Icon(Icons.Outlined.Check, contentDescription = accent.name, tint = Color.White)
                }
            }
        }
    }
}

private enum class Language(val tag: String) { System(""), English("en"), Spanish("es") }

@Composable
private fun LanguageChoice(tick: () -> Unit) {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
    val selected = Language.entries.firstOrNull { it.tag == current && it != Language.System } ?: Language.System
    Choice(
        options = Language.entries,
        selected = selected,
        // Language names are shown in their own language
        label = {
            when (it) {
                Language.System -> stringResource(R.string.language_system)
                Language.English -> "English"
                Language.Spanish -> "Español"
            }
        },
        onSelect = {
            tick()
            AppCompatDelegate.setApplicationLocales(
                if (it == Language.System) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it.tag),
            )
        },
    )
}
