package dev.martinvergara.capturas.actions

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.TitleGuess
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.SavedLink
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Writes into the Obsidian vault folder the user picked (Storage Access Framework), the same way
 * Obsidian Sync keeps it on the phone: links appended to one note, screenshots as notes with the
 * image in the attachments folder.
 */
object Obsidian {
    private val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")
    private val iso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    data class Paths(val linksNote: String, val notesFolder: String, val attachmentsFolder: String)

    fun paths(context: Context, s: AppSettings) = Paths(
        linksNote = s.linksNote.ifBlank { context.getString(R.string.default_links_note) },
        notesFolder = s.notesFolder.ifBlank { context.getString(R.string.default_notes_folder) },
        attachmentsFolder = s.attachmentsFolder.ifBlank { context.getString(R.string.default_attachments_folder) },
    )

    /** Appends the links that are not in the note yet. Returns how many were added, or -1 if the vault can't be written. */
    suspend fun appendLinks(context: Context, links: List<SavedLink>): Int = withContext(Dispatchers.IO) {
        runCatching {
            val settings = Graph.settings.settings.first()
            val root = vault(context, settings) ?: return@runCatching -1
            val path = paths(context, settings).linksNote.let { if (it.endsWith(".md")) it else "$it.md" }
            val file = fileAt(root, path, "text/markdown") ?: return@runCatching -1
            val existing = read(context, file.uri)
            val fresh = links.filter { !existing.contains("(${it.url})") }.distinctBy { it.url }
            if (fresh.isEmpty()) return@runCatching 0
            val lines = fresh.joinToString("\n") { l ->
                val date = Instant.ofEpochMilli(l.takenAt).atZone(ZoneId.systemDefault()).format(day)
                "- [${l.display.escapeBrackets()}](${l.url}) — ${listOfNotNull(l.sourceApp, date).joinToString(" · ")}"
            }
            val separator = if (existing.isEmpty() || existing.endsWith("\n")) "" else "\n"
            write(context, file.uri, existing + separator + lines + "\n")
            fresh.size
        }.getOrDefault(-1)
    }

