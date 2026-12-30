package dev.martinvergara.capturas.ai

import android.content.Context
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.analysis.fold
import dev.martinvergara.capturas.index.DateWords
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.index.SearchQuery
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** "How much was the electricity in November?": the phone picks a few screenshots, and the AI answers from their text. */
object AskTheBox {
    private const val FEW = 14
    private const val TEXT_EACH = 1500

    private val empty = setOf(
        "que", "cual", "cuales", "quien", "quienes", "como", "cuando", "donde", "cuanto", "cuanta", "cuantos", "cuantas", "por", "para", "con", "sin", "del", "los", "las",
        "una", "uno", "unos", "unas", "mis", "fue", "era", "hay", "son", "tengo", "tenia", "este", "esta", "ese", "esa", "sobre", "pague", "gaste", "cuesta", "guarde", "captura", "capturas",
        "the", "what", "which", "who", "how", "when", "where", "much", "many", "did", "does", "was", "were", "are", "for", "with", "and", "from", "that", "this", "have", "has",
        "about", "pay", "paid", "spend", "spent", "cost", "save", "saved", "screenshot", "screenshots", "you", "any",
    )

    /** What to look for: words that mean something, without their plural so that both forms match. */
    fun words(question: String): List<String> = fold(question).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 3 && it !in empty }
        .map { if (it.length > 5 && it.endsWith("es")) it.dropLast(2) else if (it.length > 4 && it.endsWith("s")) it.dropLast(1) else it }
        .distinct().take(8)

    fun rank(shots: List<Screenshot>, words: List<String>): List<Screenshot> = shots
        .map { s ->
            val text = fold(listOf(s.title, s.summary, s.note, s.sourceApp.orEmpty(), s.text).joinToString(" "))
            s to words.count { it in text }
        }
        .sortedWith(compareByDescending<Pair<Screenshot, Int>> { it.second }.thenByDescending { it.first.dateTaken })
        .map { it.first }.take(FEW)

    suspend fun candidates(question: String): List<Screenshot> {
        val dao = Graph.db.screenshots()
        val settings = Graph.settings.settings.first()
        val zone = ZoneId.systemDefault()
        val dates = DateWords.find(question, LocalDate.now())
        val from = dates?.from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0
        val until = dates?.until?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
        val words = words(dates?.rest ?: question)
        val blocked = dao.apps().first().map { it.sourceApp }.filter { AiApps.isBlocked(it, settings) }
        val match = SearchQuery.matchAny(words)
        var shots = if (match != null) dao.candidates(match, from, until, blocked) else emptyList()
        // A bill read in December can be November's: without anything in those days, any day
        if (match != null && shots.size < 3 && dates != null) shots = shots + dao.candidates(match, 0, Long.MAX_VALUE, blocked).filter { it !in shots }
        if (shots.isEmpty() && dates != null) shots = dao.takenBetween(from, until)
        return rank(shots.filter { ShoeboxAi.allowed(it, settings) }, words)
    }

    /** Null when nothing in the box has to do with it: then nothing is sent. */
    suspend fun ask(context: Context, question: String): Reply? {
        val shots = candidates(question).ifEmpty { return null }
        val reply = ShoeboxAi.run(
            context,
            Request(Function.Ask.name, ShoeboxAi.language(context), shots.map { ShoeboxAi.item(it, limit = TEXT_EACH) }, question = question.take(400)),
        )
        val sent = shots.mapTo(HashSet()) { it.id }
        return reply.copy(sources = reply.sources.filter { it in sent }.distinct())
    }
}
