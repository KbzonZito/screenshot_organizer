package dev.martinvergara.capturas.settings

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Color of the box: the block at the bottom, the open folder and what is selected. */
enum class BoxColor(val color: Color?) {
    Mustard(Color(0xFFFFCB3D)),
    Tomato(Color(0xFFFF7352)),
    Blue(Color(0xFF2F5BEA)),
    Green(Color(0xFF52B788)),
    Pink(Color(0xFFFF9EBB)),
    Black(Color(0xFF1A1A18)),

    /** From the wallpaper (Material You). */
    System(null),
}

/** How the app looks. Kept together so combinations can be saved, backed up and swapped at once. */
@Serializable
data class BoxStyle(
    val box: BoxColor = BoxColor.Mustard,
    /** Behind the screenshots in light mode: light gray instead of white. */
    val softLight: Boolean = false,
    /** Behind the screenshots in dark mode: black instead of dark gray. */
    val pureBlack: Boolean = false,
    /** No gaps between screenshots. */
    val joined: Boolean = false,
    /** Screenshots per row on a phone in portrait (pinch to change). */
    val columns: Int = 3,
    /** Shorter thumbnails and tighter margins. */
    val compact: Boolean = false,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

        val PRESETS = listOf(
            BoxStyle(),
            BoxStyle(BoxColor.Blue, softLight = true, columns = 2),
            BoxStyle(BoxColor.Black, pureBlack = true, joined = true, columns = 4, compact = true),
            BoxStyle(BoxColor.Pink, columns = 3, compact = true),
        )

        fun decode(raw: String?): BoxStyle? =
            raw?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }?.let { it.copy(columns = it.columns.coerceIn(2, 6)) }

        /** From the look before 0.6: an accent color goes to the closest box; wallpaper colors were the default, so they become the new default. */
        fun from(accent: String?, columns: Int?) = BoxStyle(
            box = when (accent) {
                "Lagoon" -> BoxColor.Green
                "Indigo" -> BoxColor.Blue
                "Crimson" -> BoxColor.Tomato
                "Violet" -> BoxColor.Pink
                "Graphite" -> BoxColor.Black
                else -> BoxColor.Mustard
            },
            columns = columns?.coerceIn(2, 6) ?: 3,
        )
    }
}
