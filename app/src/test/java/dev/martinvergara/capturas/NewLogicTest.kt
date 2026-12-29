package dev.martinvergara.capturas

import dev.martinvergara.capturas.actions.Albums
import dev.martinvergara.capturas.actions.NoteTemplate
import dev.martinvergara.capturas.actions.Stitch
import dev.martinvergara.capturas.actions.WeeklyNote
import dev.martinvergara.capturas.ai.AiReader
import dev.martinvergara.capturas.ai.AskTheBox
import dev.martinvergara.capturas.analysis.Extractors
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.analysis.TitleGuess
import dev.martinvergara.capturas.work.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewLogicTest {
    private val now = LocalDateTime.of(2026, 12, 29, 12, 0)
    private fun found(text: String, type: FoundType) = Extractors.all(text, now, ZoneOffset.UTC).filter { it.type == type }

    @Test
    fun trackingNumbers() {
        fun one(text: String) = found(text, FoundType.Tracking).single().value
        assertEquals("1Z999AA10123456784", one("UPS 1Z999AA10123456784 in transit"))
        assertEquals("RR123456785CL", one("Tu envío RR123456785CL va en camino"))
        assertEquals("7489234567890123", one("Número de seguimiento: 7489234567890123"))
        assertEquals("990012345678", one("Tracking number\n990012345678"))
        assertTrue(found("Tracking your progress every day", FoundType.Tracking).isEmpty())
        assertTrue(found("Total 1234567890 pesos", FoundType.Tracking).isEmpty())
        // Not also a phone to call
        assertTrue(found("Número de seguimiento: 990012345678", FoundType.Phone).isEmpty())
    }

    @Test
    fun coupons() {
        val c = found("20% de descuento con el código VERANO20. Válido hasta el 15/01/2027", FoundType.Coupon).single()
        assertEquals("VERANO20", c.value)
        assertEquals(LocalDate.of(2027, 1, 15).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), c.at)
        assertEquals("SAVE10", found("Get 10% off! Use code: SAVE10", FoundType.Coupon).single().value)
        assertEquals("BIENVENIDA", found("Cupón: BIENVENIDA 15% en tu compra", FoundType.Coupon).single().value)
        assertTrue(found("Tu código de verificación es A48291", FoundType.Coupon).isEmpty())
        assertTrue(found("El código fuente DEL proyecto", FoundType.Coupon).isEmpty())
        assertTrue(found("Usa el código 482913 y gana descuento", FoundType.Coupon).isEmpty())
    }

    @Test
    fun couponReminderComesTheDayBefore() {
        assertEquals(LocalDateTime.of(2027, 1, 14, 10, 0), Reminders.dayBefore(LocalDateTime.of(2027, 1, 15, 0, 0), now))
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 0), Reminders.dayBefore(LocalDateTime.of(2026, 12, 30, 0, 0), now))
        assertNull(Reminders.dayBefore(LocalDateTime.of(2026, 12, 1, 0, 0), now))
    }

    @Test
    fun templateFillsAndDropsEmptyLines() {
        val t = "category: \"{{categoria}}\"\n# {{title}}\nSource: {{app}}\n{{links}}\n{{other}}\nend"
        val out = NoteTemplate.render(t, mapOf("category" to "a \"b\"", "title" to "Hola", "app" to "", "links" to ""))
        assertEquals("category: \"a 'b'\"\n# Hola\n{{other}}\nend\n", out)
    }

    @Test
    fun weeklyNote() {
        assertEquals("2026-W53", WeeklyNote.key(LocalDate.of(2026, 12, 29)))
        val day = LocalDate.of(2026, 12, 22)
        val md = WeeklyNote.markdown("Week", "2026-W52", "screenshot", listOf(
            WeeklyNote.Line("Recipe", day, "Pan [fácil]", "Chrome", "https://example.com"), WeeklyNote.Line("Chat", day, "Hola", null, null),
        ))
        assertTrue(md.indexOf("## Chat (1)") < md.indexOf("## Recipe (1)"))
        assertTrue("- 2026-12-22 · [Pan \\[fácil\\]](https://example.com) — Chrome" in md)
    }

    @Test
    fun titleIsTheBiggestText() {
        val lines = listOf(
            OcrLine("12:30", 0f, 0.01f, 0.2f, 0.03f), OcrLine("example.com", 0f, 0.07f, 0.4f, 0.085f),
            OcrLine("Cómo hacer pan en", 0f, 0.15f, 0.9f, 0.185f), OcrLine("casa sin horno", 0f, 0.19f, 0.8f, 0.225f),
            OcrLine("Por Ana, hace tres días en la cocina", 0f, 0.25f, 0.9f, 0.265f),
        )
        assertEquals("Cómo hacer pan en casa sin horno", TitleGuess.from(lines))
        assertNull(TitleGuess.from(listOf(OcrLine("4242", 0f, 0.3f, 1f, 0.5f))))
    }

    // --- Joining: a long page, seen through a window with fixed bars

    private val width = 96
    private fun page(height: Int, seed: Int) = Array(height) { y ->
        val r = Random(seed * 100_003 + y / 3)
        // Blank between paragraphs, like a real page
        if (y / 3 % 7 < 2) IntArray(width) { 0xFFFFFF } else IntArray(width) { r.nextInt(256) * 0x010101 }
    }

    private fun screen(page: Array<IntArray>, scroll: Int, minute: Int): Array<IntArray> {
        val bar = page(60, 7)
        val out = Array(600) { y -> if (y < 60) bar[y].copyOf() else if (y >= 540) bar[y - 540].copyOf() else page[scroll + y - 60] }
        for (y in 20..24) for (x in 0 until 30) out[y][x] = minute * 0x0A0A0A
        return out
    }

    private fun rows(s: Array<IntArray>) = Stitch.rows(width, s.size) { y, into -> s[y].copyInto(into) }

    private fun joined(screens: List<Array<IntArray>>, plan: Stitch.Plan) = plan.pieces.flatMap { p -> screens[p.image].slice(p.from until p.to) }

    @Test
    fun joinsAPageScrolledDownOrUp() {
        val page = page(2000, 1)
        val down = listOf(0, 310, 700).mapIndexed { i, at -> screen(page, at, i + 1) }
        listOf(down, down.reversed()).forEach { screens ->
            val plan = Stitch.plan(screens.map(::rows))
            assertEquals(0, plan.gaps)
            val out = joined(screens, plan)
            // Top bar, everything seen once and in order, bottom bar
            assertEquals(60 + 700 + 480 + 60, out.size)
            for (y in 0 until 700 + 480) assertTrue("row $y", out[60 + y].contentEquals(page[y]))
        }
    }

    @Test
    fun unrelatedScreensGoOneBelowTheOther() {
        val screens = listOf(screen(page(600, 2), 0, 1), screen(page(600, 3), 0, 2))
        val plan = Stitch.plan(screens.map(::rows))
        assertEquals(1, plan.gaps)
        assertEquals(1200, plan.height)
    }

    @Test
    fun questionsBecomeWords() {
        assertEquals(listOf("luz"), AskTheBox.words("¿Cuánto pagué de luz?").filter { it != "pague" })
        assertEquals(listOf("vuelo", "madrid"), AskTheBox.words("what flights… vuelos a Madrid").filter { it != "flight" })
    }

    @Test
    fun momentsFromTheAi() {
        assertEquals(LocalDateTime.of(2027, 1, 5, 18, 30) to false, AiReader.moment("2027-01-05T18:30"))
        assertEquals(LocalDateTime.of(2027, 1, 5, 0, 0) to true, AiReader.moment("2027-01-05"))
        assertNull(AiReader.moment("soon"))
        assertEquals("Viaje 2026", Albums.clean(" ../Viaje:2026 ").trim())
    }
}
