package dev.martinvergara.capturas.analysis

/**
 * Finds what should not leave the phone by accident: cards, accounts, passwords and codes, and
 * also emails and phones when a copy is shared. Patterns, so it can miss some: whoever uses it says so.
 */
object Sensitive {
    enum class Kind { Card, Secret, Email, Phone }

    data class Hit(val kind: Kind, val range: IntRange)

    /** Part of a line, in 0..1 coordinates of the image. */
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float, val kind: Kind)

    private val digits = Regex("""(?<![\d+])\d(?:[ -]?\d){12,18}(?!\d)""")
    private val iban = Regex("""\b[A-Z]{2}\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\b""")
    private val account = Regex("""(?i)\b(?:cuenta|account|cta\.?)\b[^\d\n]{0,24}\n?\s*(\d[\d -]{5,22}\d)""")
    private val label = Regex(
        """(?i)\b(?:contraseña|clave|password|passcode|passwort|pin|cvv|cvc|c[óo]digo de (?:verificaci[óo]n|seguridad|acceso|confirmaci[óo]n)|""" +
            """(?:verification|security|access|login|one-time) (?:code|password|pin)|otp|token|api[ _-]?key|secret(?: key)?)\b([^\n:=\d]{0,24})([:=]?)\s*\n?\s*(\S{3,})""",
    )
    private val codeFirst = Regex("""(?i)(?<!\d)(\d[\d -]{2,8}\d)\s+(?:is your|es tu|es su)\b""")
    private val codeText = Regex("""(?i)verificaci[óo]n|verification|one-time|un solo uso|\botp\b|c[óo]digo (?:de seguridad|de acceso|es)|(?:security|login) code|code is""")
    private val shortNumber = Regex("""(?<![\d.,$/:-])\d{3}[ -]?\d{3}(?:\d{2})?(?![\d.,/:-])|(?<![\d.,$/:-])\d{4,5}(?![\d.,/:-])""")
    private val token = Regex("""\b(?:sk-|pk_|sk_|ghp_|gho_|github_pat_|xox[bap]-|AKIA|AIza|eyJ)[\w.-]{12,}""")

    fun find(text: String): List<Hit> {
        val out = ArrayList<Hit>()
        fun add(kind: Kind, range: IntRange) {
            if (!range.isEmpty() && out.none { it.range.first <= range.first && it.range.last >= range.last }) out += Hit(kind, range)
        }
        digits.findAll(text).filter { luhn(it.value) }.forEach { add(Kind.Card, it.range) }
        iban.findAll(text).filter { it.value.count(Char::isDigit) >= 10 }.forEach { add(Kind.Card, it.range) }
        account.findAll(text).forEach { add(Kind.Card, it.groups[1]!!.range) }
        token.findAll(text).forEach { add(Kind.Secret, it.range) }
        label.findAll(text).forEach { m ->
            val value = m.groups[3]!!
            // "Password: x" always; "your password must…" only when what follows could be one
            if (m.groupValues[2].isNotEmpty() || value.value.any(Char::isDigit)) add(Kind.Secret, value.range)
        }
        codeFirst.findAll(text).forEach { add(Kind.Secret, it.groups[1]!!.range) }
        if (codeText.containsMatchIn(text)) shortNumber.findAll(text).forEach { add(Kind.Secret, it.range) }
        Extractors.emails(text).forEach { add(Kind.Email, it.range) }
        Extractors.phones(text).forEach { add(Kind.Phone, it.range) }
        return out
    }

    /** Text for Shoebox AI: cards, accounts, passwords and codes replaced. Emails and phones are part of what it reads. */
    fun mask(text: String): String {
        val out = StringBuilder(text)
        find(text).filter { it.kind == Kind.Card || it.kind == Kind.Secret }.forEach { hit ->
            hit.range.forEach { i -> if (!out[i].isWhitespace()) out[i] = '•' }
        }
        return out.toString()
    }

    /** Where to cover the image. A value can be on the line below its label, so all lines are read together. */
    fun boxes(lines: List<OcrLine>): List<Box> {
        val starts = IntArray(lines.size)
        val text = buildString {
            lines.forEachIndexed { i, line ->
                starts[i] = length
                append(line.text).append('\n')
            }
        }
        return find(text).flatMap { hit ->
            lines.mapIndexedNotNull { i, line ->
                val from = maxOf(hit.range.first, starts[i]) - starts[i]
                val to = minOf(hit.range.last + 1, starts[i] + line.text.length) - starts[i]
                if (from >= to) return@mapIndexedNotNull null
                // Letters are not all as wide: one more at each side
                val step = (line.r - line.l) / line.text.length.coerceAtLeast(1)
                Box(
                    l = if (from <= 1) line.l else line.l + step * (from - 1),
                    t = line.t, b = line.b,
                    r = if (to >= line.text.length - 1) line.r else line.l + step * (to + 1),
                    kind = hit.kind,
                )
            }
        }
    }

    fun luhn(raw: String): Boolean {
        val d = raw.filter(Char::isDigit).map { it - '0' }
        if (d.size !in 13..19 || d.all { it == d[0] }) return false
        return d.reversed().mapIndexed { i, n -> if (i % 2 == 0) n else (n * 2).let { if (it > 9) it - 9 else it } }.sum() % 10 == 0
    }
}

/** The headline of a page or post: its biggest text, which is how titles are written. */
object TitleGuess {
    fun from(lines: List<OcrLine>): String? {
        val candidates = lines.filter { it.t > 0.045f && it.t < 0.75f && it.text.length >= 8 && it.text.count(Char::isLetter) >= 6 && ' ' in it.text.trim() }
        val top = candidates.maxByOrNull { it.b - it.t } ?: return null
        val height = top.b - top.t
        fun like(l: OcrLine) = (l.b - l.t) in height * 0.72f..height * 1.3f
        // A title takes several lines of the same size, one right below the other
        val block = ArrayList(listOf(top))
        while (true) {
            val last = block.last()
            block += lines.firstOrNull { it.t >= last.b - height * 0.4f && it.t - last.b < height * 0.9f && it !in block && like(it) } ?: break
        }
        while (true) {
            val first = block.first()
            block.add(0, candidates.firstOrNull { first.t - it.b in -height * 0.4f..height * 0.9f && it.t < first.t && it !in block && like(it) } ?: break)
        }
        return block.joinToString(" ") { it.text.trim() }.take(120).trim()
    }
}
