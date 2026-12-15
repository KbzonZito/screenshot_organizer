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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.model.Category
import dev.martinvergara.capturas.ui.components.TabPage
import kotlinx.coroutines.delay

private const val COLUMNS = 3

@Composable
fun CategoriesScreen(onOpenCategory: (Category) -> Unit) {
    TabPage(stringResource(R.string.categories_title)) {
        Text(
            stringResource(R.string.categories_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        Category.entries.chunked(COLUMNS).forEachIndexed { row, items ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { col, category ->
                    CategoryTile(
                        category = category,
                        index = row * COLUMNS + col,
                        onClick = { onOpenCategory(category) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(COLUMNS - items.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryTile(category: Category, index: Int, onClick: () -> Unit, modifier: Modifier) {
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
        Column(Modifier.padding(vertical = 18.dp, horizontal = 8.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Icon(category.icon, contentDescription = null, Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(category.label),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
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
