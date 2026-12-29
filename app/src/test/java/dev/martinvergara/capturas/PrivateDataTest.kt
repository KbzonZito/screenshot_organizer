package dev.martinvergara.capturas

import dev.martinvergara.capturas.ai.AiApps
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.analysis.Sensitive
import dev.martinvergara.capturas.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is covered before sharing or sending. All numbers are made up or published for tests. */
class PrivateDataTest {
    private fun masked(text: String, secret: String) = assertFalse("$secret in: ${Sensitive.mask(text)}", secret in Sensitive.mask(text))

    @Test
    fun cardsPasswordsAndCodesAreCovered() {
        masked("Visa 4242 4242 4242 4242 vence 12/30", "4242 4242")
        masked("Card 5555-5555-5555-4444", "5555-4444")
        masked("IBAN ES91 2100 0418 4502 0005 1332", "0418")
        masked("Cuenta corriente N° 00-123-45678-9", "45678")
        masked("Contraseña: perrito.azul", "perrito.azul")
        masked("Password\nHunter2!x", "Hunter2!x")
        masked("Tu código de verificación es 482913", "482913")
        masked("482 913 is your verification code", "482 913")
        masked("PIN: 9041", "9041")
        masked("clave de acceso 77120", "77120")
        masked("token=ghp_abcdefghijklmnop1234", "abcdefghijklmnop")
        masked("G-482913 is your Google verification code", "482913")
    }

    @Test
    fun ordinaryTextIsLeftAlone() {
        listOf(
            "Total $ 12.990 el 14/12/2026 a las 18:30", "Your password must be long", "Seguimiento: 7489234567890123",
            "Reunión mañana en Av. Providencia 1234", "Los códigos postales de 1990",
        ).forEach { assertEquals(it, Sensitive.mask(it)) }
        // Part of what the AI reads, so they stay; when sharing they are covered
        val contact = "Escríbeme a ana@example.com o al +56 9 5555 0100"
        assertEquals(contact, Sensitive.mask(contact))
        assertEquals(setOf(Sensitive.Kind.Email, Sensitive.Kind.Phone), Sensitive.find(contact).map { it.kind }.toSet())
    }

    @Test
    fun boxesCoverOnlyTheValue() {
        val line = OcrLine("Contraseña: perrito99", 0.1f, 0.2f, 0.9f, 0.22f)
        val box = Sensitive.boxes(listOf(line)).single()
        assertTrue(box.l > 0.4f && box.l < 0.56f)
        assertEquals(0.9f, box.r)
        // The value under its label
        val below = Sensitive.boxes(listOf(OcrLine("Contraseña", 0.1f, 0.1f, 0.4f, 0.12f), OcrLine("perrito99", 0.1f, 0.13f, 0.4f, 0.15f)))
        assertEquals(0.13f, below.single().t)
    }

    @Test
    fun banksAndPasswordManagersStartBlocked() {
        listOf("Banco de Chile", "Santander", "BancoEstado", "PayPal", "Mercado Pago", "Bitwarden", "1Password", "Google Authenticator", "Bank of America", "Nubank", "Google Wallet")
            .forEach { assertTrue(it, AiApps.byDefault(it)) }
        listOf("WhatsApp", "Instagram", "Chrome", "Google Maps", "Marking", "Nuevo Diario").forEach { assertFalse(it, AiApps.byDefault(it)) }
        var s = AppSettings()
        s = AiApps.set(s, "PayPal", false)
        s = AiApps.set(s, "WhatsApp", true)
        assertFalse(AiApps.isBlocked("PayPal", s))
        assertTrue(AiApps.isBlocked("WhatsApp", s))
        assertEquals(AppSettings(), AiApps.set(AiApps.set(s, "PayPal", true), "WhatsApp", false))
    }
}
