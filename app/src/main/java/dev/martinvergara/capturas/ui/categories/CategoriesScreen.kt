package dev.martinvergara.capturas.ui.categories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.model.CategoryInfo
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.model.allCategories
import dev.martinvergara.capturas.ui.CategoryRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.RulesRoute
import dev.martinvergara.capturas.ui.components.CategoryEditor
import dev.martinvergara.capturas.ui.components.TabPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val COLUMNS = 3

@Composable
fun CategoriesScreen(navigator: Navigator) {
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())
    val counts by Graph.db.screenshots().categoryCounts().collectAsStateWithLifecycle(emptyList())
    val byKey = counts.associate { it.category to it.count }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val categories = allCategories(custom)

    TabPage(stringResource(R.string.categories_title)) {
        Text(
            stringResource(R.string.categories_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        categories.chunked(COLUMNS).forEachIndexed { row, items ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { col, category ->
                    CategoryTile(
                        category = category,
                        count = byKey[category.key] ?: 0,
                        index = row * COLUMNS + col,
                        onClick = { navigator.open(CategoryRoute(category.key)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(COLUMNS - items.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { navigator.open(RulesRoute) }, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Outlined.Rule, null)
                Text(stringResource(R.string.rules), Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(onClick = { creating = true }, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Outlined.Add, null)
                Text(stringResource(R.string.new_category), Modifier.padding(start = 8.dp))
            }
        }
    }
    if (creating) {
        CategoryEditor(
            initial = null,
            onSave = { name, icon ->
                creating = false
                scope.launch {
                    val id = Graph.db.categories().insert(CustomCategory(name = name, icon = icon.name))
                    navigator.open(CategoryRoute(CategoryKey.custom(id)))
                }
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun CategoryTile(category: CategoryInfo, count: Int, index: Int, onClick: () -> Unit, modifier: Modifier) {
    // Tiles pop in one after another, so the grid reads as a set rather than appearing all at once
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 35L)
        appear.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }
    val (container, content) = tones(index + index / COLUMNS) // diagonal, so no column is a single color
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = content,
        modifier = modifier.graphicsLayer {
            alpha = appear.value.coerceIn(0f, 1f)
            scaleX = 0.85f + 0.15f * appear.value
            scaleY = scaleX
        },
    ) {
        Column(Modifier.padding(vertical = 16.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(category.icon, contentDescription = null, Modifier.size(28.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                category.name,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.7f))
        }
    }
}

/** Cycles through the theme's three container tones, so the grid follows wallpaper or accent colors. */
@Composable
private fun tones(index: Int): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (index % 3) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        else -> c.tertiaryContainer to c.onTertiaryContainer
    }
}
