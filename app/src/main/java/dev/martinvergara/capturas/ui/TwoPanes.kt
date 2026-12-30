package dev.martinvergara.capturas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope

/** Marks the screens that keep their place beside an open screenshot, and the screenshot itself. */
object Panes {
    val LIST = mapOf<String, Any>("pane" to "list")
    val DETAIL = mapOf<String, Any>("pane" to "detail")
    fun NavEntry<*>.isList() = metadata["pane"] == "list"
    fun NavEntry<*>.isDetail() = metadata["pane"] == "detail"
}

/**
 * On a tablet or an open foldable, the grid stays at one side and the screenshot opens at the
 * other. Same scene with and without a screenshot, so the grid doesn't move away and come back.
 */
class TwoPaneStrategy(private val wide: Boolean) : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? {
        if (!wide) return null
        val last = entries.lastOrNull() ?: return null
        val before = entries.getOrNull(entries.size - 2)
        return with(Panes) {
            when {
                last.isDetail() && before?.isList() == true -> TwoPaneScene(before, last, entries.dropLast(1))
                last.isList() -> TwoPaneScene(last, null, entries.dropLast(1))
                else -> null
            }
        }
    }
}

private data class TwoPaneScene(
    val list: NavEntry<NavKey>,
    val detail: NavEntry<NavKey>?,
    override val previousEntries: List<NavEntry<NavKey>>,
) : Scene<NavKey> {
    override val key: Any = "panes" to list.contentKey
    override val entries: List<NavEntry<NavKey>> = listOfNotNull(list, detail)
    override val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { list.Content() }
            AnimatedVisibility(
                visible = detail != null,
                enter = expandHorizontally(tween(320, easing = FastOutSlowInEasing), Alignment.Start) + fadeIn(tween(320)),
                exit = shrinkHorizontally(tween(320, easing = FastOutSlowInEasing), Alignment.Start) + fadeOut(tween(160)),
            ) { Box(Modifier.fillMaxWidth(0.52f).fillMaxHeight()) { detail?.Content() } }
        }
    }
}
