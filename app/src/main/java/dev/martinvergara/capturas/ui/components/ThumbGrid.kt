package dev.martinvergara.capturas.ui.components

import android.graphics.drawable.Drawable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import dev.martinvergara.capturas.settings.LocalAppSettings
import java.util.concurrent.TimeUnit
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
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

/** Margin at the sides of a grid, and of what goes with it. */
@Composable
fun gridSide() = if (LocalAppSettings.current.style.compact) 12.dp else 20.dp

/**
 * Screenshot grid grouped by day. A long press selects, dragging from there selects a range, and
 * a pinch changes the number of columns. The first day is the title of the screen when [titled].
 */
@Composable
fun ThumbGrid(
    items: LazyPagingItems<GridItem>,
    selected: Set<Long>,
    onOpen: (Thumb) -> Unit,
    onSelect: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    onColumnsChange: ((Int) -> Unit)? = null,
    state: LazyGridState = rememberLazyGridState(),
    header: (@Composable () -> Unit)? = null,
    titled: Boolean = false,
    /** Beside the first day, when [titled]. */
    titleNote: String? = null,
) {
    val style = LocalAppSettings.current.style
    val columns = style.columns
    val selecting = selected.isNotEmpty()
    val currentColumns by rememberUpdatedState(columns)
    val headers = if (header == null) 0 else 1
    val restoring = rememberPlace(state, items, headers)
    val gap = if (style.joined) 1.dp else if (style.compact) 4.dp else 8.dp
    val side = gridSide()
    // Joined screenshots reach the edges; titles keep their margin
    val textSide = if (style.joined) side else 0.dp
    val tick = rememberTick()

    val drag = remember { DragSelection() }
    val density = LocalDensity.current
    drag.edge = with(density) { 72.dp.toPx() }
    val extend by rememberUpdatedState {
        val at = drag.nearest(state)
        if (at != null && at != drag.last) {
            drag.last = at
            val range = minOf(at, drag.anchor)..maxOf(at, drag.anchor)
            val ids = range.mapNotNull { i -> (i - headers).takeIf { it in 0 until items.itemCount }?.let { (items.peek(it) as? GridItem.Shot)?.thumb?.id } }
            tick()
            onSelect(drag.base + ids)
        }
    }
    // Near an edge the grid scrolls under the finger
    LaunchedEffect(drag.active) {
        while (drag.active) {
            withFrameNanos { }
            val speed = drag.speed(state)
            if (speed != 0f) {
                state.scrollBy(speed)
                extend()
            }
        }
    }

    // The chosen number is for a phone's width: a tablet fits more of the same size
    val cells = remember(columns) {
        object : GridCells {
            override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
                val wide = availableSize.toDp().value / 420f
                val n = if (wide > 1.3f) (columns * wide).roundToInt() else columns
                return with(GridCells.Fixed(n)) { calculateCrossAxisCellSizes(availableSize, spacing) }
            }
        }
    }
    LazyVerticalGrid(
        columns = cells,
        state = state,
        modifier = modifier.graphicsLayer { alpha = if (restoring.value) 0f else 1f }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (drag.active) {
                            drag.position = event.changes.first().position
                            extend()
                            event.changes.forEach { if (it.pressed) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    drag.active = false
                }
            }
            .then(
                if (onColumnsChange == null) Modifier else Modifier.pinchToChange { delta ->
                    onColumnsChange((currentColumns + delta).coerceIn(2, 6))
                },
            ),
        contentPadding = PaddingValues(start = if (style.joined) 0.dp else side, end = if (style.joined) 0.dp else side, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }, key = "header") { Box(Modifier.padding(horizontal = textSide)) { header() } }
        items(
            count = items.itemCount,
            key = items.itemKey { if (it is GridItem.Shot) it.thumb.id else "day-${(it as GridItem.Day).date}" },
            span = { i -> GridItemSpan(if (items.peek(i) is GridItem.Day) maxLineSpan else 1) },
            contentType = { i -> if (items.peek(i) is GridItem.Day) "day" else "thumb" },
        ) { i ->
            when (val item = items[i]) {
                is GridItem.Day -> DayHeader(item.date, titled && i == 0, titleNote, Modifier.animateItem().padding(horizontal = textSide))
                is GridItem.Shot -> {
                    val thumb = item.thumb
                    ThumbCell(
                        thumb = thumb,
                        selected = thumb.id in selected,
                        selecting = selecting,
                        modifier = Modifier
                            .animateItem()
                            .combinedClickable(
                                onClick = {
                                    if (selecting) onSelect(if (thumb.id in selected) selected - thumb.id else selected + thumb.id) else onOpen(thumb)
                                },
                                onLongClickLabel = stringResource(R.string.action_select),
                                onLongClick = {
                                    drag.start(i + headers, selected + thumb.id)
                                    onSelect(selected + thumb.id)
                                },
                            ),
                    )
                }
                null -> Unit
            }
        }
    }
}

