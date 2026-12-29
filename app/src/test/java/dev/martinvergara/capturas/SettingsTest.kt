package dev.martinvergara.capturas

import dev.martinvergara.capturas.settings.Hand
import dev.martinvergara.capturas.settings.ThemeMode
import dev.martinvergara.capturas.settings.toEnum
import dev.martinvergara.capturas.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test
    fun storedNamesRoundTrip() {
        ThemeMode.entries.forEach { assertEquals(it, it.name.toEnum(ThemeMode.System)) }
        Hand.entries.forEach { assertEquals(it, it.name.toEnum(Hand.Right)) }
    }

    @Test
    fun unknownOrMissingNamesFallBack() {
        assertEquals(Hand.Right, "Both".toEnum(Hand.Right))
        assertEquals(ThemeMode.Dark, null.toEnum(ThemeMode.Dark))
    }

    @Test
    fun homeIsTheFirstTab() {
        // Back from any other tab returns here, and it is what opens first
        assertEquals(Tab.Home, Tab.entries.first())
    }
}
