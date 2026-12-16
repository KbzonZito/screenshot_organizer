package dev.martinvergara.capturas

import dev.martinvergara.capturas.media.AppAliases
import dev.martinvergara.capturas.media.ScreenshotNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ScreenshotNameTest {
    private val dec15 = LocalDateTime.of(2026, 12, 15, 19, 46, 0)

    @Test
    fun oneUiWithApp() {
        val n = ScreenshotNames.parse("Screenshot_20261215_194600_WhatsApp.jpg")
        assertEquals(dec15, n.takenAt)
        assertEquals("WhatsApp", n.app)
    }

    @Test
    fun oneUiAppWithSpacesAndUnderscores() {
        assertEquals("Samsung Internet", ScreenshotNames.parse("Screenshot_20261215_194600_Samsung Internet.jpg").app)
        assertEquals("Mercado Pago", ScreenshotNames.parse("Screenshot_20261215_194600_Mercado_Pago.jpg").app)
    }

    @Test
    fun copiesKeepTheApp() {
        assertEquals("Chrome", ScreenshotNames.parse("Screenshot_20261215_194600_Chrome(1).jpg").app)
        assertEquals("Chrome", ScreenshotNames.parse("Screenshot_20261215_194600_Chrome~2.jpg").app)
    }

    @Test
    fun pixelWithAndWithoutApp() {
        val plain = ScreenshotNames.parse("Screenshot_20261215-194600.png")
        assertEquals(dec15, plain.takenAt)
        assertNull(plain.app)
        assertEquals("Chrome", ScreenshotNames.parse("Screenshot_20261215-194600_Chrome.png").app)
    }

    @Test
    fun millisecondsAreIgnored() {
        assertEquals(dec15, ScreenshotNames.parse("Screenshot_20261215-194600123.png").takenAt)
    }

    @Test
    fun otherNamesGiveNothing() {
        val n = ScreenshotNames.parse("IMG_20261215_194600.jpg")
        assertNull(n.takenAt)
        assertNull(n.app)
    }

    @Test
    fun invalidDateGivesNoDateButKeepsApp() {
        val n = ScreenshotNames.parse("Screenshot_20261345_194600_Chrome.jpg")
        assertNull(n.takenAt)
        assertEquals("Chrome", n.app)
    }

    @Test
    fun aliasesFoldLanguages() {
        assertEquals("Messages", AppAliases.normalize("Mensajes"))
        assertEquals("Samsung Internet", AppAliases.normalize("Internet"))
        assertEquals("WhatsApp", AppAliases.normalize("WhatsApp"))
        assertNull(AppAliases.normalize("  "))
    }
}