/** A selection being dragged. Positions are indexes in the grid, header included. */
private class DragSelection {
    var active by mutableStateOf(false)
    var anchor = 0
    var last = 0
    var base: Set<Long> = emptySet()
    var position = Offset.Unspecified
    var edge = 0f

    fun start(index: Int, selected: Set<Long>) {
        anchor = index
        last = index
        base = selected
        position = Offset.Unspecified
        active = true
    }

    /** The screenshot closest to the finger, so gaps and day titles don't break the drag. */
    fun nearest(state: LazyGridState): Int? {
        if (position == Offset.Unspecified) return null
        val y = position.y + state.layoutInfo.viewportStartOffset
        return state.layoutInfo.visibleItemsInfo.filter { it.key is Long }.minByOrNull {
            val dx = it.offset.x + it.size.width / 2f - position.x
            val dy = it.offset.y + it.size.height / 2f - y
            dx * dx + dy * dy
        }?.index
    }

    fun speed(state: LazyGridState): Float {
        if (position == Offset.Unspecified) return 0f
        val height = state.layoutInfo.viewportSize.height
        return when {
            position.y < edge -> -(edge - position.y) / 6f
            position.y > height - edge -> (position.y - (height - edge)) / 6f
            else -> 0f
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
private fun DayHeader(day: LocalDate, title: Boolean, note: String?, modifier: Modifier) {
    val today = remember { LocalDate.now() }
    val text = when (day) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> remember(day) {
            val pattern = if (day.year == today.year) "EEE d MMM" else "d MMM yyyy"
            day.format(DateTimeFormatter.ofPattern(pattern))
        }
    }.replaceFirstChar { it.uppercase() }
    if (title) {
        Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.alignByBaseline().weight(1f).semantics { heading() })
            if (note != null) Text(note, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.alignByBaseline())
        }
    } else {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() })
    }
}

/** One screenshot, always straight: a dark dot when it is kept, a label with the days left when it is temporary. */
@Composable
fun ThumbCell(thumb: Thumb, selected: Boolean, selecting: Boolean, modifier: Modifier = Modifier) {
    val style = LocalAppSettings.current.style
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(if (selected) 0.9f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "select")
    val shape = if (style.joined) RectangleShape else MaterialTheme.shapes.extraSmall
    val label = if (thumb.keepState == Keep.TEMPORARY) expiryLabel(thumb.expiresAt) else null
    val kept = thumb.keepState == Keep.KEPT
    val description = listOfNotNull(
        thumb.sourceApp ?: stringResource(R.string.screenshot),
        stringResource(R.string.kept).takeIf { kept },
        label?.let { "${stringResource(R.string.action_temporary)}, $it" },
    ).joinToString(", ")
    Box(
        modifier
            .aspectRatio(if (style.compact) 1f else 0.74f)
            .scale(scale)
            .clip(shape)
            .background(colors.surfaceContainerHighest)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (selecting) this.selected = selected
            },
    ) {
        AsyncImage(
            model = screenshotUri(thumb.id),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // The top of a screenshot says the most (title bar, first messages)
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().border(if (selected) 3.dp else 1.dp, if (selected) colors.onSurface else colors.onSurface.copy(alpha = 0.1f), shape))
        if (kept) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(12.dp).background(Color(0xFF1A1A18), CircleShape).border(2.dp, Color.White, CircleShape))
        }
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 16.sp),
                color = colors.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).background(colors.primaryContainer).padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
        AnimatedVisibility(
            visible = selecting,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
            Box(
                Modifier.size(22.dp).background(if (selected) colors.primaryContainer else Color.White, CircleShape).border(1.5.dp, Color(0xFF1A1A18), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun expiryLabel(expiresAt: Long?): String? {
    val left = (expiresAt ?: return null) - System.currentTimeMillis()
    if (left <= 0) return stringResource(R.string.expired)
    val days = TimeUnit.MILLISECONDS.toDays(left).toInt()
    return if (days == 0) stringResource(R.string.expires_today) else pluralStringResource(R.plurals.expires_in_days, days, days)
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
