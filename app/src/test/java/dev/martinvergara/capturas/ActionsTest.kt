package dev.martinvergara.capturas

import dev.martinvergara.capturas.analysis.WifiCode
import dev.martinvergara.capturas.ui.review.Verdict
import dev.martinvergara.capturas.ui.review.verdictFor
import dev.martinvergara.capturas.work.BackupWorker
import dev.martinvergara.capturas.work.Reminders
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionsTest {
    @Test
    fun wifiCodes() {
        assertEquals(WifiCode("Casa", "clave123", "WPA", false), WifiCode.parse("WIFI:T:WPA;S:Casa;P:clave123;;"))
        assertEquals(WifiCode("a;b:c", "x\\y", "WPA", true), WifiCode.parse("WIFI:S:a\\;b\\:c;T:WPA;P:x\\\\y;H:true;;"))
        assertEquals(null, WifiCode.parse("WIFI:S:Libre;T:nopass;;")!!.password)
        assertNull(WifiCode.parse("https://example.com"))
        assertNull(WifiCode.parse("WIFI:T:WPA;;"))
    }

    @Test
    fun cardsGoWhereTheyAreThrown() {
        assertEquals(Verdict.Keep, verdictFor(300f, -50f, 200f))
        assertEquals(Verdict.Trash, verdictFor(-300f, 40f, 200f))
        assertEquals(Verdict.Temporary, verdictFor(100f, -300f, 200f))
        assertEquals(Verdict.Keep, verdictFor(350f, -300f, 200f))
        assertNull(verdictFor(120f, -150f, 200f))
        // Down is nothing
        assertNull(verdictFor(0f, 500f, 200f))
    }

    @Test
    fun reminderPresets() {
        val saturday = LocalDateTime.of(2026, 12, 26, 20, 0)
        val presets = Reminders.presets(saturday)
        assertFalse(Reminders.Preset.Tonight in presets)
        assertEquals(LocalDateTime.of(2027, 1, 2, 10, 0), presets[Reminders.Preset.Saturday])
        assertEquals(LocalDateTime.of(2026, 12, 26, 20, 0), Reminders.presets(saturday.withHour(9))[Reminders.Preset.Tonight])
        assertTrue(presets.values.all { it.isAfter(saturday) })
    }

    @Test
    fun remindersForADateComeBeforeIt() {
        val now = LocalDateTime.of(2026, 12, 28, 12, 0)
        assertEquals(LocalDateTime.of(2026, 12, 30, 16, 0), Reminders.before(LocalDateTime.of(2026, 12, 30, 18, 0), false, now))
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 0), Reminders.before(LocalDateTime.of(2026, 12, 30, 0, 0), true, now))
        assertNull(Reminders.before(now.plusHours(1), false, now))
    }

    @Test
    fun onlyItsOwnOldBackupsAreDeleted() {
        val names = listOf("shoebox-backup.json", "foto.png", "shoebox-auto-2026-12-01.json", "shoebox-auto-2026-12-08.json",
            "shoebox-auto-2026-12-15.json", "shoebox-auto-2026-12-22.json", "shoebox-auto-2026-12-29.json", "shoebox-auto-notes.json")
        assertEquals(listOf("shoebox-auto-2026-12-01.json"), BackupWorker.old(names))
    }

    @Test
    fun crashReportsCarryNoMessages() {
        val trace = CrashLog.trace(IllegalStateException("secret text", RuntimeException("/storage/me/file.png")))
        assertFalse("secret" in trace || "storage" in trace)
        assertTrue("IllegalStateException" in trace && "Caused by" in trace)
    }
}
