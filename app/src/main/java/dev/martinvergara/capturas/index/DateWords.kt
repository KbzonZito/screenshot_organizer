package dev.martinvergara.capturas.index

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Days a search asks for in words, and the words left to look for. [until] is included. */
data class DateRange(val from: LocalDate, val until: LocalDate, val rest: String)

/**
 * "yesterday", "last week", "in december 2025", in English and Spanish. Only full month names
 * count: "mar" or "ago" are too often something else.
 */
object DateWords {
    private val months = listOf(
        "enero|january", "febrero|february", "marzo|march", "abril|april", "mayo|may", "junio|june", "julio|july",
        "agosto|august", "septiembre|setiembre|september", "octubre|october", "noviembre|november", "diciembre|december",
    )
    private const val LEAD = """(?:(?:de|del|en|in|from|of|on)\s+)?"""
    private const val END = """(?![\p{L}\p{N}])"""
    private const val START = """(?<![\p{L}\p{N}])"""

    private val phrases: List<Pair<Regex, (LocalDate) -> Pair<LocalDate, LocalDate>>> = listOf(
        phrase("antes\\s+de\\s+ayer|anteayer|antier") { it.minusDays(2) to it.minusDays(2) },
        phrase("hoy|today") { it to it },
        phrase("ayer|yesterday") { it.minusDays(1) to it.minusDays(1) },
        phrase("(?:la\\s+)?semana\\s+pasada|last\\s+week") { monday(it).minusWeeks(1).let { m -> m to m.plusDays(6) } },
        phrase("esta\\s+semana|this\\s+week") { monday(it) to it },
        phrase("(?:el\\s+)?mes\\s+pasado|last\\s+month") { YearMonth.from(it).minusMonths(1).let { m -> m.atDay(1) to m.atEndOfMonth() } },
        phrase("este\\s+mes|this\\s+month") { it.withDayOfMonth(1) to it },
        phrase("(?:el\\s+)?año\\s+pasado|last\\s+year") { it.minusYears(1).let { y -> y.withDayOfYear(1) to y.with(TemporalAdjusters.lastDayOfYear()) } },
        phrase("este\\s+año|this\\s+year") { it.withDayOfYear(1) to it },
    )
    private val month = Regex("(?i)$START$LEAD(${months.joinToString("|")})(?:\\s+(?:de\\s+|del\\s+|of\\s+)?(20\\d{2}))?$END")

    fun find(text: String, today: LocalDate): DateRange? {
        for ((regex, range) in phrases) {
            val m = regex.find(text) ?: continue
            val (from, until) = range(today)
            return DateRange(from, until, rest(text, m.range))
        }
        val m = month.find(text) ?: return null
        val number = months.indexOfFirst { m.groupValues[1].lowercase() in it.split('|') } + 1
        // Without a year: the last one that already started, since screenshots are always in the past
        val year = m.groupValues[2].toIntOrNull() ?: if (number > today.monthValue) today.year - 1 else today.year
        val ym = YearMonth.of(year, number)
        return DateRange(ym.atDay(1), ym.atEndOfMonth(), rest(text, m.range))
    }

    private fun phrase(words: String, range: (LocalDate) -> Pair<LocalDate, LocalDate>) = Regex("(?i)$START$LEAD(?:$words)$END") to range

    private fun monday(day: LocalDate) = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun rest(text: String, found: IntRange) = text.removeRange(found).replace(Regex("\\s+"), " ").trim()
}
