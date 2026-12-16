package dev.martinvergara.capturas.media

import java.time.LocalDateTime
import java.time.ZoneId

/** What a screenshot file name tells: when it was taken and, on One UI, in which app. */
data class ScreenshotName(val takenAt: LocalDateTime?, val app: String?)

/**
 * Reads screenshot file names:
 * - One UI: `Screenshot_20261215_194600_WhatsApp.jpg` (app = visible name, may contain spaces or `_`)
 * - Pixel / AOSP: `Screenshot_20261215-194600.png`, newer ones `Screenshot_20261215-194600_Chrome.png`
 * - Copies: `Screenshot_20261215_194600_WhatsApp(1).jpg`, `…_WhatsApp~2.jpg`
 * Anything else gives nulls; the caller falls back to MediaStore's date.
 */
object ScreenshotNames {
    private val pattern = Regex(
        """^Screen[_ ]?[Ss]hot[_ ](\d{4})(\d{2})(\d{2})[_-](\d{2})(\d{2})(\d{2})(?:\d{3})?(?:[_ ](.+?))?(?:\s*\(\d+\)|~\d+)?\.[A-Za-z0-9]+$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(fileName: String): ScreenshotName {
        val m = pattern.matchEntire(fileName.trim()) ?: return ScreenshotName(null, null)
        val g = m.groupValues
        val takenAt = runCatching {
            LocalDateTime.of(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt())
        }.getOrNull()
        val app = g[7].replace('_', ' ').trim().takeIf { it.isNotEmpty() && !it.all(Char::isDigit) }
        return ScreenshotName(takenAt, app)
    }

    fun ScreenshotName.takenAtMillis(zone: ZoneId = ZoneId.systemDefault()): Long? =
        takenAt?.atZone(zone)?.toInstant()?.toEpochMilli()
}

/**
 * The same app shows up with different names (language of the phone, renames over the years).
 * Known aliases fold into one name so search and filters group them.
 */
object AppAliases {
    private val aliases: Map<String, String> = mapOf(
        "internet" to "Samsung Internet",
        "samsung internet" to "Samsung Internet",
        "mensajes" to "Messages",
        "messages" to "Messages",
        "mensajes de samsung" to "Messages",
        "samsung messages" to "Messages",
        "google maps" to "Maps",
        "maps" to "Maps",
        "mapas" to "Maps",
        "galería" to "Gallery",
        "galeria" to "Gallery",
        "gallery" to "Gallery",
        "ajustes" to "Settings",
        "configuración" to "Settings",
        "configuracion" to "Settings",
        "settings" to "Settings",
        "calendario" to "Calendar",
        "calendar" to "Calendar",
        "x" to "X",
        "twitter" to "X",
        "correo" to "Email",
        "email" to "Email",
        "launcher" to "Home screen",
        "one ui home" to "Home screen",
        "pantalla de inicio" to "Home screen",
    )

    fun normalize(raw: String?): String? {
        val name = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return aliases[name.lowercase()] ?: name
    }
}
