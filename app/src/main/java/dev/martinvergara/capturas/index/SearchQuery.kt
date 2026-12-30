package dev.martinvergara.capturas.index

import dev.martinvergara.capturas.analysis.fold
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the user is looking for: words plus filters. */
@Serializable
data class SearchFilter(
    val text: String = "",
    val category: String? = null,
    val app: String? = null,
    val keep: Int? = null,
    val hasLink: Boolean = false,
    val hasDate: Boolean = false,
    val hasPlace: Boolean = false,
    /** An amount, a tracking number or a coupon ([dev.martinvergara.capturas.analysis.FoundType] name). */
    val found: String? = null,
    /** Inclusive epoch millis range on dateTaken. */
    val from: Long? = null,
    val until: Long? = null,
    /** Whole-word matches first, instead of newest first. Only means something with [text]. */
    val bestFirst: Boolean = false,
    /** Understand "yesterday" or "in december" as a date instead of words to find (see [DateWords]). */
    val dateWords: Boolean = true,
) {
    val isEmpty get() = text.isBlank() && category == null && app == null && keep == null && !hasLink && !hasDate && !hasPlace && found == null && from == null && until == null

    fun encode(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String): SearchFilter? = runCatching { json.decodeFromString<SearchFilter>(raw) }.getOrNull()
    }
}

object SearchQuery {
    /**
     * FTS expression: every word must appear, each as a prefix ("recib" finds "recibo").
     * Accents are folded here and by the table's tokenizer, so "direccion" finds "Dirección".
     */
    fun match(text: String): String? = words(text)?.joinToString(" ") { "$it*" }

    /** Same words, but whole. Quoted, so that a typed "OR" stays a word and not an operator. */
    fun matchWhole(text: String): String? = words(text)?.joinToString(" ") { "\"$it\"" }

    /** Any of the words, for questions: how many each screenshot has is counted afterwards. */
    fun matchAny(words: List<String>): String? = words.takeIf { it.isNotEmpty() }?.joinToString(" OR ") { "$it*" }

    private fun words(text: String): List<String>? =
        fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }

    fun build(filter: SearchFilter, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): ThumbQuery {
        val dates = if (filter.dateWords) DateWords.find(filter.text, today) else null
        // A range picked by hand wins over the words
        val f = if (dates == null) filter else filter.copy(
            text = dates.rest,
            from = filter.from ?: dates.from.atStartOfDay(zone).toInstant().toEpochMilli(),
            until = filter.until ?: (dates.until.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1),
        )
        val where = ArrayList<String>()
        val args = ArrayList<Any>()
        match(f.text)?.let {
            where += "id IN (SELECT rowid FROM screenshots_fts WHERE screenshots_fts MATCH ?)"
            args += it
        }
        f.category?.let { where += "category = ?"; args += it }
        f.app?.let { where += "sourceApp = ?"; args += it }
        f.keep?.let { where += "keepState = ?"; args += it }
        if (f.hasLink) where += "hasLink = 1"
        if (f.hasDate) where += "hasDate = 1"
        if (f.hasPlace) where += "hasPlace = 1"
        f.found?.let { where += "id IN (SELECT screenshotId FROM found WHERE type = ?)"; args += it }
        f.from?.let { where += "dateTaken >= ?"; args += it }
        f.until?.let { where += "dateTaken <= ?"; args += it }
        val whole = if (f.bestFirst) matchWhole(f.text) else null
        val condition = where.joinToString(" AND ").ifEmpty { null }
        if (whole == null) return ThumbQuery(condition, args)
        return ThumbQuery(
            condition, args,
            order = "(id IN (SELECT rowid FROM screenshots_fts WHERE screenshots_fts MATCH ?)) DESC, ${ThumbQuery.BY_DATE}",
            orderArgs = listOf(whole),
        )
    }
}
