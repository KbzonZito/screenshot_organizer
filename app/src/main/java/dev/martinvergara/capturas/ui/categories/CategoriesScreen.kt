package dev.martinvergara.capturas.ui.categories

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.SearchQuery
import dev.martinvergara.capturas.model.CategoryInfo
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.model.allCategories
import dev.martinvergara.capturas.ui.CategoryRoute
import dev.martinvergara.capturas.ui.CollectionsRoute
import dev.martinvergara.capturas.ui.ExpensesRoute
import dev.martinvergara.capturas.ui.LinksRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.RulesRoute
import dev.martinvergara.capturas.ui.SearchRoute
import dev.martinvergara.capturas.ui.VaultRoute
import dev.martinvergara.capturas.ui.components.CategoryEditor
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.ThumbCell
import kotlinx.coroutines.launch

/** Categories as the dividers of the box: one behind the other, and the last one opened stands out. */
@Composable
fun CategoriesScreen(navigator: Navigator) {
    val custom by remember { Graph.db.categories().custom() }.collectAsStateWithLifecycle(emptyList())
    val counts by remember { Graph.db.screenshots().categoryCounts() }.collectAsStateWithLifecycle(null)
    val byKey = counts.orEmpty().associate { it.category to it.count }
    val saved by remember { Graph.db.searches().all() }.collectAsStateWithLifecycle(emptyList())
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val categories = allCategories(custom)
    // Until one is opened, the fullest
    var lastOpened by rememberSaveable { mutableStateOf<String?>(null) }
    val open = lastOpened?.takeIf { key -> categories.any { it.key == key } } ?: counts?.maxByOrNull { it.count }?.category

    TabPage(stringResource(R.string.categories_title)) {
        Column(Modifier.fillMaxWidth()) {
            categories.forEachIndexed { i, category ->
                Folder(
                    category = category,
                    count = byKey[category.key] ?: 0,
                    open = category.key == open,
                    position = i % 3,
                    onClick = {
                        lastOpened = category.key
                        navigator.open(CategoryRoute(category.key))
                    },
                )
            }
            // Saved searches go behind, as one more divider each
            saved.forEachIndexed { i, search ->
                val query = remember(search.filter) { SearchFilter.decode(search.filter)?.let { SearchQuery.build(it) } } ?: return@forEachIndexed
                val count by remember(query) { Graph.db.screenshots().countOf(query.count()) }.collectAsStateWithLifecycle(0)
                Folder(
                    category = CategoryInfo("search:${search.id}", search.name, Icons.Outlined.Bookmark, null),
                    count = count,
                    open = false,
                    position = (categories.size + i) % 3,
                    onClick = { navigator.open(SearchRoute(saved = search.id)) },
                )
            }
            // The last folder's lower edge
            Spacer(Modifier.height(OVERLAP))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Shelf(Icons.Outlined.CollectionsBookmark, R.string.collections, Modifier.weight(1f)) { navigator.open(CollectionsRoute) }
            Shelf(Icons.Outlined.ReceiptLong, R.string.expenses, Modifier.weight(1f)) { navigator.open(ExpensesRoute) }
            Shelf(Icons.Outlined.Link, R.string.links, Modifier.weight(1f)) { navigator.open(LinksRoute) }
            Shelf(Icons.Outlined.Lock, R.string.vault, Modifier.weight(1f)) { navigator.open(VaultRoute) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(stringResource(R.string.rules), { navigator.open(RulesRoute) }, Modifier.weight(1f), Icons.AutoMirrored.Outlined.Rule)
            LineButton(stringResource(R.string.new_category), { creating = true }, Modifier.weight(1f), Icons.Outlined.Add)
        }
    }
    if (creating) {
        CategoryEditor(
            initial = null,
            onSave = { name, icon ->
                creating = false
                scope.launch {
                    val id = Graph.db.categories().insert(CustomCategory(name = name, icon = icon.name))
                    lastOpened = CategoryKey.custom(id)
                    navigator.open(CategoryRoute(CategoryKey.custom(id)))
                }
            },
            onDismiss = { creating = false },
        )
    }
}

/** Lists that cut across categories. */
@Composable
private fun Shelf(icon: ImageVector, label: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null)
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How far a folder goes on behind the next one. */
private val OVERLAP = 28.dp

@Composable
private fun Folder(category: CategoryInfo, count: Int, open: Boolean, position: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val move = tween<androidx.compose.ui.unit.Dp>(320, easing = FastOutSlowInEasing)
    val tab by animateDpAsState(if (open) 22.dp else 14.dp, move, label = "tab")
    val fill by animateColorAsState(if (open) colors.primaryContainer else colors.surface, tween(320), label = "fill")
    val ink = colors.onSurface
    val content = if (open) colors.onPrimaryContainer else ink
    val peek by remember(category.key, open) {
        if (open) Graph.db.screenshots().latestOf(category.key, 3) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())

    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val line = 1.5.dp.toPx()
                val top = tab.toPx()
                val slant = 10.dp.toPx()
                val width = 92.dp.toPx().coerceAtMost(size.width / 3.4f)
                val left = line / 2 + 16.dp.toPx() + (size.width - 32.dp.toPx() - width - 2 * slant) / 2 * position
                val right = size.width - line / 2
                val bottom = size.height + OVERLAP.toPx() - line
                val outline = Path().apply {
                    moveTo(line / 2, bottom)
                    lineTo(line / 2, top)
                    lineTo(left, top)
                    lineTo(left + slant, line)
                    lineTo(left + slant + width, line)
                    lineTo(left + 2 * slant + width, top)
                    lineTo(right, top)
                    lineTo(right, bottom)
                    close()
                }
                drawPath(outline, fill)
                drawPath(outline, ink, style = Stroke(line, join = StrokeJoin.Round))
            }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        val total = pluralStringResource(R.plurals.screenshot_count, count, count)
        Row(
            Modifier.fillMaxWidth().padding(top = tab).heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(category.icon, contentDescription = null, Modifier.size(20.dp), tint = content)
            Text(
                category.name,
                style = MaterialTheme.typography.titleMedium,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                count.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = content,
                modifier = Modifier.clearAndSetSemantics { contentDescription = total },
            )
        }
        if (open && peek.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                peek.forEach { ThumbCell(it, selected = false, selecting = false, modifier = Modifier.weight(1f)) }
                repeat(3 - peek.size) { Box(Modifier.weight(1f).aspectRatio(1f).clipToBounds()) }
            }
        }
    }
}
