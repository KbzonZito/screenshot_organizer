package dev.martinvergara.capturas.analysis

import com.google.mlkit.vision.barcode.common.Barcode

/** What a QR or bar code means, as something found in the screenshot. */
object Barcodes {
    fun toFound(code: Barcode): Extracted? {
        val raw = code.rawValue?.takeIf { it.isNotBlank() } ?: return null
        fun found(type: FoundType, value: String, display: String) = Extracted(type, value, display, IntRange.EMPTY)
        return when {
            code.valueType == Barcode.TYPE_WIFI -> found(FoundType.Wifi, raw, WifiCode.parse(raw)?.ssid ?: return null)
            code.valueType == Barcode.TYPE_URL && raw.startsWith("http", ignoreCase = true) -> found(FoundType.Link, raw, raw.substringAfter("://").take(60))
            code.valueType == Barcode.TYPE_EMAIL && code.email?.address != null -> found(FoundType.Email, code.email!!.address!!, code.email!!.address!!)
            code.valueType == Barcode.TYPE_PHONE && code.phone?.number != null -> found(FoundType.Phone, code.phone!!.number!!, code.phone!!.number!!)
            // Airlines and ticket sellers use these two
            code.format == Barcode.FORMAT_AZTEC || code.format == Barcode.FORMAT_PDF417 -> found(FoundType.Pass, raw, raw.take(40))
            else -> found(FoundType.Code, raw, raw.take(40))
        }
    }
}

/** A "WIFI:S:name;T:WPA;P:password;;" code. */
data class WifiCode(val ssid: String, val password: String?, val security: String, val hidden: Boolean) {
    companion object {
        fun parse(raw: String): WifiCode? {
            if (!raw.startsWith("WIFI:", ignoreCase = true)) return null
            val fields = HashMap<String, String>()
            // Fields end in ";", and a backslash makes the next character literal
            val field = StringBuilder()
            var i = 5
            while (i < raw.length) {
                val c = raw[i]
                when {
                    c == '\\' && i + 1 < raw.length -> field.append(raw[++i])
                    c == ';' -> {
                        val text = field.toString()
                        if (':' in text) fields.putIfAbsent(text.substringBefore(':').uppercase(), text.substringAfter(':'))
                        field.clear()
                    }
                    else -> field.append(c)
                }
                i++
            }
            val ssid = fields["S"]?.takeIf { it.isNotEmpty() } ?: return null
            return WifiCode(ssid, fields["P"]?.takeIf { it.isNotEmpty() }, fields["T"].orEmpty().uppercase(), fields["H"].equals("true", ignoreCase = true))
        }
    }
}
