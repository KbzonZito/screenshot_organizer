package dev.martinvergara.capturas.ui.temporary

import android.text.format.Formatter
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.ThumbQuery
import dev.martinvergara.capturas.index.expiredNow
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.DuplicatesRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import dev.martinvergara.capturas.ui.components.rememberTrash
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class TemporaryViewModel : ViewModel() {
    val pages = ThumbPages(ThumbQuery.TEMPORARY, viewModelScope)
    val expired = Graph.db.screenshots().expiredNow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val duplicates = Graph.duplicates.groups().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

/** Cleanup: temporary screenshots by expiry date, expired ones to the trash, and duplicates. */
@Composable
fun TemporaryScreen(navigator: Navigator, selected: Set<Long>, onSelect: (Set<Long>) -> Unit, vm: TemporaryViewModel = viewModel()) {
    val context = LocalContext.current
    val items = vm.pages.items.collectAsLazyPagingItems()
    val total by vm.pages.count.collectAsStateWithLifecycle()
    val expired by vm.expired.collectAsStateWithLifecycle()
    val duplicates by vm.duplicates.collectAsStateWithLifecycle()
    val settings = LocalAppSettings.current
    val trash = rememberTrash()
    val count = total ?: return

    val notices: @Composable () -> Unit = {
        if (expired.isNotEmpty()) {
            Notice(
                title = pluralStringResource(R.plurals.expired_count, expired.size, expired.size),
                body = stringResource(R.string.expired_body),
                action = stringResource(R.string.move_to_trash),
                onClick = { trash(expired) },
            )
        }
        duplicates?.takeIf { it.isNotEmpty() }?.let { groups ->
            Notice(
                title = pluralStringResource(R.plurals.duplicate_groups, groups.size, groups.size),
                body = stringResource(R.string.duplicates_free, Formatter.formatShortFileSize(context, groups.sumOf { it.bytes })),
                action = stringResource(R.string.review),
                onClick = { navigator.open(DuplicatesRoute) },
            )
        }
    }
    if (count == 0) {
        TabPage(stringResource(R.string.temporary_title)) {
            EmptyState(
                icon = Icons.Outlined.HourglassEmpty,
                title = stringResource(R.string.temporary_empty_title),
                body = stringResource(R.string.temporary_empty_body),
            )
            notices()
        }
    } else {
        ThumbGrid(
            items = items,
            selected = selected,
            onOpen = { t -> vm.pages.open(navigator, t.id, "temporary") },
            onSelect = onSelect,
            modifier = Modifier.fillMaxSize(),
            header = {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.temporary_title), style = MaterialTheme.typography.headlineMedium)
                    notices()
                    Text(
                        pluralStringResource(R.plurals.temporary_list_hint, settings.temporaryDays, settings.temporaryDays),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

@Composable
private fun Notice(title: String, body: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.small).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium)
        SolidButton(action, onClick, Modifier.align(Alignment.End).padding(top = 4.dp))
    }
}
