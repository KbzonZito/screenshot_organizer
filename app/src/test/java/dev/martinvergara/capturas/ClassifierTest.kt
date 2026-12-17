package dev.martinvergara.capturas

import dev.martinvergara.capturas.analysis.Classifier
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.Signals
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.model.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassifierTest {
    private fun classify(
        text: String,
        app: String? = null,
        found: List<FoundType> = emptyList(),
        labels: List<String> = emptyList(),
        rules: List<Rule> = emptyList(),
    ) = Classifier.classify(Signals(app, text, labels, found, text.lines().size), rules)

    @Test
    fun receiptFromBankApp() {
        val v = classify("Transferencia exitosa\nMonto $25.000\nComprobante N° 123", app = "Mercado Pago", found = listOf(FoundType.Money))
        assertEquals(Category.Receipt.key, v.category)
        assertTrue(v.confidence > 0.5f)
    }

    @Test
    fun chatWithTimes() {
        val text = (1..8).joinToString("\n") { "Hola qué tal 10:0$it" }
        assertEquals(Category.Chat.key, classify(text, app = "WhatsApp").category)
    }

    @Test
    fun codeBySymbols() {
        val text = "fun main() {\n  val x = listOf(1, 2)\n  println(x.map { it * 2 })\n}"
        assertEquals(Category.Code.key, classify(text).category)
    }

    @Test
    fun placeFromMaps() {
        assertEquals(Category.Place.key, classify("Av. Providencia 1234\n12 min (3,4 km)", app = "Maps", found = listOf(FoundType.Place)).category)
    }

    @Test
    fun memeWithLittleText() {
        assertEquals(Category.Meme.key, classify("when the code works", app = "Instagram", labels = listOf("Smile", "Fun")).category)
    }

    @Test
    fun nothingClearIsOther() {
        assertEquals(Category.Other.key, classify("Ajustes\nBrillo").category)
    }

    @Test
    fun userRulesWin() {
        val rule = Rule(field = "app", value = "whatsapp", category = "c:3")
        val v = classify("Total $5.000", app = "WhatsApp", found = listOf(FoundType.Money), rules = listOf(rule))
        assertEquals("c:3", v.category)
        assertTrue(v.byRule)
    }

    @Test
    fun textRulesIgnoreAccents() {
        val rule = Rule(field = "text", value = "Número de seguimiento", category = "c:9")
        assertEquals("c:9", classify("Tu numero de seguimiento es 123", rules = listOf(rule)).category)
    }

    @Test
    fun concertSeenInABrowserIsAnEvent() {
        val v = classify(
            app = "Chrome",
            text = "Concierto Los Bunkers\nViernes 19 de diciembre, 21:00\nTeatro Caupolicán\nAv. San Diego 850, Santiago\n" +
                "Entradas: https://www.puntoticket.com/losbunkers\nValor: \$35.000",
            found = listOf(FoundType.Date, FoundType.Place, FoundType.Link, FoundType.Money),
        )
        assertEquals(Category.Event.key, v.category)
    }

    @Test
    fun meetingInviteIsAnEvent() {
        val v = classify(
            app = "Chrome",
            text = "Reunión de equipo\nLunes 22 de diciembre, 10:30\nLink: https://meet.example.com/abc-defg",
            found = listOf(FoundType.Date, FoundType.Link),
        )
        assertEquals(Category.Event.key, v.category)
    }

    @Test
    fun articleInABrowserStaysWeb() {
        val v = classify(
            app = "Chrome",
            text = "Cómo cuidar plantas en invierno\nLeer más\nhttps://www.example.com/plantas",
            found = listOf(FoundType.Link),
        )
        assertEquals(Category.Web.key, v.category)
    }
}
