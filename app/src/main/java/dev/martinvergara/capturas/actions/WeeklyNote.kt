package dev.martinvergara.capturas.actions

import android.content.Context
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.TitleGuess
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.first

/** Once a week, a note in Obsidian with what the week before left, by category. */
object WeeklyNote {
    data class Line(val category: String, val day: LocalDate, val title: String, val app: String?, val link: String?)

    /** ISO week, "2026-W52". */
    fun key(day: LocalDate): String =
        "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    suspend fun writeIfDue(context: Context, today: LocalDate = LocalDate.now()) {
        val settings = Graph.settings.settings.first()
        if (!settings.weeklyNote || settings.vaultUri == null) return
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
        val week = key(monday)
        if (settings.weekNoted == week) return
        val zone = ZoneId.systemDefault()
        fun millis(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val lines = Graph.db.screenshots().takenBetween(millis(monday), millis(monday.plusWeeks(1))).map { shot ->
            Line(
                category = Obsidian.categoryName(context, shot.category) ?: context.getString(R.string.no_category),
                day = Instant.ofEpochMilli(shot.dateTaken).atZone(zone).toLocalDate(),
                title = shot.title.ifBlank { shot.note.lineSequence().first().ifBlank { TitleGuess.from(OcrLines.decode(shot.lines)) ?: shot.displayName } },
                app = shot.sourceApp,
                link = Graph.db.screenshots().foundNow(shot.id).firstOrNull { it.type == FoundType.Link.name }?.value,
            )
        }
        val title = context.getString(R.string.weekly_note_title, week)
        val done = lines.isEmpty() || Obsidian.writeNote(context, title, markdown(title, week, context.getString(R.string.obsidian_tag), lines))
        // Tried again in half a day when the vault can't be written
        if (done) Graph.settings.update { it.copy(weekNoted = week) }
    }

    fun markdown(title: String, week: String, tag: String, lines: List<Line>): String = buildString {
        val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        appendLine("---")
        appendLine("week: $week")
        appendLine("tags: [$tag]")
        appendLine("---")
        appendLine("# $title")
        lines.groupBy { it.category }.toSortedMap().forEach { (category, list) ->
            appendLine()
            appendLine("## $category (${list.size})")
            list.sortedBy { it.day }.forEach { l ->
                val name = l.title.replace("[", "\\[").replace("]", "\\]").replace("\n", " ").take(120)
                val text = if (l.link != null) "[$name](${l.link})" else name
                appendLine("- ${l.day.format(day)} · $text" + (l.app?.let { " — $it" } ?: ""))
            }
        }
    }
}
