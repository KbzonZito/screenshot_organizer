package dev.martinvergara.capturas.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.martinvergara.capturas.settings.BoxColor
import dev.martinvergara.capturas.settings.BoxStyle

private val INK = Color(0xFF1A1A18)
private val PAPER = Color(0xFFF4F3EE)

/**
 * The colors of "the box": screenshots over a plain interior, ink for text and lines, and a
 * single accent, the box. Built on Material's roles so its dialogs, sheets and fields follow.
 * [wallpaper] is only used by [BoxColor.System].
 */
fun boxScheme(style: BoxStyle, dark: Boolean, wallpaper: Color): ColorScheme {
    val interior = when {
        dark -> if (style.pureBlack) Color.Black else Color(0xFF161615)
        else -> if (style.softLight) Color(0xFFF2F2EF) else Color.White
    }
    val ink = if (dark) PAPER else INK
    val box = when (style.box) {
        BoxColor.System -> readableBox(wallpaper)
        // On a dark interior the black box has to lift off a little to be seen
        BoxColor.Black -> if (dark) Color(0xFF3A3A36) else BoxColor.Black.color!!
        else -> style.box.color!!
    }
    val onBox = readableOn(box)
    fun tint(amount: Float) = ink.copy(alpha = amount).compositeOver(interior)
    val quiet = tint(0.7f)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = interior, primaryContainer = box, onPrimaryContainer = onBox, inversePrimary = interior,
        secondary = ink, onSecondary = interior, secondaryContainer = box, onSecondaryContainer = onBox,
        tertiary = ink, onTertiary = interior, tertiaryContainer = box, onTertiaryContainer = onBox,
        background = interior, onBackground = ink, surface = interior, onSurface = ink,
        surfaceVariant = tint(0.07f), onSurfaceVariant = quiet, surfaceTint = ink,
        inverseSurface = ink, inverseOnSurface = interior,
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFB3261E), onError = if (dark) INK else Color.White,
        outline = tint(0.55f), outlineVariant = tint(0.14f),
        surfaceBright = interior, surfaceDim = tint(0.07f), surfaceContainerLowest = interior, surfaceContainerLow = tint(0.02f),
        surfaceContainer = tint(0.04f), surfaceContainerHigh = tint(0.05f), surfaceContainerHighest = tint(0.08f),
    )
}

/** The same roles seen from inside the box, so any Material component can be used there. */
fun ColorScheme.insideBox(): ColorScheme {
    val box = primaryContainer
    val on = onPrimaryContainer
    return copy(
        primary = on, onPrimary = box, secondary = on, onSecondary = box,
        primaryContainer = on, onPrimaryContainer = box, secondaryContainer = on, onSecondaryContainer = box,
        surface = box, onSurface = on, surfaceVariant = box, onSurfaceVariant = on, background = box, onBackground = on,
        outline = on, outlineVariant = on.copy(alpha = 0.4f).compositeOver(box), error = on, onError = box,
        surfaceContainer = box, surfaceContainerHigh = box, surfaceContainerHighest = box, surfaceContainerLow = box,
    )
}

fun contrast(a: Color, b: Color): Float {
    val (x, y) = a.luminance() + 0.05f to b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** A middle gray reads badly with ink and with white alike: it is lightened until ink works. */
private fun readableBox(color: Color): Color =
    generateSequence(color) { Color.White.copy(alpha = 0.04f).compositeOver(it) }.first { contrast(readableOn(it), it) >= 4.6f }

private fun readableOn(color: Color) = if (contrast(INK, color) >= contrast(Color.White, color)) INK else Color.White
