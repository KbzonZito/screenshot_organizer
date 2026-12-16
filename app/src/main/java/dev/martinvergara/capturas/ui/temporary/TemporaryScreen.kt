package dev.martinvergara.capturas.ui.temporary

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.DuplicateGroup
import dev.martinvergara.capturas.index.Thumb
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.DuplicatesRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.rememberTrash
import dev.martinvergara.capturas.ui.duplicates.findDuplicates
import java.util.concurrent.TimeUnit

/** Cleanup: temporary screenshots by expiry date, expired ones to the trash, and duplicates. */
@Composable
fun TemporaryScreen(navigator: Navigator) {
    val context = LocalContext.current
    val thumbs by Graph.db.screenshots().temporary().collectAsStateWithLifecycle(null)
    val settings = LocalAppSettings.current
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var duplicates by androidx.compose.runtime.remember { mutableStateOf<List<DuplicateGroup>?>(null) }
    LaunchedEffect(Unit) { duplicates = findDuplicates() }
    val trash = rememberTrash()
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    val list = thumbs ?: return
    val now = System.currentTimeMillis()
    val expired = list.filter { (it.expiresAt ?: Long.MAX_VALUE) <= now }

    Column(Modifier.fillMaxSize()) {
        val header: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp, start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.temporary_title), style = MaterialTheme.typography.headlineMedium)
                if (expired.isNotEmpty()) {
                    Card(
                        title = pluralStringResource(R.plurals.expired_count, expired.size, expired.size),
                        body = stringResource(R.string.expired_body),
                        action = stringResource(R.string.move_to_trash),
                        onClick = { trash(expired.map(Thumb::id)) },
                    )
                }
                duplicates?.takeIf { it.isNotEmpty() }?.let { groups ->
                    Card(
                        title = pluralStringResource(R.plurals.duplicate_groups, groups.size, groups.size),
                        body = stringResource(R.string.duplicates_free, Formatter.formatShortFileSize(context, groups.sumOf { it.bytes })),
                        action = stringResource(R.string.review),
                        onClick = { navigator.open(DuplicatesRoute) },
                    )
                }
                if (list.isNotEmpty()) {
                    Text(
                        stringResource(R.string.temporary_list_hint, settings.temporaryDays),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (list.isEmpty()) {
            TabPage(stringResource(R.string.temporary_title), Modifier.weight(1f)) {
                duplicates?.takeIf { it.isNotEmpty() }?.let { groups ->
                    Card(
                        title = pluralStringResource(R.plurals.duplicate_groups, groups.size, groups.size),
                        body = stringResource(R.string.duplicates_free, Formatter.formatShortFileSize(context, groups.sumOf { it.bytes })),
                        action = stringResource(R.string.review),
                        onClick = { navigator.open(DuplicatesRoute) },
                    )
                }
                EmptyState(
                    icon = if (duplicates.isNullOrEmpty()) Icons.Outlined.HourglassEmpty else Icons.Outlined.FilterNone,
                    title = stringResource(R.string.temporary_empty_title),
                    body = stringResource(R.string.temporary_empty_body),
                )
            }
        } else {
            ThumbGrid(
                thumbs = list,
                columns = settings.gridColumns,
                selected = selected,
                groupByDay = false,
                onOpen = { t -> navigator.openScreenshot(t.id, "temporary", list.map(Thumb::id)) },
                onToggle = { t -> selected = if (t.id in selected) selected - t.id else selected + t.id },
                modifier = Modifier.weight(1f),
                header = header,
                caption = { t -> expiryLabel(t.expiresAt) },
            )
        }
        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) SelectionBar(selected, onClear = { selected = emptySet() })
        }
    }
}

@Composable
private fun expiryLabel(expiresAt: Long?): String {
    val left = (expiresAt ?: return "") - System.currentTimeMillis()
    if (left <= 0) return stringResource(R.string.expired)
    val days = TimeUnit.MILLISECONDS.toDays(left).toInt()
    return if (days == 0) stringResource(R.string.expires_today) else pluralStringResource(R.plurals.expires_in_days, days, days)
}

@Composable
private fun Card(title: String, body: String, action: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onClick) {
                    Text(action)
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
