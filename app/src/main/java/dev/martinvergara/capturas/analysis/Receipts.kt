package dev.martinvergara.capturas.analysis

import dev.martinvergara.capturas.index.Expense
import kotlin.math.abs

/**
 * Finds how much was paid and to whom in the text of a receipt. A guess the user can correct:
 * the amount next to "total" when there is one, otherwise the largest one with a currency.
 */
object Receipts {
    data class Reading(val merchant: String, val cents: Long, val currency: String)

    private val amount = Regex("""(?i)(?<![\d/:.-])(US\$|CLP\$?|USD|EUR|GBP|€|£|\$)?\s?(\d{1,3}(?:[.,\s]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)(?![\d%/:-])\s?(CLP|USD|EUR|GBP|€|£)?""")

    // Strongest first
    private val totals = listOf(
        Regex("""\b(total a pagar|total pagado|monto total|importe total|grand total|total paid|amount (due|paid)|total)\b"""),
        Regex("""\b(monto|importe|pagaste|transferiste|you paid|you sent|amount)\b"""),
    )
    private val notTotals = Regex("""\bsub\s?-?total|\btotal (iva|neto|descuento|ahorro|items|articulos|puntos|tax|discount|savings)|\bvuelto|\bchange\b""")
    private val notMerchant = Regex(
        """\b(boleta|factura|comprobante|recibo|receipt|invoice|fecha|date|hora|rut|total|monto|pago|payment|gracias|thank|transferencia|exitos[ao]|successful|direccion|telefono|www|http)""",
    )

    fun read(lines: List<OcrLine>, app: String?): Reading? {
        val (cents, currency) = total(lines) ?: return null
        return Reading(merchant(lines) ?: app ?: "", cents, currency)
    }

    fun expense(id: Long, lines: List<OcrLine>, app: String?, takenAt: Long, dates: List<Long>): Expense? {
        val r = read(lines, app) ?: return null
        // The date on the receipt, when it is one the screenshot could show: not in the future, not years ago
        val at = dates.filter { it <= takenAt + DAY && it >= takenAt - 365 * DAY }.maxOrNull()
        return Expense(id, r.merchant, r.cents, r.currency, at ?: takenAt)
    }

    private fun total(lines: List<OcrLine>): Pair<Long, String>? {
        for (words in totals) {
            val found = lines.filter { l -> fold(l.text).let { words.containsMatchIn(it) && !notTotals.containsMatchIn(it) } }.mapNotNull { beside(it, lines) }
            found.maxByOrNull { it.first }?.let { return it }
        }
        return lines.flatMap { amounts(it.text) }.filter { it.third }.maxByOrNull { it.first }?.let { it.first to it.second }
    }

    /** The amount in the same line, else at its right, else alone in the line right below. */
    private fun beside(label: OcrLine, lines: List<OcrLine>): Pair<Long, String>? {
        fun pick(text: String) = amounts(text).lastOrNull { it.first > 0 }?.let { it.first to it.second }
        pick(label.text)?.let { return it }
        val height = label.b - label.t
        val middle = (label.t + label.b) / 2
        lines.filter { it !== label && it.l >= label.l && abs((it.t + it.b) / 2 - middle) < height * 0.7f }
            .sortedByDescending { it.l }.firstNotNullOfOrNull { pick(it.text) }?.let { return it }
        return lines.filter { it.t >= middle && it.t - label.b < height * 2.5f && it.text.none(Char::isLetter) }
            .minByOrNull { it.t }?.let { pick(it.text) }
    }

    /** Hundredths, currency and whether the text says the currency. */
    private fun amounts(text: String): List<Triple<Long, String, Boolean>> = amount.findAll(text).mapNotNull { m ->
        val symbol = m.groupValues[1].ifEmpty { m.groupValues[3] }.uppercase()
        val cents = cents(m.groupValues[2]) ?: return@mapNotNull null
        val currency = when (symbol) {
            "US$", "USD" -> "USD"
            "€", "EUR" -> "EUR"
            "£", "GBP" -> "GBP"
            else -> "$"
        }
        Triple(cents, currency, symbol.isNotEmpty())
    }.toList()

    /** "12.990", "12,990" and "1.234,50" alike: a last group of one or two digits is the decimals. */
    fun cents(raw: String): Long? {
        val text = raw.trim()
        val cut = text.lastIndexOfAny(charArrayOf('.', ','))
        val decimals = if (cut >= 0 && text.length - cut - 1 in 1..2) text.substring(cut + 1) else ""
        val whole = (if (decimals.isEmpty()) text else text.substring(0, cut)).filter(Char::isDigit)
        if (whole.length !in 1..10) return null
        return whole.toLong() * 100 + decimals.padEnd(2, '0').toLong()
    }

    private fun merchant(lines: List<OcrLine>): String? = lines.sortedBy { it.t }.take(12).map { it.text.trim() }.firstOrNull { t ->
        val letters = t.count(Char::isLetter)
        letters >= 3 && letters >= t.length * 0.6 && t.length <= 40 && !notMerchant.containsMatchIn(fold(t))
    }

    private const val DAY = 24 * 60 * 60 * 1000L
}
