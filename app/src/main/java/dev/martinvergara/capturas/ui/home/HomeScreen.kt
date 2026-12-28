package dev.martinvergara.capturas.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import dev.martinvergara.capturas.index.Totals
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {
    private val dao = Graph.db.screenshots()
    val pages = ThumbPages(ThumbQuery.ALL, viewModelScope)
    val totals: StateFlow<Totals?> = dao.totals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setColumns(columns: Int) {
        viewModelScope.launch { Graph.settings.update { it.copy(gridColumns = columns) } }
    }
}

@Composable
fun HomeScreen(navigator: Navigator, onSearch: () -> Unit, vm: HomeViewModel = viewModel()) {
    val items = vm.pages.items.collectAsLazyPagingItems()
    val totals by vm.totals.collectAsStateWithLifecycle()
    val settings = LocalAppSettings.current
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        val count = totals?.count
        when {
            count == null -> Spacer(Modifier.weight(1f))
            count == 0 -> TabPage(stringResource(R.string.home_title), Modifier.weight(1f)) {
                EmptyState(
                    icon = Icons.Outlined.Screenshot,
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_body),
                )
            }
            else -> ThumbGrid(
                items = items,
                columns = settings.gridColumns,
                selected = selected,
                onOpen = { t -> vm.pages.open(navigator, t.id, "home") },
                onToggle = { t -> selected = if (t.id in selected) selected - t.id else selected + t.id },
                onColumnsChange = vm::setColumns,
                modifier = Modifier.weight(1f),
                header = { HomeHeader(totals) },
            )
        }
        AnimatedContent(
            targetState = selected.isNotEmpty(),
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
            },
            label = "bottom",
        ) { selecting ->
            if (selecting) {
                SelectionBar(selected = selected, onClear = { selected = emptySet() })
            } else {
                Column { SearchPill(onClick = onSearch) }
            }
        }
    }
}

@Composable
private fun HomeHeader(totals: Totals?) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 4.dp, top = 24.dp, bottom = 4.dp),
    ) {
        Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium)
        if (totals != null && totals.count > 0) {
            Text(
                pluralStringResource(R.plurals.screenshot_count, totals.count, totals.count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (totals.pending > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    pluralStringResource(R.plurals.reading_progress, totals.pending, totals.pending),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { 1f - totals.pending.toFloat() / totals.count },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Search lives at the bottom, right above the tabs, where the thumb already is. */
@Composable
private fun ColumnScope.SearchPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .height(56.dp)
            .align(Alignment.CenterHorizontally),
    ) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
