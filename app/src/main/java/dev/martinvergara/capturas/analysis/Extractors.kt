package dev.martinvergara.capturas.analysis

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class FoundType {
    Link, Email, Phone, Date, Place, Money,

    /** From QR and bar codes: a Wi-Fi network, a boarding pass or ticket, or any other code. */
    Wifi, Pass, Code,

    /** A parcel's tracking number and a discount code (its [Extracted.at] is when it runs out). */
    Tracking, Coupon;

    companion object {
        fun of(name: String): FoundType? = entries.firstOrNull { it.name == name }
    }
}

/** Something found in text. [range] is where in the text; [at] is set for dates. */
data class Extracted(
    val type: FoundType,
    val value: String,
    val display: String,
    val range: IntRange,
    val at: Long? = null,
    val allDay: Boolean = false,
)

/**
 * Finds links, emails, phones, amounts, street addresses and dates in Spanish and English text.
 * Plain Kotlin on purpose: no model to download, no internet, and it runs in unit tests.
 */
object Extractors {
    fun all(text: String, reference: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): List<Extracted> {
        val emails = emails(text)
        val links = links(text).filter { l -> emails.none { it.range.overlaps(l.range) } }
        val dates = Dates.find(text, reference, zone)
        val money = money(text)
        val tracking = tracking(text)
        val phones = phones(text).filter { p -> (dates + money + links + tracking).none { it.range.overlaps(p.range) } }
        return (links + emails + phones + dates + places(text) + money + tracking + coupons(text, dates)).distinctBy { it.type to it.value }
    }

    // --- Links and emails

    private const val TLDS =
        "com|cl|net|org|io|dev|app|ly|me|co|es|ar|mx|pe|uy|bo|ec|ve|br|us|uk|de|fr|it|eu|gob|edu|info|ai|gg|tv|xyz|link|page|so|to|gl|be|sh|fm|news|shop|store"
    private val linkPattern = Regex(
        """(?i)\b(?:https?://[^\s<>"'`]+|www\.[^\s<>"'`]+|(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+(?:$TLDS)\b(?:/[^\s<>"'`]*)?)""",
    )
    private val emailPattern = Regex("""(?i)\b[a-z0-9._%+-]+@[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}\b""")
    private const val TRAILING = ".,;:!?)]}>»\"'"

    fun links(text: String): List<Extracted> = linkPattern.findAll(text).mapNotNull { m ->
        val raw = m.value.trimEnd { it in TRAILING }
        // "v1.2" or "archivo.io" inside a word are handled by the TLD list and word boundaries;
        // here we only drop what is clearly not a link
        if (raw.length < 4 || raw.count { it == '.' } == 0) return@mapNotNull null
        val url = if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
        Extracted(FoundType.Link, url, raw, m.range.first until m.range.first + raw.length)
    }.toList()

    fun emails(text: String): List<Extracted> =
        emailPattern.findAll(text).map { Extracted(FoundType.Email, it.value.lowercase(), it.value, it.range) }.toList()

    // --- Phones: only when they clearly are phones, to avoid order numbers and amounts

    private val phonePattern = Regex("""(?<![\w+])(\+\d{1,3}[\s.-]?)?(?:\(?\d{1,4}\)?[\s.-]?){2,5}\d{2,4}(?!\w)""")
    private val phoneLabel = Regex("""(?i)(tel[ée]?fono|tel\.?|cel(ular)?|m[óo]vil|phone|mobile|whatsapp|wsp|fono|call)\s*:?\s*$""")

    fun phones(text: String): List<Extracted> = phonePattern.findAll(text).mapNotNull { m ->
        val raw = m.value.trim()
        val digits = raw.filter(Char::isDigit)
        if (digits.length !in 8..15) return@mapNotNull null
        val labeled = phoneLabel.containsMatchIn(text.substring(maxOf(0, m.range.first - 20), m.range.first))
        val international = raw.startsWith("+")
        // Chilean mobile: 9 XXXX XXXX written with separators
        val chileanMobile = digits.length == 9 && digits.startsWith("9") && raw.any { it == ' ' || it == '-' }
        if (!(international || labeled || chileanMobile)) return@mapNotNull null
        val value = (if (international) "+" else "") + digits
        Extracted(FoundType.Phone, value, raw, m.range)
    }.toList()

