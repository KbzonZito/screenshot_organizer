package dev.martinvergara.capturas.analysis

import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.model.Category

/** Everything the classifier looks at for one screenshot. */
data class Signals(
    val app: String?,
    val text: String,
    val labels: List<String>,
    val found: List<FoundType>,
    val lineCount: Int,
)

data class Verdict(val category: String, val confidence: Float, val byRule: Boolean = false)

/**
 * Sorts a screenshot into a category by adding up points from simple signals: the app it was taken
 * in, words in the text, what was found (amounts, links, places, dates), the shape of the text and
 * the image labels. Rules made by the user win over everything. Plain Kotlin, unit tested.
 */
object Classifier {
    /**
     * Bump when the scoring changes: screenshots not sorted by hand get sorted again on the next
     * start (no OCR needed), so old screenshots benefit too. See Reclassify.upgradeIfNeeded.
     */
    const val VERSION = 4

    private val appHints: Map<Category, List<String>> = mapOf(
        Category.Chat to listOf("whatsapp", "telegram", "messages", "mensajes", "signal", "messenger", "discord", "slack", "line", "wechat", "teams", "google chat"),
        Category.Code to listOf("github", "gitlab", "termux", "android studio", "vs code", "visual studio", "stack overflow", "jupyter", "replit", "terminal", "juicessh", "acode", "dev tools"),
        Category.Place to listOf("maps", "waze", "uber", "didi", "cabify", "moovit", "citymapper", "google earth", "here wego", "red movilidad"),
        Category.Receipt to listOf(
            "mercado pago", "banco", "bank", "bci", "santander", "bancoestado", "mach", "tenpo", "paypal", "amazon", "mercado libre",
            "aliexpress", "rappi", "pedidosya", "uber eats", "shein", "wallet", "falabella", "ripley", "lider", "jumbo", "temu", "itaú", "scotiabank",
        ),
        Category.Web to listOf("chrome", "samsung internet", "firefox", "edge", "brave", "opera", "duckduckgo", "vivaldi"),
        Category.Meme to listOf("instagram", "reddit", "tiktok", "9gag", "facebook", "tumblr", "threads", "pinterest", "x", "bluesky", "mastodon"),
        Category.Event to listOf("calendar", "calendario", "ticketmaster", "puntoticket", "passline", "eventbrite", "meetup", "latam", "sky airline", "jetsmart"),
        Category.Document to listOf("drive", "docs", "word", "pdf", "acrobat", "notion", "obsidian", "keep", "office", "sheets", "onenote", "my files", "mis archivos", "kindle", "bookloft"),
    )

    private val wordHints: Map<Category, List<String>> = mapOf(
        Category.Receipt to listOf(
            "total", "subtotal", "iva", "boleta", "factura", "comprobante", "transferencia", "monto", "receipt", "invoice",
            "pedido", "payment", "pago exitoso", "paid", "compra", "voucher", "transaccion", "operacion", "tax", "order #", "n° de orden",
        ),
        Category.Code to listOf(
            "fun ", "def ", "class ", "import ", "return ", "const ", "val ", "var ", "function", "public ", "private ", "=>", "->",
            "npm ", "git ", "sudo ", "error:", "exception", "traceback", "null", "undefined", "</", "#include", "println",
        ),
        Category.Chat to listOf("escribiendo", "en linea", "typing", "online", "visto", "responder", "reply", "mensaje", "llamada perdida", "last seen", "ult. vez"),
        Category.Place to listOf("llegada", "ruta", "direccion", "route", "arrive", "km", "como llegar", "directions", "ubicacion", "location"),
        Category.Event to listOf("entrada", "ticket", "evento", "event", "reserva", "booking", "check-in", "vuelo", "flight", "boarding", "concierto", "invitacion", "puerta", "asiento", "seat", "reunion", "meeting", "cita", "appointment", "webinar"),
        // Links count through what was found, not as words, so they aren't counted twice
        Category.Web to listOf("cookies", "iniciar sesion", "sign in", "suscribete", "subscribe", "leer mas", "read more"),
        Category.Document to listOf("pagina", "page ", "capitulo", "chapter", "articulo", "seccion", "resumen", "abstract"),
    )

