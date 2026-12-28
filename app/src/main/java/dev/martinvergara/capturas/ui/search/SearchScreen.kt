package dev.martinvergara.capturas.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.SearchQuery
import dev.martinvergara.capturas.model.allCategories
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.AppIcon
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel : ViewModel() {
    private val dao = Graph.db.screenshots()
    val filter = MutableStateFlow(SearchFilter())
    val pages = ThumbPages(
        filter.debounce(180).map { if (it.isEmpty) null else SearchQuery.build(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null),
        viewModelScope,
    )
    val apps = dao.apps().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val custom = Graph.db.categories().custom().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/**
 * Search: results fill the screen, filters and the text field sit at the bottom right above
 * the keyboard, where the thumb is.
 */
@Composable
fun SearchScreen(initialApp: String?, navigator: Navigator, vm: SearchViewModel = viewModel()) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val items = vm.pages.items.collectAsLazyPagingItems()
    val count by vm.pages.count.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    val settings = LocalAppSettings.current
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    LaunchedEffect(Unit) {
        if (initialApp != null && vm.filter.value.app == null) vm.filter.value = vm.filter.value.copy(app = initialApp)
        else if (initialApp == null) focus.requestFocus()
    }
    fun update(f: (SearchFilter) -> SearchFilter) {
        vm.filter.value = f(vm.filter.value)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val found = count
            when {
                found == null -> EmptyHint(stringResource(R.string.search_start))
                found == 0 -> EmptyState(Icons.Outlined.SearchOff, stringResource(R.string.search_nothing), stringResource(R.string.search_nothing_body))
                else -> ThumbGrid(
                    items = items,
                    columns = settings.gridColumns,
                    selected = selected,
                    onOpen = { t -> keyboard?.hide(); vm.pages.open(navigator, t.id, "search:${filter.text}") },
                    onToggle = { t -> selected = if (t.id in selected) selected - t.id else selected + t.id },
                    modifier = Modifier.statusBarsPadding(),
                    header = {
                        Text(
                            pluralStringResource(R.plurals.results, found, found),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(4.dp),
                        )
                    },
                )
            }
        }

        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) {
                SelectionBar(selected, onClear = { selected = emptySet() })
            } else {
                Column(Modifier.navigationBarsPadding()) {
                    // Filters, scrolling sideways
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (filter.text.isNotBlank()) {
                            Toggle(filter.bestFirst, R.string.search_best_first, Icons.AutoMirrored.Outlined.Sort) { update { it.copy(bestFirst = !it.bestFirst) } }
                        }
                        Toggle(filter.keep == Keep.TEMPORARY, R.string.filter_temporary, Icons.Outlined.HourglassBottom) {
                            update { it.copy(keep = if (it.keep == Keep.TEMPORARY) null else Keep.TEMPORARY) }
                        }
                        Toggle(filter.keep == Keep.KEPT, R.string.filter_kept, Icons.Outlined.PushPin) {
                            update { it.copy(keep = if (it.keep == Keep.KEPT) null else Keep.KEPT) }
                        }
                        Toggle(filter.hasLink, R.string.filter_link, Icons.Outlined.Link) { update { it.copy(hasLink = !it.hasLink) } }
                        Toggle(filter.hasDate, R.string.filter_date, Icons.Outlined.Event) { update { it.copy(hasDate = !it.hasDate) } }
                        Toggle(filter.hasPlace, R.string.filter_place, Icons.Outlined.Place) { update { it.copy(hasPlace = !it.hasPlace) } }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        allCategories(custom).forEach { c ->
                            FilterChip(
                                selected = filter.category == c.key,
                                onClick = { update { it.copy(category = if (it.category == c.key) null else c.key) } },
                                label = { Text(c.name) },
                                leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        apps.take(12).forEach { a ->
                            FilterChip(
                                selected = filter.app == a.sourceApp,
                                onClick = { update { it.copy(app = if (it.app == a.sourceApp) null else a.sourceApp) } },
                                label = { Text("${a.sourceApp} · ${a.count}") },
                                leadingIcon = a.sourcePackage?.let { pkg -> { AppIcon(pkg, Modifier.size(18.dp)) } },
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = navigator::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                            TextField(
                                value = filter.text,
                                onValueChange = { t -> update { it.copy(text = t) } },
                                placeholder = { Text(stringResource(R.string.search_hint)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.weight(1f).focusRequester(focus),
                            )
                            if (!filter.isEmpty) {
                                IconButton(onClick = { vm.filter.value = SearchFilter() }) {
                                    Icon(Icons.Outlined.Close, stringResource(R.string.clear))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Toggle(on: Boolean, label: Int, icon: ImageVector, onClick: () -> Unit) {
    FilterChip(
        selected = on,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
    )
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.BottomCenter) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
