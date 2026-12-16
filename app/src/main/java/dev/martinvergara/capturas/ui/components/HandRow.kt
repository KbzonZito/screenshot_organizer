package dev.martinvergara.capturas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.martinvergara.capturas.settings.Hand
import dev.martinvergara.capturas.settings.LocalAppSettings

/**
 * A bottom row whose first item (usually Back) sits under the thumb of the chosen hand: on the
 * right for right-handed use. Only the order flips; icons and text keep their direction.
 */
@Composable
fun HandRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.() -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val flip = LocalAppSettings.current.hand == Hand.Right
    val rowDirection = if (!flip) direction else if (direction == LayoutDirection.Ltr) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides rowDirection) {
        Row(modifier, horizontalArrangement, verticalAlignment) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) { content() }
        }
    }
}
