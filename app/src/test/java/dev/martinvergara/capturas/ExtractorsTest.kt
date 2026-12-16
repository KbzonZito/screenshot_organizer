package dev.martinvergara.capturas

import dev.martinvergara.capturas.analysis.Dates
import dev.martinvergara.capturas.analysis.Extractors
import dev.martinvergara.capturas.analysis.FoundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ExtractorsTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val ref = LocalDateTime.of(2026, 12, 15, 19, 46)

    private fun dates(text: String) = Dates.find(text, ref, zone).map {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(it.at!!), zone) to it.allDay
    }

    @Test
    fun linksWithAndWithoutScheme() {
        val found = Extractors.links("Mira https://example.com/a?b=1, también www.github.com y bookloft.app.")
        assertEquals(listOf("https://example.com/a?b=1", "https://www.github.com", "https://bookloft.app"), found.map { it.value })
    }

    @Test
    fun versionNumbersAndFileNamesAreNotLinks() {
        assertTrue(Extractors.links("versión 1.2.3 del archivo foto.jpg").isEmpty())
    }

    @Test
    fun emailsAreNotLinks() {
        val all = Extractors.all("Escríbeme a ana.perez@correo.cl", ref, zone)
        assertEquals(listOf(FoundType.Email), all.map { it.type })
    }

    @Test
    fun phonesOnlyWhenClear() {
        assertEquals(listOf("+56912345678"), Extractors.phones("Llámame al +56 9 1234 5678").map { it.value })
        assertEquals(listOf("912345678"), Extractors.phones("cel 9 1234 5678").map { it.value })
        assertTrue(Extractors.phones("Pedido N° 123456789012").isEmpty())
    }

    @Test
    fun money() {
        assertEquals(listOf("$12.990", "USD 45.50"), Extractors.money("Total $12.990 y USD 45.50").map { it.value })
    }

    @Test
    fun placesInSpanishAndEnglish() {
        assertEquals("Av. Providencia 1234, Santiago", Extractors.places("Nos vemos en Av. Providencia 1234, Santiago").single().value)
        assertEquals("221 Baker Street", Extractors.places("at 221 Baker Street").single().value)
    }

    @Test
    fun numericDatesAreDayFirst() {
        assertEquals(LocalDateTime.of(2026, 3, 4, 0, 0) to true, dates("Vence el 04/03/2026").single())
        assertEquals(LocalDateTime.of(2026, 12, 25, 0, 0) to true, dates("12/25/26").single())
    }

    @Test
    fun spanishDayMonthWithTime() {
        assertEquals(LocalDateTime.of(2026, 12, 20, 17, 30) to false, dates("el 20 de diciembre a las 17:30").single())
        assertEquals(LocalDateTime.of(2026, 12, 20, 21, 0) to false, dates("20 dic 9 pm").single())
    }

    @Test
    fun missingYearLeansToTheFuture() {
        assertEquals(LocalDateTime.of(2027, 1, 10, 0, 0) to true, dates("10 de enero").single())
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 0) to true, dates("30 nov").single())
    }

    @Test
    fun englishMonthDay() {
        assertEquals(LocalDateTime.of(2027, 1, 5, 15, 0) to false, dates("Jan 5, 2027 at 3:00 PM").single())
    }

    @Test
    fun relativeWords() {
        assertEquals(LocalDateTime.of(2026, 12, 16, 10, 0) to false, dates("mañana a las 10:00").single())
        assertEquals(LocalDateTime.of(2026, 12, 15, 21, 0) to false, dates("today 9pm").single())
        assertEquals(LocalDateTime.of(2026, 12, 18, 20, 0) to false, dates("el viernes a las 20:00").single())
    }

    @Test
    fun bareTimesAndMorningAreIgnored() {
        assertTrue(dates("17:45 ✓✓").isEmpty())
        assertTrue(dates("por la mañana").isEmpty())
    }

    @Test
    fun isoDates() {
        assertEquals(LocalDateTime.of(2026, 12, 31, 23, 59) to false, dates("deadline: 2026-12-31 23:59").single())
    }
}
