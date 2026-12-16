package dev.martinvergara.capturas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import kotlinx.coroutines.launch

/**
 * Bottom bar while screenshots are selected: what can be done to all of them at once.
 * It replaces the search bar, in the same place, so the thumb doesn't travel.
 */
@Composable
fun SelectionBar(selected: Set<Long>, onClear: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick = rememberTick()
    var picking by remember { mutableStateOf(false) }
    val trash = rememberTrash { ok -> if (ok) onClear() }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, stringResource(R.string.action_clear_selection)) }
                Text(
                    pluralStringResource(R.plurals.selected_count, selected.size, selected.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                BarAction(Icons.AutoMirrored.Outlined.Label, R.string.action_category) { picking = true }
                BarAction(Icons.Outlined.HourglassBottom, R.string.action_temporary) {
                    tick()
                    scope.launch { KeepActions.makeTemporary(selected) }
                    onClear()
                }
                BarAction(Icons.Outlined.PushPin, R.string.action_keep) {
                    tick()
                    scope.launch { KeepActions.keep(selected) }
                    onClear()
                }
                BarAction(Icons.Outlined.Share, R.string.action_share) { shareScreenshots(context, selected) }
                BarAction(Icons.Outlined.Delete, R.string.action_trash) { trash(selected) }
            }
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
}

@Composable
fun BarAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = null) }
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 4.dp))
    }
}