    // --- Money

    private val moneyPattern = Regex(
        """(?i)(?:(US\$|CLP\$?|USD|EUR|€|£|\$)\s?(\d{1,3}(?:[.,\s]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?))|(?:(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s?(CLP|USD|EUR|€|pesos|d[óo]lares|dollars))""",
    )

    fun money(text: String): List<Extracted> = moneyPattern.findAll(text).map { m ->
        Extracted(FoundType.Money, m.value.replace(Regex("\\s+"), " ").trim(), m.value.trim(), m.range)
    }.toList()

    // --- Tracking numbers: the shapes of the big carriers, or anything with digits after its label

    private val carrierPattern = Regex("""(?<![A-Z0-9])(1Z[0-9A-Z]{16}|TBA\d{12}|[A-Z]{2}\d{9}[A-Z]{2})(?![A-Z0-9])""")
    private val trackingLabel = Regex(
        """(?i)(?:(?:n[úu]mero|n[°º.]|c[óo]digo|orden)\s+de\s+(?:seguimiento|env[íi]o|rastreo|gu[íi]a)|tracking(?:\s+(?:number|no\.?|id|code))?|seguimiento|rastreo)\s*(?:#|:|n[°º.]|es\b|is\b)?\s*([A-Z0-9][A-Z0-9-]{7,29})(?![\w-])""",
    )

    fun tracking(text: String): List<Extracted> = (carrierPattern.findAll(text) + trackingLabel.findAll(text))
        .map { it.groups[1]!! }
        .filter { g -> g.value.count(Char::isDigit) >= 6 }
        .map { Extracted(FoundType.Tracking, it.value.uppercase(), it.value.uppercase(), it.range) }
        .distinctBy { it.value }.toList()

    // --- Discount codes: in capitals, after a label, near something about an offer

    private val couponPattern = Regex(
        """(?i:\b(?:c[óo]digo|code|cup[óo]n|coupon|promo(?:\s?code)?)(?:\s+(?:de\s+)?(?:descuento|promocional|promo|discount))?)\s*(?i:es\b|is\b)?\s*([:#"“«]?)\s*([A-Z0-9][A-Z0-9-]{3,19})(?![\w-])""",
    )
    private val offer = Regex("""(?i)descuento|discount|cup[óo]n|coupon|promo|\boff\b|\d\s?%|oferta|ahorra""")
    private val notOffer = Regex("""(?i)verificaci|verification|seguridad|security|acceso|\botp\b|postal""")
    private val runsOut = Regex("""(?i)\b(vence|v[áa]lid[oa]|hasta|expira|caduca|expires?|valid|until|through|ends?)\b""")

    fun coupons(text: String, dates: List<Extracted>): List<Extracted> = couponPattern.findAll(text).mapNotNull { m ->
        val code = m.groups[2]!!
        val near = text.substring(maxOf(0, m.range.first - 160), minOf(text.length, m.range.last + 160))
        val close = text.substring(maxOf(0, m.range.first - 30), minOf(text.length, m.range.last + 30))
        // A number alone is a code to sign in, and a word in capitals without a label's colon is just a word
        if (code.value.none(Char::isLetter) || (code.value.none(Char::isDigit) && m.groupValues[1].isEmpty())) return@mapNotNull null
        if (!offer.containsMatchIn(near) || notOffer.containsMatchIn(close)) return@mapNotNull null
        val end = dates.firstOrNull { d ->
            runsOut.findAll(text.substring(maxOf(0, d.range.first - 30), d.range.first)).any()
        }
        Extracted(FoundType.Coupon, code.value, code.value, code.range, end?.at, end?.allDay ?: false)
    }.distinctBy { it.value }.toList()

