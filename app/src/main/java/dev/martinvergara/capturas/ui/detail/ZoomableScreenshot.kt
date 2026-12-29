package dev.martinvergara.capturas.ui.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.magnifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.ui.components.rememberTick
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import androidx.compose.ui.platform.LocalContext
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.media.screenshotUri
import kotlinx.coroutines.launch

/**
 * A screenshot that fits the screen, with pinch and double-tap zoom. [highlights] are drawn over
 * the image (in the same transform, so they follow the zoom). [onZoomChange] lets the pager stop
 * swiping while zoomed in.
 */
@Composable
fun ZoomableScreenshot(
    id: Long,
    width: Int,
    height: Int,
    highlights: List<OcrLine>,
    onZoomChange: (Boolean) -> Unit,
    onTap: () -> Unit,
    /** What was found and where: the lens marks it, and lifting the finger there copies it. */
    marks: List<Pair<OcrLine, String>> = emptyList(),
    onMark: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val context = LocalContext.current
    val highlightColor = MaterialTheme.colorScheme.primary
    val stroke = with(LocalDensity.current) { 2.5.dp.toPx() }

    // Holding a finger shows a lens over it
    var lens by remember { mutableStateOf(Offset.Unspecified) }
    val tick = rememberTick()
    val known by rememberUpdatedState(marks)
    val copied by rememberUpdatedState(onMark)
    fun markAt(at: Offset, area: IntSize): Pair<OcrLine, String>? {
        if (width <= 0 || height <= 0) return null
        val fit = minOf(area.width / width.toFloat(), area.height / height.toFloat()) * scale.value
        val x = (at.x - area.width / 2f - offsetX.value) / (width * fit) + 0.5f
        val y = (at.y - area.height / 2f - offsetY.value) / (height * fit) + 0.5f
        return known.firstOrNull { (l) -> x in l.l - 0.03f..l.r + 0.03f && y in l.t - 0.012f..l.b + 0.012f }
    }
    var marked by remember { mutableStateOf<Pair<OcrLine, String>?>(null) }

    fun reset() = scope.launch {
        launch { scale.animateTo(1f, spring(Spring.DampingRatioNoBouncy)) }
        launch { offsetX.animateTo(0f) }
        launch { offsetY.animateTo(0f) }
        onZoomChange(false)
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        if (scale.value > 1.05f) reset() else scope.launch {
                            val target = 2.5f
                            onZoomChange(true)
                            // Zoom toward the tapped point
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            launch { offsetX.animateTo((cx - at.x) * (target - 1)) }
                            launch { offsetY.animateTo((cy - at.y) * (target - 1)) }
                            scale.animateTo(target, spring(Spring.DampingRatioLowBouncy))
                        }
                    },
                )
            }
            .pointerInput(id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        // The lens has the finger
                        if (lens.isSpecified) continue
                        // One finger only pans while zoomed in; otherwise the pager gets the swipe
                        if (pressed >= 2 || scale.value > 1.01f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (scale.value * zoom).coerceIn(1f, 6f)
                            val maxX = size.width * (newScale - 1) / 2
                            val maxY = size.height * (newScale - 1) / 2
                            scope.launch {
                                scale.snapTo(newScale)
                                offsetX.snapTo((offsetX.value + pan.x).coerceIn(-maxX, maxX))
                                offsetY.snapTo((offsetY.value + pan.y).coerceIn(-maxY, maxY))
                            }
                            onZoomChange(newScale > 1.01f)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale.value < 1.01f) reset()
                }
            }
            .pointerInput(id) {
                fun follow(at: Offset) {
                    lens = at
                    val now = markAt(at, size)
                    if (now != null && now != marked) tick()
                    marked = now
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = { tick(); follow(it) },
                    onDragEnd = { marked?.let { copied(it.second) }; lens = Offset.Unspecified; marked = null },
                    onDragCancel = { lens = Offset.Unspecified; marked = null },
                ) { change, _ ->
                    change.consume()
                    follow(change.position)
                }
            }
            .magnifier(
                sourceCenter = { lens },
                magnifierCenter = { if (lens.isSpecified) lens - Offset(0f, 110.dp.toPx()) else Offset.Unspecified },
                zoom = 2.2f,
                size = DpSize(240.dp, 104.dp),
                cornerRadius = 20.dp,
                elevation = 6.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val layer = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            translationX = offsetX.value
            translationY = offsetY.value
        }
        Box(layer.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(screenshotUri(id)).size(CoilSize.ORIGINAL).build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            val shown = highlights + listOfNotNull(marked?.first)
            if (shown.isNotEmpty() && width > 0 && height > 0) {
                Canvas(Modifier.fillMaxSize()) {
                    // Where ContentScale.Fit put the image inside this box
                    val fit = minOf(size.width / width, size.height / height)
                    val w = width * fit
                    val h = height * fit
                    val left = (size.width - w) / 2
                    val top = (size.height - h) / 2
                    shown.forEach { line ->
                        val pad = 3.dp.toPx()
                        val topLeft = Offset(left + line.l * w - pad, top + line.t * h - pad)
                        val box = Size((line.r - line.l) * w + 2 * pad, (line.b - line.t) * h + 2 * pad)
                        drawRoundRect(highlightColor.copy(alpha = 0.22f), topLeft, box, CornerRadius(6.dp.toPx()))
                        drawRoundRect(highlightColor, topLeft, box, CornerRadius(6.dp.toPx()), style = Stroke(stroke))
                    }
                }
            }
        }
    }
}
