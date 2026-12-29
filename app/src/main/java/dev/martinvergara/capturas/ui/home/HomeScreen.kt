package dev.martinvergara.capturas.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {
    private val dao = Graph.db.screenshots()
    val pages = ThumbPages(ThumbQuery.ALL, viewModelScope)
    val totals: StateFlow<Totals?> = dao.totals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Today's, not looked at yet. */
    val fresh: StateFlow<Int> = dao.toReviewCount(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun setColumns(columns: Int) {
        viewModelScope.launch { Graph.settings.update { it.copy(style = it.style.copy(columns = columns)) } }
    }
}

@Composable
fun HomeScreen(navigator: Navigator, selected: Set<Long>, onSelect: (Set<Long>) -> Unit, vm: HomeViewModel = viewModel()) {
    val items = vm.pages.items.collectAsLazyPagingItems()
    val totals by vm.totals.collectAsStateWithLifecycle()
    val fresh by vm.fresh.collectAsStateWithLifecycle()
    val t = totals ?: return
    if (t.count == 0) {
        TabPage(stringResource(R.string.home_title)) {
            EmptyState(
                icon = Icons.Outlined.Screenshot,
                title = stringResource(R.string.home_empty_title),
                body = stringResource(R.string.home_empty_body),
            )
        }
    } else {
        ThumbGrid(
            items = items,
            selected = selected,
            onOpen = { shot -> vm.pages.open(navigator, shot.id, "home") },
            onSelect = onSelect,
            onColumnsChange = vm::setColumns,
            modifier = Modifier.fillMaxSize(),
            header = { Reading(t) },
            titled = true,
            titleNote = if (fresh > 0) pluralStringResource(R.plurals.new_count, fresh, fresh) else null,
        )
    }
}

/** How the first read is going; nothing once everything is read. */
@Composable
private fun Reading(totals: Totals) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        if (totals.pending > 0) {
            Spacer(Modifier.height(16.dp))
            Text(pluralStringResource(R.plurals.reading_progress, totals.pending, totals.pending), style = MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(
                progress = { 1f - totals.pending.toFloat() / totals.count },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}