    // --- Street addresses (the system TextClassifier adds more where it can)

    private val placePatterns = listOf(
        Regex("""\b(?:Av(?:enida|da)?\.?|Calle|Pasaje|Psje\.?|Camino|Paseo|Boulevard|Ruta)\s+[A-ZÁÉÍÓÚÑ][\wÁÉÍÓÚÑáéíóúñü.' -]{2,40}?\s+(?:#\s?)?\d{1,5}\b(?:,\s*[A-ZÁÉÍÓÚÑ][\wáéíóúñ ]{2,30})?"""),
        Regex("""\b\d{1,5}\s+(?:[A-Z][a-z]+\s){1,4}(?:St|Street|Ave|Avenue|Rd|Road|Blvd|Boulevard|Dr|Drive|Ln|Lane|Way|Pl|Place)\b\.?(?:,\s*[A-Z][\w ]{2,30})?"""),
    )

    fun places(text: String): List<Extracted> = placePatterns.flatMap { p ->
        p.findAll(text).map { Extracted(FoundType.Place, it.value.trim(), it.value.trim(), it.range) }.toList()
    }

    private fun IntRange.overlaps(other: IntRange) = first <= other.last && other.first <= last
}

/** Dates and times in Spanish and English, resolved against the moment the screenshot was taken. */
object Dates {
    private val monthsEs = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val monthsEn = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val MONTH = """(ene(?:ro)?|feb(?:rero|ruary)?|mar(?:zo|ch)?|abr(?:il)?|apr(?:il)?|may(?:o)?|jun(?:io|e)?|jul(?:io|y)?|ago(?:sto)?|aug(?:ust)?|sep(?:t(?:iembre|ember)?)?|set(?:iembre)?|oct(?:ubre|ober)?|nov(?:iembre|ember)?|dic(?:iembre)?|dec(?:ember)?|jan(?:uary)?)\.?"""
    private const val TIME = """(?:\s*(?:,|a\s+las|a\s+la|at|@|-|·)?\s*(\d{1,2})(?:[:.h](\d{2}))?\s*(a\.?\s?m\.?|p\.?\s?m\.?|hrs?\.?|horas|h)?)?"""