    /** Creates a note with the screenshot, the user's note and the text read from it. */
    suspend fun sendScreenshot(context: Context, shot: Screenshot, note: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val settings = Graph.settings.settings.first()
            val root = vault(context, settings) ?: return@runCatching false
            val paths = paths(context, settings)
            val attachments = dirAt(root, paths.attachmentsFolder) ?: return@runCatching false
            val image = attachments.findFile(shot.displayName)
                ?: attachments.createFile(shot.mimeType, shot.displayName)?.also { target ->
                    context.contentResolver.openInputStream(screenshotUri(shot.id))!!.use { input ->
                        context.contentResolver.openOutputStream(target.uri)!!.use { input.copyTo(it) }
                    }
                }
                ?: return@runCatching false
            val notes = dirAt(root, paths.notesFolder) ?: return@runCatching false
            val taken = Instant.ofEpochMilli(shot.dateTaken).atZone(ZoneId.systemDefault())
            val title = context.getString(R.string.obsidian_note_title, taken.format(stamp))
            val found = Graph.db.screenshots().foundNow(shot.id)
            val name = image.name ?: shot.displayName
            val markdown = if (settings.noteTemplate.isBlank()) noteMarkdown(context, shot, note, name, taken.format(iso), found)
            else NoteTemplate.render(settings.noteTemplate, values(context, shot, note, name, taken.format(iso), found))
            val file = notes.findFile("$title.md") ?: notes.createFile("text/markdown", title) ?: return@runCatching false
            write(context, file.uri, markdown)
            true
        }.getOrDefault(false)
    }

    /** An image shared from another app ("Share → Capturas"): copied to attachments, with a note. */
    suspend fun sendShared(context: Context, source: Uri, note: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val settings = Graph.settings.settings.first()
            val root = vault(context, settings) ?: return@runCatching false
            val paths = paths(context, settings)
            val resolver = context.contentResolver
            val mime = resolver.getType(source) ?: "image/png"
            val name = resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "shared-${System.currentTimeMillis()}.${mime.substringAfter('/')}"
            val attachments = dirAt(root, paths.attachmentsFolder) ?: return@runCatching false
            val image = attachments.findFile(name) ?: attachments.createFile(mime, name)?.also { target ->
                resolver.openInputStream(source)!!.use { input -> resolver.openOutputStream(target.uri)!!.use { input.copyTo(it) } }
            } ?: return@runCatching false
            val now = java.time.ZonedDateTime.now()
            val notes = dirAt(root, paths.notesFolder) ?: return@runCatching false
            val title = context.getString(R.string.obsidian_note_title, now.format(stamp))
            val markdown = buildString {
                appendLine("---")
                appendLine("created: ${now.format(iso)}")
                appendLine("tags: [${context.getString(R.string.obsidian_tag)}]")
                appendLine("---")
                appendLine()
                appendLine("![[${image.name ?: name}]]")
                if (note.isNotBlank()) {
                    appendLine()
                    appendLine(note.trim())
                }
            }
            val file = notes.createFile("text/markdown", title) ?: return@runCatching false
            write(context, file.uri, markdown)
            true
        }.getOrDefault(false)
    }

    /** A note of its own in the notes folder. The same title is written again, not twice. */
    suspend fun writeNote(context: Context, title: String, markdown: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val settings = Graph.settings.settings.first()
            val root = vault(context, settings) ?: return@runCatching false
            val notes = dirAt(root, paths(context, settings).notesFolder) ?: return@runCatching false
            val file = notes.findFile("$title.md") ?: notes.createFile("text/markdown", title) ?: return@runCatching false
            write(context, file.uri, markdown)
            true
        }.getOrDefault(false)
    }

    suspend fun categoryName(context: Context, key: String?): String? = key?.let {
        CategoryKey.base(it)?.let { c -> context.getString(c.label) }
            ?: CategoryKey.customId(it)?.let { id -> Graph.db.categories().custom().first().firstOrNull { c -> c.id == id }?.name }
    }

    private suspend fun values(context: Context, shot: Screenshot, note: String, imageName: String, created: String, found: List<Found>) = mapOf(
        "title" to shot.title.ifBlank { TitleGuess.from(OcrLines.decode(shot.lines)) ?: shot.sourceApp.orEmpty() },
        "created" to created,
        "date" to created.substringBefore('T'),
        "app" to shot.sourceApp.orEmpty(),
        "category" to categoryName(context, shot.category).orEmpty(),
        "note" to note.trim(),
        "summary" to shot.summary,
        "image" to "![[$imageName]]",
        "links" to found.filter { it.type == FoundType.Link.name }.joinToString("\n") { "- [${it.display.escapeBrackets()}](${it.value})" },
        "text" to OcrLines.decode(shot.lines).map { it.text }.ifEmpty { shot.text.lines() }.filter { it.isNotBlank() }.joinToString("\n") { "> $it" },
    )

    private suspend fun noteMarkdown(
        context: Context,
        shot: Screenshot,
        note: String,
        imageName: String,
        created: String,
        found: List<Found>,
    ): String {
        val category = categoryName(context, shot.category)
        return buildString {
            appendLine("---")
            appendLine("created: $created")
            if (shot.title.isNotBlank()) appendLine("title: \"${shot.title.replace("\"", "'")}\"")
            shot.sourceApp?.let { appendLine("source: \"${it.replace("\"", "'")}\"") }
            category?.let { appendLine("category: \"${it.replace("\"", "'")}\"") }
            appendLine("tags: [${context.getString(R.string.obsidian_tag)}]")
            appendLine("---")
            appendLine()
            appendLine("![[$imageName]]")
            appendLine()
            if (shot.summary.isNotBlank()) {
                appendLine(shot.summary)
                appendLine()
            }
            if (note.isNotBlank()) {
                appendLine(note.trim())
                appendLine()
            }
            val links = found.filter { it.type == FoundType.Link.name }
            if (links.isNotEmpty()) {
                appendLine("## ${context.getString(R.string.obsidian_links_heading)}")
                links.forEach { appendLine("- [${it.display.escapeBrackets()}](${it.value})") }
                appendLine()
            }
            val lines = OcrLines.decode(shot.lines).map { it.text }.ifEmpty { shot.text.lines() }.filter { it.isNotBlank() }
            if (lines.isNotEmpty()) {
                appendLine("## ${context.getString(R.string.obsidian_text_heading)}")
                lines.forEach { appendLine("> $it") }
            }
        }
    }

    fun vault(context: Context, settings: AppSettings): DocumentFile? =
        settings.vaultUri?.let { DocumentFile.fromTreeUri(context, Uri.parse(it)) }?.takeIf { it.canWrite() }

    /** Folder at a vault-relative path, created if missing. */
    private fun dirAt(root: DocumentFile, path: String): DocumentFile? =
        path.split('/').filter { it.isNotBlank() }.fold(root as DocumentFile?) { dir, name ->
            dir?.let { it.findFile(name)?.takeIf { f -> f.isDirectory } ?: it.createDirectory(name) }
        }

    private fun fileAt(root: DocumentFile, path: String, mime: String): DocumentFile? {
        val parts = path.split('/').filter { it.isNotBlank() }
        val dir = dirAt(root, parts.dropLast(1).joinToString("/")) ?: return null
        val name = parts.last()
        // SAF adds the extension from the MIME type, so create without ".md"
        return dir.findFile(name) ?: dir.createFile(mime, name.removeSuffix(".md"))
    }

    private fun read(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""

    private fun write(context: Context, uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.encodeToByteArray()) }
    }

    private fun String.escapeBrackets() = replace("[", "\\[").replace("]", "\\]")
}
