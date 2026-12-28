package dev.martinvergara.capturas.ui.components

import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Thumb
import dev.martinvergara.capturas.media.screenshotUri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Screenshot grid grouped by day, with selection and pinch to change the number of columns. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThumbGrid(
    items: LazyPagingItems<GridItem>,
    columns: Int,
    selected: Set<Long>,
    onOpen: (Thumb) -> Unit,
    onToggle: (Thumb) -> Unit,
    modifier: Modifier = Modifier,
    onColumnsChange: ((Int) -> Unit)? = null,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(12.dp),
    header: (@Composable () -> Unit)? = null,
    /** Short text over each thumbnail (for example "in 3 days"). */
    caption: (@Composable (Thumb) -> String)? = null,
) {
    val selecting = selected.isNotEmpty()
    val currentColumns by rememberUpdatedState(columns)
    val restoring = rememberPlace(state, items, headers = if (header == null) 0 else 1)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        modifier = modifier.graphicsLayer { alpha = if (restoring.value) 0f else 1f }.then(
            if (onColumnsChange == null) Modifier else Modifier.pinchToChange { delta ->
                onColumnsChange((currentColumns + delta).coerceIn(2, 6))
            },
        ),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }, key = "header") { header() }
        items(
            count = items.itemCount,
            key = items.itemKey { if (it is GridItem.Shot) it.thumb.id else "day-${(it as GridItem.Day).date}" },
            span = { i -> GridItemSpan(if (items.peek(i) is GridItem.Day) maxLineSpan else 1) },
            contentType = { i -> if (items.peek(i) is GridItem.Day) "day" else "thumb" },
        ) { i ->
            when (val item = items[i]) {
                is GridItem.Day -> DayHeader(item.date, Modifier.animateItem())
                is GridItem.Shot -> {
                    val thumb = item.thumb
                    ThumbCell(
                        thumb = thumb,
                        selected = thumb.id in selected,
                        selecting = selecting,
                        caption = caption?.invoke(thumb),
                        modifier = Modifier
                            .animateItem()
                            .combinedClickable(
                                onClick = { if (selecting) onToggle(thumb) else onOpen(thumb) },
                                onLongClick = { onToggle(thumb) },
                            ),
                    )
                }
                null -> Unit
            }
        }
    }
}

private class Place(var shots: LongArray)

/**
 * Brings the grid back to where it was after visiting another screen. If anything changed in the
 * index meanwhile (say, a screenshot was kept from the detail), the pages start again from empty
 * around the same place, and the position by index that the grid remembers no longer means
 * anything. So this remembers which screenshots were in view. True while looking for them.
 */
@Composable
private fun rememberPlace(state: LazyGridState, items: LazyPagingItems<GridItem>, headers: Int): State<Boolean> {
    // Id and vertical offset of the screenshots in view, one after the other. Several, in case the first was deleted
    // (a plain object, not state: it changes on every scrolled frame and nothing should redraw for it)
    val place = rememberSaveable(saver = Saver({ it.shots }, { Place(it) })) { Place(LongArray(0)) }
    val restoring = remember { mutableStateOf(place.shots.isNotEmpty()) }
    if (restoring.value) {
        val ready = items.loadState.refresh is LoadState.NotLoading
        LaunchedEffect(ready, items.itemCount) {
            if (!ready) return@LaunchedEffect
            val index = HashMap<Long, Int>()
            items.itemSnapshotList.forEachIndexed { i, item -> if (item is GridItem.Shot) index[item.thumb.id] = i }
            place.shots.toList().chunked(2).firstOrNull { it[0] in index }?.let { (id, offset) ->
                state.scrollToItem(index.getValue(id) + headers, -offset.toInt())
            }
            restoring.value = false
        }
    } else {
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo }.collect { visible ->
                place.shots = if (visible.firstOrNull()?.index == 0) LongArray(0)
                else visible.filter { it.key is Long }.take(12).flatMap { listOf(it.key as Long, it.offset.y.toLong()) }.toLongArray()
            }
        }
    }
    return restoring
}

/**
 * Two-finger pinch changes the column count by one step per gesture threshold. Single-finger
 * events are not consumed, so the grid still scrolls normally.
 */
private fun Modifier.pinchToChange(onStep: (Int) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var zoom = 1f
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                zoom *= event.calculateZoom()
                event.changes.forEach { it.consume() }
                if (zoom > 1.35f) { onStep(-1); zoom = 1f }
                if (zoom < 0.74f) { onStep(+1); zoom = 1f }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun DayHeader(day: LocalDate, modifier: Modifier) {
    val today = remember { LocalDate.now() }
    val text = when (day) {
        today -> androidx.compose.ui.res.stringResource(R.string.today)
        today.minusDays(1) -> androidx.compose.ui.res.stringResource(R.string.yesterday)
        else -> remember(day) {
            val pattern = if (day.year == today.year) "EEE d MMM" else "d MMM yyyy"
            day.format(DateTimeFormatter.ofPattern(pattern))
        }
    }
    Text(
        text.replaceFirstChar { it.uppercase() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
fun ThumbCell(thumb: Thumb, selected: Boolean, selecting: Boolean, modifier: Modifier = Modifier, caption: String? = null) {
    val scale by animateFloatAsState(
        if (selected) 0.88f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "select",
    )
    val ring by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, label = "ring")
    Box(
        modifier
            .aspectRatio(9f / 16f)
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .border(3.dp, ring, RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        AsyncImage(
            model = screenshotUri(thumb.id),
            contentDescription = thumb.sourceApp,
            contentScale = ContentScale.Crop,
            // The top of a screenshot says the most (title bar, first messages)
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumb.sourcePackage != null) AppIcon(thumb.sourcePackage, Modifier.size(20.dp))
            if (!caption.isNullOrEmpty()) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        when (thumb.keepState) {
            Keep.TEMPORARY -> Badge(Icons.Filled.HourglassBottom, Modifier.align(Alignment.TopEnd))
            Keep.KEPT -> Badge(Icons.Filled.PushPin, Modifier.align(Alignment.TopEnd))
        }
        AnimatedVisibility(
            visible = selecting,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Badge(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Box(
        modifier
            .padding(6.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
    }
}

private val iconCache = LruCache<String, ImageBitmap>(64)

/** Launcher icon of an installed app, loaded off the main thread and cached. */
@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf(iconCache.get(packageName)) }
    LaunchedEffect(packageName) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val d: Drawable = context.packageManager.getApplicationIcon(packageName)
                    d.toBitmap(96, 96).asImageBitmap().also { iconCache.put(packageName, it) }
                }.getOrNull()
            }
        }
    }
    bitmap?.let { Image(it, contentDescription = null, modifier = modifier.clip(CircleShape)) }
}

/** Short relative description of a day, used in lists outside the grid. */
fun formatDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
