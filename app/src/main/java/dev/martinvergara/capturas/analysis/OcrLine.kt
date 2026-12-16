package dev.martinvergara.capturas.analysis

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

/** One line of recognized text, with its box in 0..1 coordinates of the image. */
@Serializable
data class OcrLine(val text: String, val l: Float, val t: Float, val r: Float, val b: Float)

object OcrLines {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(lines: List<OcrLine>): String = json.encodeToString(lines)

    fun decode(raw: String): List<OcrLine> =
        if (raw.isBlank()) emptyList() else runCatching { json.decodeFromString<List<OcrLine>>(raw) }.getOrDefault(emptyList())

    /** Lines that contain every term, compared without accents or case, as search does. */
    fun matching(lines: List<OcrLine>, terms: List<String>): List<OcrLine> {
        val wanted = terms.map(::fold).filter { it.isNotBlank() }
        if (wanted.isEmpty()) return emptyList()
        return lines.filter { line -> val f = fold(line.text); wanted.any { f.contains(it) } }
    }
}

/** Lowercase without diacritics: "Dirección" → "direccion". */
fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
