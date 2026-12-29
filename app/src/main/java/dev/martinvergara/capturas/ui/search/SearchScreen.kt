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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.ai.Function
import dev.martinvergara.capturas.ai.ShoeboxAi
import dev.martinvergara.capturas.ai.Status
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.fold
import dev.martinvergara.capturas.index.DateRange
import dev.martinvergara.capturas.index.DateWords
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.SavedSearch
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.SearchQuery
import dev.martinvergara.capturas.model.allCategories
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.AskRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.AppIcon
import dev.martinvergara.capturas.ui.components.BoxBar
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.components.NameDialog
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
fun SearchScreen(initialApp: String?, savedId: Long?, navigator: Navigator, onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit, vm: SearchViewModel = viewModel()) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val items = vm.pages.items.collectAsLazyPagingItems()
    val count by vm.pages.count.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recent = LocalAppSettings.current.recentSearches
    val saved by remember { Graph.db.searches().all() }.collectAsStateWithLifecycle(emptyList())
    val asSaved = remember(saved, filter) { saved.firstOrNull { SearchFilter.decode(it.filter) == filter } }
    var naming by remember { mutableStateOf(false) }
    var ai by remember { mutableStateOf<Status?>(null) }
    fun remember() {
        val text = filter.text.trim()
        if (text.length >= 2) onUpdateSettings { s -> s.copy(recentSearches = (listOf(text) + s.recentSearches.filter { !it.equals(text, ignoreCase = true) }).take(8)) }
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    LaunchedEffect(Unit) {
        ai = ShoeboxAi.status(context)
    }
    LaunchedEffect(Unit) {
        if (savedId != null) {
            if (vm.filter.value.isEmpty) Graph.db.searches().all().first().firstOrNull { it.id == savedId }?.let { SearchFilter.decode(it.filter) }?.let { vm.filter.value = it }
        } else if (initialApp != null && vm.filter.value.app == null) vm.filter.value = vm.filter.value.copy(app = initialApp)
        else if (initialApp == null) focus.requestFocus()
    }
    val dates = remember(filter.text, filter.dateWords) { if (filter.dateWords) DateWords.find(filter.text, LocalDate.now()) else null }
    fun update(f: (SearchFilter) -> SearchFilter) {
        vm.filter.value = f(vm.filter.value)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val found = count
            when {
                found == null -> Start(
                    recent, saved,
                    onRecent = { t -> update { it.copy(text = t, dateWords = true) } },
                    onSaved = { s -> SearchFilter.decode(s.filter)?.let { vm.filter.value = it } },
                    onClear = { onUpdateSettings { it.copy(recentSearches = emptyList()) } },
                )
                found == 0 -> EmptyState(Icons.Outlined.SearchOff, stringResource(R.string.search_nothing), stringResource(R.string.search_nothing_body))
                else -> ThumbGrid(
                    items = items,
                    selected = selected,
                    onOpen = { t -> keyboard?.hide(); remember(); vm.pages.open(navigator, t.id, "search:${dates?.rest ?: filter.text}") },
                    onSelect = { selected = it },
                    modifier = Modifier.statusBarsPadding(),
                    header = {
                        Text(
                            pluralStringResource(R.plurals.results, found, found),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    },
                )
            }
        }

        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) {
                SelectionBar(selected, onClear = { selected = emptySet() }, navigator = navigator)
            } else {
                Column {
                    Suggestions(filter, allCategories(custom).map { it.key to it.name }, apps.map { it.sourceApp }, ::update)
                    // Filters, scrolling sideways
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DateChips(filter, dates, ::update)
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
                        listOf(
                            Triple(FoundType.Coupon, R.string.filter_coupon, Icons.Outlined.LocalOffer),
                            Triple(FoundType.Tracking, R.string.filter_tracking, Icons.Outlined.LocalShipping),
                        ).forEach { (type, label, icon) ->
                            Toggle(filter.found == type.name, label, icon) { update { it.copy(found = if (it.found == type.name) null else type.name) } }
                        }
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
                    BoxBar {
                        HandRow(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = navigator::back, modifier = Modifier.size(56.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                            }
                            TextField(
                                value = filter.text,
                                onValueChange = { t -> update { it.copy(text = t, dateWords = true) } },
                                placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                textStyle = MaterialTheme.typography.titleMedium,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); remember() }),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                ),
                                modifier = Modifier.weight(1f).focusRequester(focus),
                            )
                            if (ai?.has(Function.Ask) == true) {
                                IconButton(onClick = { keyboard?.hide(); navigator.open(AskRoute(filter.text)) }) { Icon(Icons.Outlined.AutoAwesome, stringResource(R.string.ask_title)) }
                            }
                            if (!filter.isEmpty) {
                                IconButton(onClick = { if (asSaved != null) scope.launch { Graph.db.searches().delete(asSaved.id) } else naming = true }) {
                                    Icon(
                                        if (asSaved != null) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
                                        stringResource(if (asSaved != null) R.string.search_unsave else R.string.search_save),
                                    )
                                }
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
    if (naming) NameDialog(R.string.search_save, filter.text.trim(), onSave = { name ->
        naming = false
        scope.launch { Graph.db.searches().insert(SavedSearch(name = name, filter = filter.encode())) }
    }, onDismiss = { naming = false })
}

/** Before typing: what was looked for lately and what was kept to look for again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Start(recent: List<String>, saved: List<SavedSearch>, onRecent: (String) -> Unit, onSaved: (SavedSearch) -> Unit, onClear: () -> Unit) {
    if (recent.isEmpty() && saved.isEmpty()) return EmptyHint(stringResource(R.string.search_start))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = true).statusBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        if (saved.isNotEmpty()) {
            Text(stringResource(R.string.searches_saved), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                saved.forEach { s -> AssistChip({ onSaved(s) }, { Text(s.name) }, leadingIcon = { Icon(Icons.Filled.Bookmark, null, Modifier.size(18.dp)) }) }
            }
        }
        if (recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.searches_recent), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { t -> AssistChip({ onRecent(t) }, { Text(t) }, leadingIcon = { Icon(Icons.Outlined.History, null, Modifier.size(18.dp)) }) }
            }
        }
    }
}

/** Apps and categories called like the last word typed: a tap turns the word into its filter. */
@Composable
private fun Suggestions(filter: SearchFilter, categories: List<Pair<String, String>>, apps: List<String>, update: ((SearchFilter) -> SearchFilter) -> Unit) {
    val word = filter.text.substringAfterLast(' ')
    val typed = fold(word)
    if (typed.length < 2) return
    fun like(name: String) = fold(name).split(' ').any { it.startsWith(typed) }
    val inCategories = categories.filter { like(it.second) && it.first != filter.category }.take(3)
    val inApps = apps.filter { like(it) && it != filter.app }.take(3)
    if (inCategories.isEmpty() && inApps.isEmpty()) return
    fun rest() = filter.text.removeSuffix(word).trim()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        inCategories.forEach { (key, name) -> SuggestionChip({ update { it.copy(text = rest(), category = key) } }, { Text(stringResource(R.string.suggest_category, name)) }) }
        inApps.forEach { app -> SuggestionChip({ update { it.copy(text = rest(), app = app) } }, { Text(stringResource(R.string.suggest_app, app)) }) }
    }
}

