package dev.martinvergara.capturas.ui.duplicates

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.DuplicateGroup
import dev.martinvergara.capturas.analysis.Duplicates
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Thumb
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.ThumbCell
import dev.martinvergara.capturas.ui.components.rememberTrash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun findDuplicates(): List<DuplicateGroup> = withContext(Dispatchers.Default) {
    Duplicates.group(Graph.db.screenshots().hashes())
}

@Composable
fun DuplicatesScreen(navigator: Navigator) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf<List<DuplicateGroup>?>(null) }
    var refresh by remember { mutableStateOf(0) }
    // Everything but the suggested one starts marked for the trash
    var marked by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(refresh) {
        val found = findDuplicates()
        groups = found
        marked = found.flatMap { g -> g.others.map { it.id } }.toSet()
    }
    val trash = rememberTrash { ok -> if (ok) refresh++ }
    val bytes = groups.orEmpty().flatMap { it.others + it.keep }.filter { it.id in marked }.sumOf { it.size }

    Column(Modifier.fillMaxSize()) {
        val list = groups
        Box(Modifier.weight(1f)) {
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomCenter) {
                    EmptyState(Icons.Outlined.FilterNone, stringResource(R.string.duplicates_none), stringResource(R.string.duplicates_none_body))
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize().statusBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    item {
                        Text(stringResource(R.string.duplicates_title), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            stringResource(R.string.duplicates_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(list, key = { it.keep.id }) { group ->
                        GroupRow(
                            group = group,
                            marked = marked,
                            onToggle = { id -> marked = if (id in marked) marked - id else marked + id },
                            onOpen = { id -> navigator.openScreenshot(id, "dup-${group.keep.id}", (listOf(group.keep) + group.others).map { it.id }) },
                        )
                    }
                }
            }
        }
        HandRow(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(onClick = navigator::back, modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
            Button(
                onClick = { trash(marked) },
                enabled = marked.isNotEmpty(),
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Outlined.Delete, null)
                Text(
                    pluralStringResource(R.plurals.trash_n, marked.size, marked.size, Formatter.formatShortFileSize(context, bytes)),
                    Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupRow(group: DuplicateGroup, marked: Set<Long>, onToggle: (Long) -> Unit, onOpen: (Long) -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.animateContentSize()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (group.exact) R.string.duplicates_exact else R.string.duplicates_near) +
                    (group.keep.sourceApp?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(group.keep) + group.others, key = { it.id }) { row ->
                    val thumb = Thumb(row.id, row.dateTaken, row.width, row.height, row.sourceApp, null, null, Keep.NONE, null, Analysis.DONE)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ThumbCell(
                            thumb = thumb,
                            selected = row.id in marked,
                            selecting = true,
                            modifier = Modifier.width(96.dp).clickable { onToggle(row.id) },
                        )
                        Text(
                            stringResource(if (row.id in marked) R.string.duplicates_goes else R.string.duplicates_stays),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (row.id in marked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpen(row.id) }.padding(4.dp),
                        )
                    }
                }
            }
        }
    }
}
