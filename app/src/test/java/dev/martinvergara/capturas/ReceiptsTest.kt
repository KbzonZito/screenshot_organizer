package dev.martinvergara.capturas

import dev.martinvergara.capturas.actions.Expenses
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.analysis.Receipts
import dev.martinvergara.capturas.index.Expense
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptsTest {
    /** One line under the other, unless a line is given as "left | right". */
    private fun lines(vararg text: String) = text.flatMapIndexed { i, row ->
        val top = 0.05f + i * 0.04f
        row.split(" | ").mapIndexed { col, t -> OcrLine(t, 0.05f + col * 0.6f, top, 0.35f + col * 0.6f, top + 0.02f) }
    }

    @Test
    fun totalBesideItsLabel() {
        val r = Receipts.read(lines("Café Central", "Boleta N° 1234", "Subtotal | $10.000", "Propina | $1.000", "TOTAL | $11.000"), null)!!
        assertEquals(Receipts.Reading("Café Central", 1_100_000, "$"), r)
    }

    @Test
    fun totalInTheSameLineOrBelow() {
        assertEquals(1_250L, Receipts.read(lines("Blue Bottle", "Total USD 12.50"), null)!!.cents)
        assertEquals("USD", Receipts.read(lines("Blue Bottle", "Total USD 12.50"), null)!!.currency)
        assertEquals(4_599_000L, Receipts.read(lines("Transferencia exitosa", "Monto", "$45.990"), "Banco")!!.cents)
    }

    @Test
    fun withoutATotalTheLargestAmountWithCurrency() {
        val r = Receipts.read(lines("Ferretería Sur", "Clavos $1.990", "Martillo $8.490", "Código 99999999"), null)!!
        assertEquals(849_000L, r.cents)
        assertNull(Receipts.read(lines("Hola", "Nos vemos a las 18:30"), null))
    }

    @Test
    fun amountsInBothStyles() {
        assertEquals(1_299_000L, Receipts.cents("12.990"))
        assertEquals(1_299_000L, Receipts.cents("12,990"))
        assertEquals(123_450L, Receipts.cents("1.234,50"))
        assertEquals(123_450L, Receipts.cents("1,234.5"))
        assertNull(Receipts.cents("abc"))
    }

    @Test
    fun dateOfTheReceiptOnlyWhenItMakesSense() {
        val day = 24 * 60 * 60 * 1000L
        val taken = 400 * day
        fun at(vararg dates: Long) = Receipts.expense(1, lines("Kiosko", "Total $500"), null, taken, dates.toList())!!.at
        assertEquals(taken - 2 * day, at(taken - 2 * day))
        assertEquals(taken, at(taken + 30 * day))
        assertEquals(taken, at())
    }

    @Test
    fun csvIsSafeForSpreadsheets() {
        val at = LocalDate.of(2026, 12, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val csv = Expenses.csv(listOf(Expense(1, "Bar \"Uno\", Ltda", 1_250, "USD", at), Expense(2, "=HYPERLINK(1)", 100, "$", at)), ZoneOffset.UTC)
        assertEquals("date,merchant,amount,currency\r\n2026-12-01,\"Bar \"\"Uno\"\", Ltda\",12.50,\"USD\"\r\n2026-12-01,\"'=HYPERLINK(1)\",1.00,\"$\"\r\n", csv)
    }

    @Test
    fun amountsAreShownWithoutUselessDecimals() {
        assertEquals("$12,990", Expenses.format(1_299_000, "$", Locale.US))
        assertEquals("USD 12.50", Expenses.format(1_250, "USD", Locale.US))
    }
}
