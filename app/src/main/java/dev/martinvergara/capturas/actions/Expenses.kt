package dev.martinvergara.capturas.actions

import android.content.Context
import android.net.Uri
import dev.martinvergara.capturas.index.Expense
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Expenses {
    /** "$12.990" or "USD 12.50", with the separators of the phone's language. Decimals only when there are any. */
    fun format(cents: Long, currency: String, locale: Locale = Locale.getDefault()): String {
        val number = NumberFormat.getNumberInstance(locale).apply {
            val digits = if (cents % 100 == 0L) 0 else 2
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(BigDecimal.valueOf(cents, 2))
        return if (currency.length == 1) "$currency$number" else "$currency $number"
    }

    fun csv(expenses: List<Expense>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("date,merchant,amount,currency\r\n")
        expenses.forEach { e ->
            val date = Instant.ofEpochMilli(e.at).atZone(zone).toLocalDate()
            append("$date,${cell(e.merchant)},${BigDecimal.valueOf(e.cents, 2).toPlainString()},${cell(e.currency)}\r\n")
        }
    }

    suspend fun export(context: Context, uri: Uri, expenses: List<Expense>) = withContext(Dispatchers.IO) {
        // The mark at the start makes Excel read accents right
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(("\uFEFF" + csv(expenses)).encodeToByteArray()) }
    }

    /** Quoted, and never a formula: a spreadsheet would run a name that starts with "=". */
    private fun cell(text: String): String {
        val safe = if (text.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$text" else text
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
