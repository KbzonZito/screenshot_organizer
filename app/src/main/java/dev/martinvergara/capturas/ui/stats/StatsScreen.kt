package dev.martinvergara.capturas.ui.stats

import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.model.categoryInfo
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.SearchRoute
import dev.martinvergara.capturas.ui.components.AppIcon

/** How many screenshots, how much space, from which apps and of which kinds. */
@Composable
fun StatsScreen(navigator: Navigator) {
    val context = LocalContext.current
    val totals by Graph.db.screenshots().totals().collectAsStateWithLifecycle(null)
    val apps by Graph.db.screenshots().apps().collectAsStateWithLifecycle(emptyList())
    val categories by Graph.db.screenshots().categoryCounts().collectAsStateWithLifecycle(emptyList())
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.headlineMedium)
            totals?.let { t ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Big(pluralStringResource(R.plurals.screenshot_count, t.count, t.count), Modifier.weight(1f))
                    Big(Formatter.formatShortFileSize(context, t.bytes ?: 0), Modifier.weight(1f))
                }
            }
            if (apps.isNotEmpty()) {
                Text(stringResource(R.string.stats_apps), style = MaterialTheme.typography.titleMedium)
                val max = apps.maxOf { it.count }
                apps.take(12).forEachIndexed { i, a ->
                    Bar(
                        label = a.sourceApp,
                        count = a.count,
                        fraction = a.count.toFloat() / max,
                        index = i,
                        icon = a.sourcePackage,
                        onClick = { navigator.open(SearchRoute(app = a.sourceApp)) },
                    )
                }
            }
            if (categories.isNotEmpty()) {
                Text(stringResource(R.string.stats_categories), style = MaterialTheme.typography.titleMedium)
                val max = categories.maxOf { it.count }
                categories.sortedByDescending { it.count }.forEachIndexed { i, c ->
                    Bar(categoryInfo(c.category, custom)?.name ?: c.category, c.count, c.count.toFloat() / max, i, null) {}
                }
            }
        }
        HandRow(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            FilledTonalIconButton(onClick = navigator::back, modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
        }
    }
}

@Composable
private fun Big(text: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
    }
}

@Composable
private fun Bar(label: String, count: Int, fraction: Float, index: Int, icon: String?, onClick: () -> Unit) {
    // Bars grow in one after another
    val grow = remember { Animatable(0f) }
    LaunchedEffect(fraction) { grow.animateTo(fraction, tween(500, delayMillis = index * 40, easing = FastOutSlowInEasing)) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.width(24.dp)) { if (icon != null) AppIcon(icon, Modifier.size(22.dp)) }
        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(110.dp))
        Box(Modifier.weight(1f).height(14.dp)) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(grow.value.coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(40.dp))
    }
}