/** The dates understood from the words, or the ones picked here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChips(filter: SearchFilter, dates: DateRange?, update: ((SearchFilter) -> SearchFilter) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val picked = if (filter.from == null || filter.until == null) null else {
        Instant.ofEpochMilli(filter.from).atZone(zone).toLocalDate() to Instant.ofEpochMilli(filter.until).atZone(zone).toLocalDate()
    }
    val shown = picked ?: dates?.let { it.from to it.until }
    val icon: @Composable () -> Unit = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp)) }
    FilterChip(
        selected = shown != null,
        // Taking the words' dates off searches for the words themselves
        onClick = { if (shown == null) picking = true else update { it.copy(from = null, until = null, dateWords = picked != null) } },
        label = { Text(shown?.let { (from, until) -> rangeLabel(from, until) } ?: stringResource(R.string.filter_dates)) },
        leadingIcon = icon,
        trailingIcon = if (shown == null) null else { { Icon(Icons.Outlined.Close, stringResource(R.string.clear), Modifier.size(18.dp)) } },
    )
    if (shown == null) {
        val today = LocalDate.now()
        listOf(
            R.string.today to (today to today),
            R.string.yesterday to (today.minusDays(1) to today.minusDays(1)),
            R.string.last_7_days to (today.minusDays(6) to today),
            R.string.this_month to (today.withDayOfMonth(1) to today),
        ).forEach { (label, range) ->
            FilterChip(selected = false, onClick = { update { it.between(range.first, range.second, zone) } }, label = { Text(stringResource(label)) })
        }
    }
    if (picking) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        picking = false
                        // The picker works in UTC days
                        fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val from = day(state.selectedStartDateMillis!!)
                        update { it.between(from, state.selectedEndDateMillis?.let(::day) ?: from, zone) }
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DateRangePicker(state, Modifier.weight(1f)) }
    }
}

private fun SearchFilter.between(from: LocalDate, until: LocalDate, zone: ZoneId) = copy(
    from = from.atStartOfDay(zone).toInstant().toEpochMilli(),
    until = until.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1,
)

private fun rangeLabel(from: LocalDate, until: LocalDate): String {
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    return if (from == until) from.format(format) else "${from.format(format)} – ${until.format(format)}"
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
