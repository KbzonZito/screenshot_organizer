package dev.martinvergara.capturas.ui.collections

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.ai.AiBatchWorker
import dev.martinvergara.capturas.ai.Function
import dev.martinvergara.capturas.ai.Group
import dev.martinvergara.capturas.ai.Request
import dev.martinvergara.capturas.ai.ShoeboxAi
import dev.martinvergara.capturas.ai.Status
import dev.martinvergara.capturas.index.Collection
import dev.martinvergara.capturas.index.ThumbQuery
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.ui.CollectionRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.ai.problemText
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.NameDialog
import dev.martinvergara.capturas.ui.components.ScreenTitle
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.ThumbGrid
import dev.martinvergara.capturas.ui.components.ThumbPages
import dev.martinvergara.capturas.ui.components.TitledSheet
import kotlinx.coroutines.launch

/** Everything put together by hand: a trip, a purchase, a project. */
@Composable
fun CollectionsScreen(navigator: Navigator) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by remember { Graph.db.collections().all() }.collectAsStateWithLifecycle(null)
    val ai by produceState<Status?>(null) { value = ShoeboxAi.status(context) }
    var creating by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<Group>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (all?.isEmpty() == true) {
                Box(Modifier.padding(20.dp)) { EmptyState(Icons.Outlined.CollectionsBookmark, stringResource(R.string.collections_none), stringResource(R.string.collections_none_body)) }
            } else {
                LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp)) {
                    item { ScreenTitle(stringResource(R.string.collections), null, Modifier.padding(bottom = 12.dp)) }
                    items(all.orEmpty(), key = { it.id }) { c ->
                        Column(Modifier.animateItem().clickable(role = Role.Button) { navigator.open(CollectionRoute(c.id)) }) {
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                                Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.small)) {
                                    if (c.cover != null) AsyncImage(screenshotUri(c.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                                    else Icon(Icons.Outlined.CollectionsBookmark, null, Modifier.align(Alignment.Center))
                                }
                                Column {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(pluralStringResource(R.plurals.screenshot_count, c.count, c.count), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
        message?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium) }
        BackBox(navigator::back) {
            SolidButton(stringResource(R.string.collection_new), { creating = true }, Modifier.weight(1f), Icons.Outlined.Add)
            if (ai?.has(Function.Collections) == true) {
                IconButton(enabled = !asking, onClick = {
                    asking = true
                    message = null
                    scope.launch {
                        // Titles and dates are enough: the text stays here
                        val shots = Graph.db.screenshots().titled(AiBatchWorker.blocked(), 200)
                        val reply = ShoeboxAi.run(context, Request(Function.Collections.name, ShoeboxAi.language(context), shots.map { ShoeboxAi.item(it).copy(text = it.title) }))
                        val sent = shots.mapTo(HashSet()) { it.id }
                        val found = reply.groups.map { g -> g.copy(ids = g.ids.filter { it in sent }.distinct()) }.filter { it.ids.size >= 2 && it.name.isNotBlank() }
                        if (reply.problem != null) message = problemText(context, reply.problem) else if (found.isEmpty()) message = resources.getString(R.string.collections_ai_none) else groups = found
                        asking = false
                    }
                }) {
                    if (asking) CircularProgressIndicator(Modifier.size(24.dp)) else Icon(Icons.Outlined.AutoAwesome, stringResource(R.string.collections_ai))
                }
            }
        }
    }
    if (creating) {
        NameDialog(R.string.collection_new, onSave = { name ->
            creating = false
            scope.launch { navigator.open(CollectionRoute(Graph.db.collections().insert(Collection(name = name)))) }
        }, onDismiss = { creating = false })
    }
    groups?.let { found -> ProposedSheet(found) { groups = null } }
}

/** What the AI would put together. Nothing is created until the user says so. */
@Composable
private fun ProposedSheet(groups: List<Group>, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(groups.indices.toSet()) }
    TitledSheet(stringResource(R.string.collections_ai), onDismiss) {
        groups.forEachIndexed { i, g ->
            val on = i in chosen
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Checkbox) { chosen = if (on) chosen - i else chosen + i },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(on, null)
                Column(Modifier.weight(1f)) {
                    Text(g.name, style = MaterialTheme.typography.titleMedium)
                    Text(pluralStringResource(R.plurals.screenshot_count, g.ids.size, g.ids.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                g.ids.take(3).forEach { AsyncImage(screenshotUri(it), null, Modifier.size(40.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop) }
            }
        }
        SolidButton(stringResource(R.string.collections_ai_create), {
            scope.launch {
                chosen.forEach { i -> Graph.db.collections().add(Graph.db.collections().insert(Collection(name = groups[i].name.take(60))), groups[i].ids) }
                onDismiss()
            }
        }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty())
    }
}

class CollectionViewModel(id: Long) : ViewModel() {
    val pages = ThumbPages(ThumbQuery.collection(id), viewModelScope)
}

@Composable
fun CollectionScreen(id: Long, navigator: Navigator, vm: CollectionViewModel = viewModel(key = "collection-$id") { CollectionViewModel(id) }) {
    val items = vm.pages.items.collectAsLazyPagingItems()
    val count by vm.pages.count.collectAsStateWithLifecycle()
    val collection by remember { Graph.db.collections().observe(id) }.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        ThumbGrid(
            items = items,
            selected = selected,
            onOpen = { vm.pages.open(navigator, it.id, "collection:$id") },
            onSelect = { selected = it },
            modifier = Modifier.weight(1f),
            header = {
                ScreenTitle(
                    collection?.name.orEmpty(),
                    count?.let { if (it == 0) stringResource(R.string.collection_empty) else pluralStringResource(R.plurals.screenshot_count, it, it) },
                    Modifier.statusBarsPadding().padding(top = 20.dp),
                )
            },
        )
        AnimatedContent(selected.isNotEmpty(), label = "bottom") { selecting ->
            if (selecting) SelectionBar(selected, onClear = { selected = emptySet() }, navigator = navigator, collection = id)
            else BackBox(navigator::back) {
                IconButton(onClick = { renaming = true }) { Icon(Icons.Outlined.Edit, stringResource(R.string.collection_rename)) }
                IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, stringResource(R.string.collection_delete)) }
            }
        }
    }
    if (renaming) NameDialog(R.string.collection_rename, collection?.name.orEmpty(), onSave = { renaming = false; scope.launch { Graph.db.collections().rename(id, it) } }, onDismiss = { renaming = false })
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_category_title, collection?.name.orEmpty())) },
        text = { Text(stringResource(R.string.collection_delete_body)) },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                scope.launch { Graph.db.collections().delete(id); navigator.back() }
            }) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
    )
}
