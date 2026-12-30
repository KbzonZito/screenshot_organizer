package dev.martinvergara.capturas.ui.categories

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.CategoryPrefs
import dev.martinvergara.capturas.index.ThumbQuery
import dev.martinvergara.capturas.model.CategoryIcon
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.model.categoryInfo
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.CategoryEditor
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import kotlinx.coroutines.launch

private val TEMPORARY_OPTIONS = listOf(null, 1, 3, 7, 30)

class CategoryViewModel(key: String) : ViewModel() {
    val pages = ThumbPages(ThumbQuery.category(key), viewModelScope)
}

/** One category: its screenshots and its settings (temporary by default, rename, delete). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryScreen(key: String, navigator: Navigator, vm: CategoryViewModel = viewModel(key = key) { CategoryViewModel(key) }) {
    val items = vm.pages.items.collectAsLazyPagingItems()
    val count by vm.pages.count.collectAsStateWithLifecycle()
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())
    val prefs by Graph.db.categories().prefs().collectAsStateWithLifecycle(emptyList())
    val info = categoryInfo(key, custom)
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val customCategory = CategoryKey.customId(key)?.let { id -> custom.firstOrNull { it.id == id } }
    val temporaryDays = prefs.firstOrNull { it.category == key }?.temporaryDays
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        ThumbGrid(
            items = items,
            selected = selected,
            onOpen = { t -> vm.pages.open(navigator, t.id, "category:$key") },
            onSelect = { selected = it },
            modifier = Modifier.weight(1f),
            header = {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info?.name ?: "", style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    count?.let {
                        Text(
                            pluralStringResource(R.plurals.screenshot_count, it, it),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(stringResource(R.string.category_temporary), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TEMPORARY_OPTIONS.forEach { days ->
                            FilterChip(
                                selected = temporaryDays == days,
                                onClick = { scope.launch { Graph.db.categories().setPrefs(CategoryPrefs(key, days)) } },
                                label = {
                                    Text(
                                        if (days == null) stringResource(R.string.never)
                                        else pluralStringResource(R.plurals.days, days, days),
                                    )
                                },
                            )
                        }
                    }
                }
            },
        )
        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) {
                SelectionBar(selected, onClear = { selected = emptySet() }, navigator = navigator)
            } else {
                BackBox(navigator::back) {
                    if (customCategory != null) {
                        IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit_category)) }
                        IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete_category)) }
                    }
                }
            }
        }
    }

    if (editing && customCategory != null) {
        CategoryEditor(
            initial = customCategory,
            onSave = { name, icon: CategoryIcon ->
                editing = false
                scope.launch { Graph.db.categories().update(customCategory.copy(name = name, icon = icon.name)) }
            },
            onDismiss = { editing = false },
        )
    }
    if (deleting && customCategory != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_category_title, customCategory.name)) },
            text = { Text(stringResource(R.string.delete_category_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch {
                        val dao = Graph.db.categories()
                        dao.releaseScreenshots(key)
                        dao.deleteRulesFor(key)
                        dao.delete(customCategory)
                        dev.martinvergara.capturas.work.Jobs.syncNow(Graph.app)
                    }
                    navigator.back()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
