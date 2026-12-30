package dev.martinvergara.capturas.ai

import android.content.Context
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.Receipts
import dev.martinvergara.capturas.index.Ai
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.model.Category
import dev.martinvergara.capturas.model.CategoryKey
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Asks Shoebox AI about single screenshots, and writes down what it answers. */
object AiReader {
    /** Below this the local rules were guessing. */
    private const val UNSURE = 0.5f
    /** With less text than this, what matters is the picture. */
    private const val FEW_LETTERS = 24

    /** What is worth asking about one: nothing that the phone already knows for sure. */
    fun wanted(shot: Screenshot, status: Status): List<Function> = buildList {
        if (status.has(Function.Titles)) add(Function.Titles)
        val unsure = !shot.categoryManual && shot.categoryConfidence < UNSURE
        if (status.has(Function.Sort) && unsure) add(Function.Sort)
        if (status.has(Function.Receipts) && (shot.category == Category.Receipt.key || (unsure && shot.text.any { it == '$' || it == '€' }))) add(Function.Receipts)
        if (status.has(Function.Events) && shot.hasDate) add(Function.Events)
    }

    suspend fun categories(context: Context): List<CategoryOption> =
        Category.entries.map { CategoryOption(it.key, context.getString(it.label)) } +
            Graph.db.categories().custom().first().map { CategoryOption(CategoryKey.custom(it.id), it.name) }

    /** Null when there was nothing to ask; otherwise the reply, already saved when it went well. */
    suspend fun read(context: Context, id: Long, status: Status): Reply? {
        val shot = Graph.db.screenshots().get(id) ?: return null
        if (!ShoeboxAi.allowed(shot)) return null
        val language = ShoeboxAi.language(context)
        val picture = shot.text.count(Char::isLetter) < FEW_LETTERS
        val reply = if (picture) {
            if (!status.has(Function.Describe)) return null
            ShoeboxAi.run(context, Request(Function.Describe.name, language, listOf(ShoeboxAi.item(shot))), image = ShoeboxAi.picture(context, shot))
        } else {
            val want = wanted(shot, status).ifEmpty { return null }
            ShoeboxAi.run(context, Request(Function.Titles.name, language, listOf(ShoeboxAi.item(shot, want)), if (Function.Sort in want) categories(context) else emptyList()))
        }
        if (reply.problem == null) reply.reads.forEach { apply(it) }
        return reply
    }

    /** The answer is a guess of a machine about text anyone could have written: only these fields, checked one by one. */
    suspend fun apply(read: Read) {
        val dao = Graph.db.screenshots()
        val shot = dao.get(read.id) ?: return
        // Moved to the vault or marked meanwhile
        if (!ShoeboxAi.allowed(shot)) return
        dao.saveAi(shot.id, clean(read.title, 90), clean(read.summary, 400))
        val zone = ZoneId.systemDefault()
        read.category?.takeIf { !shot.categoryManual }?.let { known(it) }?.let { dao.setAutoCategory(shot.id, it, 0.9f) }
        read.receipt?.let { r ->
            val cents = Receipts.cents(r.total)?.takeIf { it > 0 } ?: return@let
            val at = r.date?.let { moment(it) }?.first?.atZone(zone)?.toInstant()?.toEpochMilli()?.takeIf { it <= shot.dateTaken + 86_400_000L }
            Graph.db.expenses().saveRead(shot.id, Expense(shot.id, clean(r.merchant, 60), cents, clean(r.currency, 5).ifBlank { "$" }, at ?: shot.dateTaken))
        }
        dao.deleteFoundByAi(shot.id)
        dao.insertFound(
            read.events.take(5).mapNotNull { e ->
                val (start, allDay) = moment(e.start) ?: return@mapNotNull null
                val at = start.atZone(zone).toInstant().toEpochMilli()
                val title = clean(e.title, 90).ifBlank { return@mapNotNull null }
                Found(
                    screenshotId = shot.id, type = FoundType.Date.name, value = at.toString(), display = title, at = at, allDay = allDay,
                    title = title, place = e.place?.let { clean(it, 120) }?.ifBlank { null },
                    until = e.end?.let { moment(it) }?.first?.atZone(zone)?.toInstant()?.toEpochMilli(), ai = true,
                )
            },
        )
    }

    /** The app's own spelling of a category: its capitals can come back changed. */
    private suspend fun known(key: String): String? =
        (Category.entries.map { it.key } + Graph.db.categories().custom().first().map { CategoryKey.custom(it.id) }).firstOrNull { it.equals(key, ignoreCase = true) }

    private fun clean(s: String, max: Int) = s.replace(Regex("\\s+"), " ").trim().take(max)

    /** A date, and whether it came without a time. */
    fun moment(raw: String): Pair<LocalDateTime, Boolean>? =
        runCatching { LocalDateTime.parse(raw.take(19)) to false }.getOrNull()
            ?: runCatching { LocalDate.parse(raw.take(10)).atTime(LocalTime.MIDNIGHT) to true }.getOrNull()

    suspend fun never(id: Long, never: Boolean) {
        val dao = Graph.db.screenshots()
        dao.setAiState(listOf(id), if (never) Ai.NEVER else Ai.NONE)
    }
}
