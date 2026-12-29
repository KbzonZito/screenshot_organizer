package dev.martinvergara.capturas.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.BoxAction
import dev.martinvergara.capturas.ui.components.BoxBar
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.formatDate
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.components.rememberTrash
import kotlin.math.abs
import kotlinx.coroutines.launch

enum class Verdict { Keep, Trash, Temporary }

/** Where a card dragged this far goes, or null to put it back. Up wins only when it is clearly up. */
fun verdictFor(x: Float, y: Float, threshold: Float): Verdict? = when {
    -y > threshold && -y > abs(x) -> Verdict.Temporary
    x > threshold -> Verdict.Keep
    x < -threshold -> Verdict.Trash
    else -> null
}

class ReviewViewModel : ViewModel() {
    private val dao = Graph.db.screenshots()
    var deck by mutableStateOf<List<Screenshot>?>(null)
        private set
    val verdicts = mutableStateListOf<Verdict>()

    /** Sent to the trash together at the end, so the system asks once and not once per card. */
    val toTrash get() = deck.orEmpty().zip(verdicts).filter { it.second == Verdict.Trash }.map { it.first.id }

    init {
        deal()
    }

    fun deal() {
        viewModelScope.launch {
            val next = dao.toReview(SIZE)
            verdicts.clear()
            deck = next
        }
    }

    fun decide(verdict: Verdict) {
        val shot = deck?.getOrNull(verdicts.size) ?: return
        verdicts += verdict
        viewModelScope.launch {
            when (verdict) {
                Verdict.Keep -> KeepActions.keep(listOf(shot.id))
                Verdict.Temporary -> KeepActions.makeTemporary(listOf(shot.id))
                Verdict.Trash -> {}
            }
        }
    }

    fun undo() {
        if (verdicts.isEmpty()) return
        val last = verdicts.removeAt(verdicts.lastIndex)
        val shot = deck?.getOrNull(verdicts.size) ?: return
        if (last != Verdict.Trash) viewModelScope.launch { dao.unreview(shot.id) }
    }

    /** Leaving early: what is left of the deck waits for another day. */
    fun stop() {
        deck = deck?.take(verdicts.size)
    }

    private companion object {
        const val SIZE = 10
    }
}

/** New screenshots ten at a time, like a deck: right keeps, left goes to the trash, up is temporary. */
@Composable
fun ReviewScreen(navigator: Navigator, vm: ReviewViewModel = viewModel()) {
    val deck = vm.deck ?: return
    val done = vm.verdicts.size
    val current = deck.getOrNull(done)
    val trash = rememberTrash { ok -> if (ok) vm.deal() }
    // Something waiting for the trash: the end of the deck asks for it before leaving
    val leave = { if (current != null && vm.toTrash.isNotEmpty()) vm.stop() else navigator.back() }
    BackHandler(onBack = leave)

    if (current == null) {
        val pending = vm.toTrash
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.BottomCenter) {
                EmptyState(
                    Icons.Outlined.DoneAll,
                    stringResource(if (deck.isEmpty()) R.string.review_empty else R.string.review_done),
                    if (deck.isEmpty()) stringResource(R.string.review_empty_body)
                    else stringResource(
                        R.string.review_summary,
                        vm.verdicts.count { it == Verdict.Keep }, vm.verdicts.count { it == Verdict.Temporary }, pending.size,
                    ),
                )
            }
            BackBox(navigator::back) {
                when {
                    pending.isNotEmpty() -> SolidButton(
                        pluralStringResource(R.plurals.review_trash, pending.size, pending.size),
                        { trash(pending) }, Modifier.weight(1f), Icons.Outlined.Delete,
                    )
                    deck.isNotEmpty() -> SolidButton(stringResource(R.string.review_more), vm::deal, Modifier.weight(1f))
                }
            }
        }
        return
    }

    val tick = rememberTick()
    fun decide(v: Verdict) {
        tick()
        vm.decide(v)
    }
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds().statusBarsPadding().padding(20.dp)) {
            deck.getOrNull(done + 1)?.let { next -> key(next.id) { Card(next, Modifier.fillMaxSize()) } }
            key(current.id) { DragCard(current, constraints.maxWidth.toFloat(), ::decide) }
        }
        BoxBar {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    listOfNotNull(current.sourceApp, formatDate(current.dateTaken)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text("${done + 1} / ${deck.size}", style = MaterialTheme.typography.titleSmall)
            }
            HandRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
                BoxAction(Icons.AutoMirrored.Outlined.ArrowBack, R.string.back, onClick = leave)
                BoxAction(Icons.AutoMirrored.Outlined.Undo, R.string.undo) { vm.undo() }
                BoxAction(Icons.Outlined.PushPin, R.string.action_keep) { decide(Verdict.Keep) }
                BoxAction(Icons.Outlined.HourglassBottom, R.string.action_temporary) { decide(Verdict.Temporary) }
                BoxAction(Icons.Outlined.Delete, R.string.action_trash) { decide(Verdict.Trash) }
            }
        }
    }
}

@Composable
private fun DragCard(shot: Screenshot, width: Float, onVerdict: (Verdict) -> Unit) {
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val threshold = width * 0.28f
    // Only changes when crossing the line, not on every pixel
    var aim by remember { mutableStateOf<Verdict?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, by ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + by) }
                        val to = offset.value + by
                        aim = verdictFor(to.x, to.y, threshold)
                    },
                    onDragCancel = { aim = null; scope.launch { offset.animateTo(Offset.Zero, spring()) } },
                    onDragEnd = {
                        val verdict = verdictFor(offset.value.x, offset.value.y, threshold)
                        scope.launch {
                            if (verdict == null) {
                                offset.animateTo(Offset.Zero, spring())
                            } else {
                                val away = when (verdict) {
                                    Verdict.Keep -> Offset(width * 1.4f, offset.value.y)
                                    Verdict.Trash -> Offset(-width * 1.4f, offset.value.y)
                                    Verdict.Temporary -> Offset(offset.value.x, -size.height * 1.2f)
                                }
                                offset.animateTo(away, tween(180))
                                onVerdict(verdict)
                            }
                        }
                    },
                )
            }
            .graphicsLayer {
                translationX = offset.value.x
                translationY = offset.value.y
            },
        contentAlignment = Alignment.Center,
    ) {
        Card(shot, Modifier.fillMaxSize())
        aim?.let {
            Text(
                stringResource(
                    when (it) {
                        Verdict.Keep -> R.string.action_keep
                        Verdict.Trash -> R.string.action_trash
                        Verdict.Temporary -> R.string.action_temporary
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** The whole screenshot, straight, over the interior. */
@Composable
private fun Card(shot: Screenshot, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = screenshotUri(shot.id),
            contentDescription = shot.text.take(120).ifBlank { shot.sourceApp },
            contentScale = ContentScale.Fit,
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant),
        )
    }
}
