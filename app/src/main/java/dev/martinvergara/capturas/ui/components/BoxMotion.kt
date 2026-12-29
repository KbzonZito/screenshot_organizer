package dev.martinvergara.capturas.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.media.screenshotUri
import kotlinx.coroutines.flow.MutableSharedFlow

/** Screenshots going in and out of the box, wherever that was decided. */
object BoxMotion {
    data class Move(val id: Long, val into: Boolean)

    val moves = MutableSharedFlow<Move>(extraBufferCapacity = 4)

    /** A new screenshot, or one back from the trash, falls in. */
    fun fallIn(id: Long) {
        moves.tryEmit(Move(id, into = true))
    }

    /** On its way to the trash. */
    fun takeOut(id: Long) {
        moves.tryEmit(Move(id, into = false))
    }
}

/**
 * Plays [BoxMotion] at the bottom edge of the content. The box is drawn after this, so what
 * falls disappears behind its edge. With system animations off nothing is seen.
 */
@Composable
fun FallingScreenshots(modifier: Modifier = Modifier) {
    var move by remember { mutableStateOf<BoxMotion.Move?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        BoxMotion.moves.collect {
            move = it
            progress.snapTo(0f)
            progress.animateTo(1f, tween(if (it.into) 460 else 420, easing = if (it.into) FastOutLinearInEasing else LinearOutSlowInEasing))
            move = null
        }
    }
    val m = move ?: return
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val shape = MaterialTheme.shapes.extraSmall
        AsyncImage(
            model = screenshotUri(m.id),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .size(84.dp, 120.dp)
                .graphicsLayer {
                    val below = size.height + 8.dp.toPx()
                    val above = -size.height * 1.6f
                    val p = progress.value
                    translationY = if (m.into) above + (below - above) * p else below + (above - below) * p
                    alpha = if (m.into) (p * 5).coerceAtMost(1f) else ((1f - p) * 3).coerceAtMost(1f)
                }
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.5.dp, MaterialTheme.colorScheme.onSurface, shape),
        )
    }
}
