package dev.martinvergara.capturas.ui.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Bars
import dev.martinvergara.capturas.actions.SharedCopy
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.Sensitive
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.SolidButton
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * A copy to share: without the phone's bars and with private data covered. Everything found starts
 * covered; a tap on any line covers it or shows it again, and the edges can be dragged.
 */
@Composable
fun ShareEditor(id: Long, navigator: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shot by produceState<Screenshot?>(null) { value = Graph.db.screenshots().get(id) }
    val s = shot ?: return
    val lines = remember(s) { OcrLines.decode(s.lines) }
    val found = remember(s) { Sensitive.boxes(lines) }
    val bars = remember(s) { SharedCopy.bars(context, s, lines) }
    var top by remember { mutableFloatStateOf(0f) }
    var bottom by remember { mutableFloatStateOf(0f) }
    var kinds by remember { mutableStateOf(Sensitive.Kind.entries.toSet()) }
    // Lines tapped by hand: covered whole, or shown although something was found in them
    var covered by remember { mutableStateOf(emptySet<OcrLine>()) }
    var shown by remember { mutableStateOf(emptySet<Sensitive.Box>()) }
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(bars) { top = bars.top; bottom = bars.bottom }
    val boxes = found.filter { it.kind in kinds && it !in shown }.map { OcrLine("", it.l, it.t, it.r, it.b) } + covered

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
            val description = stringResource(R.string.share_editor_hint)
            Box(Modifier.aspectRatio(s.width.toFloat().coerceAtLeast(1f) / s.height.coerceAtLeast(1), matchHeightConstraintsFirst = true).semantics { contentDescription = description }) {
                AsyncImage(screenshotUri(id), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                val edge = MaterialTheme.colorScheme.primary
                val current by rememberUpdatedState(boxes)
                Canvas(
                    Modifier.fillMaxSize()
                        .pointerInput(s) {
                            detectTapGestures { at ->
                                val x = at.x / size.width
                                val y = at.y / size.height
                                val auto = found.filter { it.kind in kinds && it !in shown && x in it.l - 0.02f..it.r + 0.02f && y in it.t - 0.01f..it.b + 0.01f }
                                val line = lines.filter { x in it.l - 0.02f..it.r + 0.02f && y in it.t - 0.01f..it.b + 0.01f }.minByOrNull { abs((it.t + it.b) / 2 - y) }
                                when {
                                    line != null && line in covered -> covered = covered - line
                                    auto.isNotEmpty() -> shown = shown + auto
                                    line != null -> covered = covered + line
                                }
                            }
                        }
                        .pointerInput(s) {
                            var dragging = 0
                            detectDragGestures(
                                onDragStart = { at ->
                                    val y = at.y / size.height
                                    val near = 56.dp.toPx() / size.height
                                    dragging = if (abs(y - top) < near) -1 else if (abs(y - (1 - bottom)) < near) 1 else 0
                                },
                            ) { change, move ->
                                val by = move.y / size.height
                                if (dragging == -1) top = (top + by).coerceIn(0f, 1 - bottom - 0.05f)
                                if (dragging == 1) bottom = (bottom - by).coerceIn(0f, 1 - top - 0.05f)
                                if (dragging != 0) change.consume()
                            }
                        },
                ) {
                    val pad = size.width / 180
                    current.forEach { b -> drawRect(Color.Black, Offset(b.l * size.width - pad, b.t * size.height - pad), Size((b.r - b.l) * size.width + 2 * pad, (b.b - b.t) * size.height + 2 * pad)) }
                    val out = Color.Black.copy(alpha = 0.62f)
                    drawRect(out, Offset.Zero, Size(size.width, top * size.height))
                    drawRect(out, Offset(0f, (1 - bottom) * size.height), Size(size.width, bottom * size.height))
                    listOf(top, 1 - bottom).forEach { y -> drawLine(edge, Offset(0f, y * size.height), Offset(size.width, y * size.height), 3.dp.toPx()) }
                }
            }
        }
        Text(
            stringResource(if (found.isEmpty()) R.string.share_editor_none else R.string.share_editor_hint),
            Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            if (bars != Bars(0f, 0f)) {
                val on = top >= bars.top && bottom >= bars.bottom
                Option(on, R.string.share_editor_bars, Icons.Outlined.Crop) { if (on) { top = 0f; bottom = 0f } else { top = bars.top; bottom = bars.bottom } }
            }
            listOf(
                Triple(Sensitive.Kind.Card, R.string.kind_card, Icons.Outlined.CreditCard), Triple(Sensitive.Kind.Secret, R.string.kind_secret, Icons.Outlined.Password),
                Triple(Sensitive.Kind.Email, R.string.kind_email, Icons.Outlined.Email), Triple(Sensitive.Kind.Phone, R.string.kind_phone, Icons.Outlined.Phone),
            ).filter { (kind) -> found.any { it.kind == kind } }.forEach { (kind, label, icon) ->
                Option(kind in kinds, label, icon) {
                    kinds = if (kind in kinds) kinds - kind else kinds + kind
                    shown = shown.filterNot { it.kind == kind }.toSet()
                }
            }
        }
        BackBox(navigator::back) {
            SolidButton(stringResource(R.string.action_share), {
                working = true
                scope.launch {
                    runCatching { SharedCopy.share(context, SharedCopy.make(context, id, top, bottom, boxes)) }
                    working = false
                }
            }, Modifier.weight(1f), Icons.Outlined.Share, enabled = !working)
        }
    }
}

@Composable
private fun Option(on: Boolean, label: Int, icon: ImageVector, onClick: () -> Unit) =
    FilterChip(on, onClick, { Text(stringResource(label)) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })
