package dev.martinvergara.capturas

import dev.martinvergara.capturas.index.DateRange
import dev.martinvergara.capturas.index.DateWords
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.SearchQuery
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DateWordsTest {
    private val today = LocalDate.of(2026, 12, 28) // a Monday

    private fun find(text: String) = DateWords.find(text, today)
    private fun range(from: String, until: String, rest: String) = DateRange(LocalDate.parse(from), LocalDate.parse(until), rest)

    @Test
    fun daysAndWeeksInBothLanguages() {
        assertEquals(range("2026-12-27", "2026-12-27", "recibo"), find("recibo de ayer"))
        assertEquals(range("2026-12-27", "2026-12-27", "receipt"), find("receipt yesterday"))
        assertEquals(range("2026-12-26", "2026-12-26", ""), find("antes de ayer"))
        assertEquals(range("2026-12-21", "2026-12-27", "boleta"), find("boleta la semana pasada"))
        assertEquals(range("2026-12-21", "2026-12-27", "wifi"), find("wifi last week"))
        assertEquals(range("2026-11-01", "2026-11-30", ""), find("mes pasado"))
        assertEquals(range("2025-01-01", "2025-12-31", "vuelo"), find("vuelo el año pasado"))
    }

    @Test
    fun monthsAreTheLastOneThatStarted() {
        assertEquals(range("2026-12-01", "2026-12-31", "recibos"), find("recibos de diciembre"))
        assertEquals(range("2026-03-01", "2026-03-31", ""), find("March"))
        assertEquals(range("2024-02-01", "2024-02-29", "pasajes"), find("pasajes febrero de 2024"))
        assertEquals(LocalDate.of(2025, 12, 1), DateWords.find("december", LocalDate.of(2026, 3, 1))!!.from)
    }

    @Test
    fun otherWordsAreLeftAlone() {
        listOf("mar", "hoyuelo", "mayonesa", "todayish", "recibo 2024", "").forEach { assertNull(it, find(it)) }
    }

    @Test
    fun searchUsesTheDatesAndTheRestOfTheWords() {
        val sql = SearchQuery.build(SearchFilter("recibo ayer"), today, ZoneOffset.UTC).thumbs().sql
        assertTrue(sql, "dateTaken >= ?" in sql && "MATCH" in sql)
        val plain = SearchQuery.build(SearchFilter("recibo ayer", dateWords = false), today, ZoneOffset.UTC).thumbs().sql
        assertTrue(plain, "dateTaken >= ?" !in plain)
    }
}
