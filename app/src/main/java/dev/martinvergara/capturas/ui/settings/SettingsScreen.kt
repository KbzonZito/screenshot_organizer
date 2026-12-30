package dev.martinvergara.capturas.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.martinvergara.capturas.BuildConfig
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Backup
import dev.martinvergara.capturas.actions.NoteTemplate
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.actions.WeeklyNote
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.AboutRoute
import dev.martinvergara.capturas.ui.AiRoute
import dev.martinvergara.capturas.ui.DuplicatesRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.RulesRoute
import dev.martinvergara.capturas.ui.StatsRoute
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.formatDate
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.work.BackupWorker
import dev.martinvergara.capturas.work.Jobs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            Graph.settings.update { it.copy(backupUri = uri.toString(), backupFailed = false) }
            // The first one right away, so it is clear that it works
            BackupWorker.runNow(context)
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

    Column(Modifier.fillMaxSize()) {
        TabPage(stringResource(R.string.settings), Modifier.weight(1f)) {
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
            SwitchRow(
                title = stringResource(R.string.settings_coupons),
                summary = stringResource(R.string.settings_coupons_summary),
                checked = settings.couponReminders,
                onChange = { on -> update { s -> s.copy(couponReminders = on) } },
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
                SwitchRow(
                    title = stringResource(R.string.weekly_note),
                    summary = stringResource(R.string.weekly_note_summary),
                    checked = settings.weeklyNote,
                    onChange = { on ->
                        update { s -> s.copy(weeklyNote = on) }
                        if (on) scope.launch { Graph.settings.settings.first { it.weeklyNote }; WeeklyNote.writeIfDue(context) }
                    },
                )
                TemplateField(settings.noteTemplate) { v -> onUpdate { it.copy(noteTemplate = v) } }
                TextButton(onClick = {
                    releaseFolder(context, vault.toString(), settings.backupUri)
                    onUpdate { it.copy(vaultUri = null) }
                }) { Text(stringResource(R.string.obsidian_disconnect)) }
            }
        }

        Section("Shoebox AI") {
            ActionRow(Icons.Outlined.AutoAwesome, stringResource(R.string.ai_row), stringResource(R.string.ai_row_summary)) { navigator.open(AiRoute) }
        }

        Section(stringResource(R.string.settings_more)) {
            ActionRow(Icons.Outlined.BarChart, stringResource(R.string.stats_title), stringResource(R.string.stats_summary)) { navigator.open(StatsRoute) }
            ActionRow(Icons.Outlined.Upload, stringResource(R.string.backup_export), stringResource(R.string.backup_summary)) {
                exporter.launch("shoebox-backup.json")
            }
            ActionRow(Icons.Outlined.Download, stringResource(R.string.backup_import), null) { importer.launch(arrayOf("application/json")) }
            val folder = settings.backupUri
            SwitchRow(
                title = stringResource(R.string.backup_auto),
                summary = when {
                    folder == null -> stringResource(R.string.backup_auto_off)
                    settings.backupFailed -> stringResource(R.string.backup_auto_failed)
                    settings.lastBackupAt > 0 -> stringResource(R.string.backup_auto_last, formatDate(settings.lastBackupAt))
                    else -> stringResource(R.string.backup_auto_on)
                },
                checked = folder != null,
                onChange = { on ->
                    if (on) backupPicker.launch(null) else {
                        folder?.let { releaseFolder(context, it, settings.vaultUri) }
                        update { s -> s.copy(backupUri = null, backupFailed = false) }
                    }
                },
            )
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
        }

        Section(stringResource(R.string.settings_about)) {
            Text(
                stringResource(R.string.settings_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow(Icons.Outlined.Info, stringResource(R.string.about_title), stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) { navigator.open(AboutRoute) }
        }
        }
        BackBox(navigator::back)
    }
}

/** Gives back the access to a folder, unless the other feature uses the same one. */
private fun releaseFolder(context: Context, folder: String, other: String?) {
    if (folder == other) return
    runCatching {
        context.contentResolver.releasePersistableUriPermission(
            Uri.parse(folder), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }
}

/** The user's own note. Blank keeps the usual one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateField(value: String, onSave: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.template)) },
        placeholder = { Text(stringResource(R.string.template_default)) },
        supportingText = { Text(stringResource(R.string.template_variables) + " " + NoteTemplate.VARIABLES.joinToString(" ") { "{{$it}}" }) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        maxLines = 14,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused && text != value) onSave(text) },
    )
    Row {
        if (text.isBlank()) TextButton(onClick = { onSave(NoteTemplate.EXAMPLE) }) { Text(stringResource(R.string.template_example)) }
        else TextButton(onClick = { text = ""; onSave("") }) { Text(stringResource(R.string.template_reset)) }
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
