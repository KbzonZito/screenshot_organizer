package dev.martinvergara.capturas.ui.detail

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.formatDate
import dev.martinvergara.capturas.ui.components.openInGallery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The text read from the screenshot, selectable, plus the user's own note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextSheet(shot: Screenshot, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var note by remember(shot.id) { mutableStateOf(shot.note) }
    // Saved when the sheet goes away, not on every keystroke
    DisposableEffect(shot.id) {
        onDispose {
            if (note != shot.note) CoroutineScope(Dispatchers.IO).launch { Graph.db.screenshots().setNote(shot.id, note) }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row {
                Text(stringResource(R.string.text_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (shot.text.isNotBlank()) {
                    FilledTonalButton(onClick = { QuickActions.copy(context, shot.text) }) {
                        Icon(Icons.Outlined.ContentCopy, null)
                        Text(stringResource(R.string.copy_all), Modifier.padding(start = 8.dp))
                    }
                }
            }
            when {
                shot.analysisState == Analysis.PENDING -> Text(stringResource(R.string.text_pending), color = MaterialTheme.colorScheme.onSurfaceVariant)
                shot.text.isBlank() -> Text(stringResource(R.string.text_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> SelectionContainer {
                    Text(shot.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.heightIn(min = 40.dp))
                }
            }
            HorizontalDivider()
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.note)) },
                placeholder = { Text(stringResource(R.string.note_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Details of the file and the less frequent actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSheet(
    shot: Screenshot,
    found: List<Found>,
    vaultReady: Boolean,
    onObsidian: (String) -> Unit,
    onSaveLinks: () -> Unit,
    onRemind: () -> Unit,
    onExpense: () -> Unit,
    onVault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var note by remember { mutableStateOf(shot.note) }
    val links = found.count { it.type == FoundType.Link.name }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(shot.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(
                        formatDate(shot.dateTaken),
                        "${shot.width} × ${shot.height}",
                        Formatter.formatShortFileSize(context, shot.size),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(shot.relativePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SheetRow(Icons.Outlined.PhotoLibrary, R.string.open_in_gallery, null) { openInGallery(context, shot.id); onDismiss() }
            SheetRow(Icons.Outlined.NotificationsNone, R.string.remind_me, shot.remindAt?.let { formatDate(it) }) { onDismiss(); onRemind() }
            if (links > 0) SheetRow(Icons.Outlined.Link, R.string.save_links, pluralStringResource(R.plurals.links_found, links, links)) { onSaveLinks(); onDismiss() }
            SheetRow(Icons.Outlined.ReceiptLong, R.string.expense_add, null) { onDismiss(); onExpense() }
            SheetRow(
                if (shot.vaulted) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                if (shot.vaulted) R.string.vault_take_out else R.string.vault_put, null,
            ) { onDismiss(); onVault() }
            if (vaultReady) {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(stringResource(R.string.obsidian_note)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SolidButton(stringResource(R.string.send_to_obsidian), { onObsidian(note); onDismiss() }, Modifier.fillMaxWidth(), Icons.Outlined.NoteAdd)
                }
            } else {
                Text(
                    stringResource(R.string.obsidian_connect_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: Int, summary: String?, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(stringResource(title)) },
    supportingContent = summary?.let { { Text(it) } },
    leadingContent = { Icon(icon, null) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
)