    private val memeLabels = setOf("smile", "fun", "cartoon", "comics", "dog", "cat", "pet", "meme", "selfie", "toy", "moustache", "bird")

    private val timePattern = Regex("""\b\d{1,2}:\d{2}\b""")

    fun classify(s: Signals, rules: List<Rule>): Verdict {
        ruleFor(s, rules)?.let { return Verdict(it.category, 1f, byRule = true) }

        val score = HashMap<Category, Float>()
        fun add(c: Category, points: Float) {
            score[c] = (score[c] ?: 0f) + points
        }
        val app = s.app?.lowercase()
        val text = fold(s.text)

        if (app != null) {
            appHints.forEach { (category, hints) ->
                if (hints.any { h -> if (h.length <= 2) app == h else app.contains(h) }) add(category, 3f)
            }
        }
        wordHints.forEach { (category, words) ->
            val hits = words.count { text.contains(it) }
            if (hits > 0) add(category, minOf(hits, 4) * 1.2f)
        }

        val count = s.found.groupingBy { it }.eachCount()
        (count[FoundType.Money] ?: 0).let { if (it > 0) add(Category.Receipt, 1.5f + minOf(it, 4) * 0.5f) }
        (count[FoundType.Place] ?: 0).let { if (it > 0) add(Category.Place, 2.5f) }
        (count[FoundType.Link] ?: 0).let { if (it > 0) add(Category.Web, 1f + minOf(it, 3) * 0.5f) }
        // Boarding passes and tickets use their own kinds of code
        if ((count[FoundType.Pass] ?: 0) > 0) add(Category.Event, 4f)
        (count[FoundType.Date] ?: 0).let { if (it > 0) add(Category.Event, 1f) }
        // A date together with a place or event words is a plan (concert, flight, booking),
        // even when it was seen in a browser that also shows a link
        val eventWords = wordHints.getValue(Category.Event).count { text.contains(it) }
        if ((count[FoundType.Date] ?: 0) > 0 && ((count[FoundType.Place] ?: 0) > 0 || eventWords > 0)) {
            add(Category.Event, 2.5f + if ((count[FoundType.Place] ?: 0) > 0 && eventWords > 0) 1f else 0f)
        }

        // Code: lots of symbols per character
        if (text.length > 40) {
            val symbols = text.count { it in "{}();=<>[]_#/*\\|" }
            val density = symbols.toFloat() / text.length
            if (density > 0.06f) add(Category.Code, 2f + minOf(density * 20, 3f))
        }
        // Chats: many short lines with message times
        val times = timePattern.findAll(s.text).count()
        if (times >= 3 && s.lineCount >= 6) add(Category.Chat, 1.5f + minOf(times, 8) * 0.25f)
        // Documents: long running text
        if (text.length > 700 && s.lineCount > 0 && text.length / s.lineCount > 35) add(Category.Document, 2.5f)
        // Memes: an image with little text
        val labels = s.labels.map { it.lowercase() }
        if (text.length < 160) {
            val memeHits = labels.count { it in memeLabels }
            if (memeHits > 0) add(Category.Meme, 1.5f + memeHits)
            if (text.length < 60 && s.lineCount <= 3) add(Category.Meme, 0.8f)
        }

        val ranked = score.entries.sortedByDescending { it.value }
        val top = ranked.firstOrNull() ?: return Verdict(Category.Other.key, 0f)
        if (top.value < 2f) return Verdict(Category.Other.key, top.value / 4f)
        val second = ranked.getOrNull(1)?.value ?: 0f
        val confidence = (top.value / (top.value + second + 1f)).coerceIn(0f, 1f)
        return Verdict(top.key.key, confidence)
    }

    /** The newest matching rule wins. */
    fun ruleFor(s: Signals, rules: List<Rule>): Rule? {
        val text = fold(s.text)
        return rules.filter { it.enabled }.sortedByDescending { it.createdAt }.firstOrNull { r ->
            val value = fold(r.value)
            when (r.field) {
                "app" -> s.app?.let { fold(it) == value } == true
                "text" -> value.isNotBlank() && text.contains(value)
                else -> false
            }
        }
    }
}
