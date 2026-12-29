package dev.martinvergara.capturas

import androidx.compose.ui.graphics.Color
import dev.martinvergara.capturas.settings.BoxColor
import dev.martinvergara.capturas.settings.BoxStyle
import dev.martinvergara.capturas.ui.theme.boxScheme
import dev.martinvergara.capturas.ui.theme.contrast
import dev.martinvergara.capturas.ui.theme.insideBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxStyleTest {
    /** Any wallpaper can be the box, so a wide range of them. */
    private val wallpapers = listOf(0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFF757575, 0xFFB0C6FF, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFD0BCFF).map { Color(it) }

    @Test
    fun everyCombinationIsReadable() {
        for (box in BoxColor.entries) for (dark in listOf(false, true)) for (soft in listOf(false, true)) for (black in listOf(false, true)) {
            for (wallpaper in if (box == BoxColor.System) wallpapers else wallpapers.take(1)) {
                val c = boxScheme(BoxStyle(box, softLight = soft, pureBlack = black), dark, wallpaper)
                val b = c.insideBox()
                val pairs = mapOf(
                    "text" to (c.onSurface to c.surface),
                    "quiet text" to (c.onSurfaceVariant to c.surface),
                    "quiet text on a panel" to (c.onSurfaceVariant to c.surfaceContainerHighest),
                    "error" to (c.error to c.surface),
                    "error on a sheet" to (c.error to c.surfaceContainerHigh),
                    "button" to (c.onPrimary to c.primary),
                    "badge" to (c.onError to c.error),
                    "snackbar" to (c.inverseOnSurface to c.inverseSurface),
                    "snackbar action" to (c.inversePrimary to c.inverseSurface),
                    "box" to (c.onPrimaryContainer to c.primaryContainer),
                    "text in the box" to (b.onSurface to b.surface),
                    "button in the box" to (b.onPrimary to b.primary),
                    "selected in the box" to (b.onSecondaryContainer to b.secondaryContainer),
                )
                pairs.forEach { (what, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    assertTrue("$what: $ratio in $box dark=$dark soft=$soft black=$black", ratio >= 4.5f)
                }
            }
        }
    }

    @Test
    fun theOldLookGoesToTheClosestBox() {
        assertEquals(BoxStyle(BoxColor.Green, columns = 4), BoxStyle.from("Lagoon", 4))
        // Wallpaper colors were the default: nobody chose them, so they get the new default
        assertEquals(BoxStyle(), BoxStyle.from(null, null))
    }

    @Test
    fun storedStylesRoundTripAndBrokenOnesAreIgnored() {
        BoxStyle.PRESETS.forEach { assertEquals(it, BoxStyle.decode(it.encode())) }
        assertNull(BoxStyle.decode("nope"))
        // From a newer version: what this one doesn't know falls back
        assertEquals(BoxStyle(columns = 4), BoxStyle.decode("""{"box":"Plaid","columns":4,"glitter":true}"""))
        assertEquals(6, BoxStyle.decode("""{"columns":40}""")!!.columns)
    }
}