    private val numeric = Regex("""(?<![\d/.-])(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})(?![\d/.-])$TIME""", RegexOption.IGNORE_CASE)
    private val iso = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?""")
    private val dayMonth = Regex("""(?i)\b(\d{1,2})\s*(?:de\s+)?$MONTH(?:\s*(?:de|del|,)?\s*(\d{4}))?\b$TIME""")
    private val monthDay = Regex("""(?i)\b$MONTH\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s*(\d{4}))?\b$TIME""")
    private val relative = Regex("""(?i)\b(pasado\s+mañana|mañana|tomorrow|hoy|today|tonight|esta\s+noche)\b$TIME""")
    private val weekday = Regex("""(?i)\b(?:el\s+|este\s+|next\s+|this\s+|on\s+)(lunes|martes|mi[ée]rcoles|jueves|viernes|s[áa]bado|domingo|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b$TIME""")

    fun find(text: String, reference: LocalDateTime, zone: ZoneId): List<Extracted> {
        val out = ArrayList<Extracted>()
        val taken = ArrayList<IntRange>()
        fun add(m: MatchResult, date: LocalDate?, hour: String?, minute: String?, suffix: String?) {
            if (date == null || taken.any { it.first <= m.range.last && m.range.first <= it.last }) return
            if (date.year < reference.year - 5 || date.year > reference.year + 5) return
            val time = time(hour, minute, suffix)
            val at = (if (time != null) date.atTime(time) else date.atStartOfDay()).atZone(zone).toInstant().toEpochMilli()
            out += Extracted(FoundType.Date, at.toString(), m.value.trim(), m.range, at, allDay = time == null)
            taken += m.range
        }

        iso.findAll(text).forEach { m ->
            val (y, mo, d, h, mi) = m.destructured
            add(m, date(y.toInt(), mo.toInt(), d.toInt()), h.ifEmpty { null }, mi.ifEmpty { null }, if (h.isEmpty()) null else "h")
        }
        numeric.findAll(text).forEach { m ->
            val g = m.groupValues
            var year = g[3].toInt()
            if (year < 100) year += 2000
            // Day first (Chile, Spain, most of the world); month first only when the day can't be the first number
            val first = g[1].toInt()
            val second = g[2].toInt()
            val d = if (first > 12 || second <= 12) date(year, second, first) else date(year, first, second)
            add(m, d, g[4], g[5], g[6])
        }
        dayMonth.findAll(text).forEach { m ->
            val g = m.groupValues
            add(m, withYear(g[3], month(g[2]), g[1].toInt(), reference), g[4], g[5], g[6])
        }
        monthDay.findAll(text).forEach { m ->
            val g = m.groupValues
            add(m, withYear(g[3], month(g[1]), g[2].toInt(), reference), g[4], g[5], g[6])
        }
        relative.findAll(text).forEach { m ->
            val g = m.groupValues
            val word = g[1].lowercase().replace(Regex("\\s+"), " ")
            val days = when (word) {
                "pasado mañana" -> 2L
                "mañana", "tomorrow" -> 1L
                else -> 0L
            }
            // "mañana" alone is ambiguous ("por la mañana" = in the morning): only with a time
            val hour = g[2].ifEmpty { if (word == "tonight" || word == "esta noche") "21" else null }
            if (hour == null && (days == 0L || word == "mañana")) return@forEach
            add(m, reference.toLocalDate().plusDays(days), hour, g[3], g[4])
        }
        weekday.findAll(text).forEach { m ->
            val g = m.groupValues
            val dow = weekday(g[1]) ?: return@forEach
            add(m, reference.toLocalDate().with(TemporalAdjusters.next(dow)), g[2], g[3], g[4])
        }
        return out.sortedBy { it.range.first }
    }

    private fun date(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    private fun month(raw: String): Int {
        val key = raw.lowercase().trimEnd('.').take(3).let { if (it == "set") "sep" else it }
        val es = monthsEs.indexOf(key)
        return (if (es >= 0) es else monthsEn.indexOf(key)) + 1
    }

    /** Without a year: the nearest one, leaning to the future (an event announced in December for January). */
    private fun withYear(year: String, month: Int, day: Int, reference: LocalDateTime): LocalDate? {
        if (month !in 1..12) return null
        if (year.isNotEmpty()) return date(year.toInt(), month, day)
        val candidate = date(reference.year, month, day) ?: return null
        return if (candidate.isBefore(reference.toLocalDate().minusDays(60))) candidate.plusYears(1) else candidate
    }

    private fun time(hour: String?, minute: String?, suffix: String?): LocalTime? {
        if (hour.isNullOrEmpty()) return null
        var h = hour.toIntOrNull() ?: return null
        val min = minute?.takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val s = suffix?.lowercase()?.replace(Regex("[\\s.]"), "") ?: ""
        // A bare number after a date ("15 dic 2026") is not a time unless it has minutes or a suffix
        if (minute.isNullOrEmpty() && s.isEmpty()) return null
        if (s.startsWith("p") && h < 12) h += 12
        if (s.startsWith("a") && h == 12) h = 0
        if (h !in 0..23 || min !in 0..59) return null
        return LocalTime.of(h, min)
    }

    private fun weekday(raw: String): DayOfWeek? = when (fold(raw).take(3)) {
        "lun", "mon" -> DayOfWeek.MONDAY
        "mar", "tue" -> DayOfWeek.TUESDAY
        "mie", "wed" -> DayOfWeek.WEDNESDAY
        "jue", "thu" -> DayOfWeek.THURSDAY
        "vie", "fri" -> DayOfWeek.FRIDAY
        "sab", "sat" -> DayOfWeek.SATURDAY
        "dom", "sun" -> DayOfWeek.SUNDAY
        else -> null
    }
}
