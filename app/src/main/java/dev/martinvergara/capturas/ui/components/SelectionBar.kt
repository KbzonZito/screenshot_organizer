package dev.martinvergara.capturas.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import dev.martinvergara.capturas.ui.vault.VaultConfirm
import kotlinx.coroutines.launch

/**
 * The box while screenshots are selected: what can be done to all of them at once. It takes the
 * place of the search, so the thumb doesn't travel.
 */
@Composable
fun SelectionBar(selected: Set<Long>, onClear: () -> Unit, inVault: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick = rememberTick()
    var picking by remember { mutableStateOf(false) }
    var locking by remember { mutableStateOf(false) }
    val trash = rememberTrash { ok -> if (ok) onClear() }

    BoxBar {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, stringResource(R.string.action_clear_selection)) }
            Text(
                pluralStringResource(R.plurals.selected_count, selected.size, selected.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 8.dp)) {
            if (inVault) {
                BoxAction(Icons.Outlined.LockOpen, R.string.vault_take_out) {
                    tick()
                    scope.launch { KeepActions.takeOutOfVault(selected) }
                    onClear()
                }
            } else {
                BoxAction(Icons.AutoMirrored.Outlined.Label, R.string.action_category) { picking = true }
                BoxAction(Icons.Outlined.HourglassBottom, R.string.action_temporary) {
                    tick()
                    scope.launch { KeepActions.makeTemporary(selected) }
                    onClear()
                }
                BoxAction(Icons.Outlined.PushPin, R.string.action_keep) {
                    tick()
                    scope.launch { KeepActions.keep(selected) }
                    onClear()
                }
                BoxAction(Icons.Outlined.Lock, R.string.vault) { locking = true }
            }
            BoxAction(Icons.Outlined.Share, R.string.action_share) { shareScreenshots(context, selected) }
            BoxAction(Icons.Outlined.Delete, R.string.action_trash) { trash(selected) }
        }
    }
    if (picking) {
        CategoryPicker(
            current = null,
            onPick = { key ->
                picking = false
                scope.launch { KeepActions.setCategory(selected, key) }
                onClear()
            },
            onDismiss = { picking = false },
        )
    }
    if (locking) VaultConfirm(selected, onDone = { locking = false; onClear() }, onDismiss = { locking = false })
}

/** An icon over its name, sharing the width of the row with the others. */
@Composable
fun RowScope.BoxAction(icon: ImageVector, label: Int, active: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Surface(
            shape = MaterialTheme.shapes.small,
            color = if (active) colors.primary else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (active) colors.onPrimary else colors.onSurface,
        ) { Icon(icon, contentDescription = null, Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
