package dev.martinvergara.capturas.media

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import dev.martinvergara.capturas.analysis.DuplicateIndex
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.MediaFields
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.index.ScreenshotDao
import dev.martinvergara.capturas.media.ScreenshotNames.takenAtMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

val IMAGES: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

fun screenshotUri(id: Long): Uri = ContentUris.withAppendedId(IMAGES, id)

/** What one sync changed. [fresh] are new screenshots taken moments ago (not old ones found later). */
data class SyncResult(val added: List<Long>, val changed: List<Long>, val removed: Int, val fresh: List<Long>) {
    val isEmpty get() = added.isEmpty() && changed.isEmpty() && removed == 0
}

/**
 * Keeps the index in step with MediaStore. Every sync lists the ids of all screenshots (one cheap
 * column) and compares generations: new rows are inserted, edited ones refreshed and queued for
 * analysis again, and the ones deleted from the Gallery leave the index.
 */
class MediaIndex(private val context: Context, private val dao: ScreenshotDao, private val duplicates: DuplicateIndex, private val apps: InstalledApps) {
    private val mutex = Mutex()

    suspend fun sync(extraFolders: List<String> = emptyList()): SyncResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val inFolders = query(extraFolders)
            val listed = inFolders.mapTo(HashSet()) { it.id }
            // Moved to an album from here: looked for by id, wherever they are
            val moved = dao.movedIds().filter { it !in listed }.chunked(500).flatMap { ids ->
                query("${MediaStore.Images.Media._ID} IN (${ids.joinToString()})", emptyArray())
            }
            val rows = inFolders + moved
            val known = dao.generations().associate { it.id to it.generation }
            val now = System.currentTimeMillis()

            val added = rows.filter { it.id !in known }
            val changed = rows.filter { r -> known[r.id]?.let { it != r.generation } == true }
            val gone = known.keys - rows.mapTo(HashSet()) { it.id }

            added.chunked(500).forEach { chunk -> dao.insertAll(chunk.map { it.toScreenshot() }) }
            if (changed.isNotEmpty()) {
                changed.chunked(500).forEach { chunk ->
                    dao.updateMedia(chunk)
                    dao.markPending(chunk.map { it.id })
                }
            }
            if (gone.isNotEmpty()) duplicates.delete(gone.toList())

            // A first sync finds the whole history: nothing in it is "fresh"
            val fresh = if (known.isEmpty()) emptyList() else added.filter { now - it.dateTaken < FRESH_MS }.map { it.id }
            SyncResult(added.map { it.id }, changed.map { it.id }, gone.size, fresh)
        }
    }

    private fun query(extraFolders: List<String>): List<MediaFields> {
        val folders = listOf("%Screenshots%") + extraFolders.map { "${it.trimEnd('/')}/%" }
        return query(folders.joinToString(" OR ") { "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?" }, folders.toTypedArray())
    }

    private fun query(selection: String, args: Array<String>): List<MediaFields> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.GENERATION_MODIFIED,
        )
        val out = ArrayList<MediaFields>()
        context.contentResolver.query(IMAGES, projection, selection, args, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(projection[0])
            val name = c.getColumnIndexOrThrow(projection[1])
            val path = c.getColumnIndexOrThrow(projection[2])
            val taken = c.getColumnIndexOrThrow(projection[3])
            val added = c.getColumnIndexOrThrow(projection[4])
            val size = c.getColumnIndexOrThrow(projection[5])
            val width = c.getColumnIndexOrThrow(projection[6])
            val height = c.getColumnIndexOrThrow(projection[7])
            val mime = c.getColumnIndexOrThrow(projection[8])
            val gen = c.getColumnIndexOrThrow(projection[9])
            while (c.moveToNext()) {
                val displayName = c.getString(name) ?: continue
                val parsed = ScreenshotNames.parse(displayName)
                val app = AppAliases.normalize(parsed.app)
                val date = c.getLong(taken).takeIf { it > 0 }
                    ?: parsed.takenAtMillis()
                    ?: (c.getLong(added) * 1000)
                out += MediaFields(
                    id = c.getLong(id),
                    displayName = displayName,
                    relativePath = c.getString(path) ?: "",
                    dateTaken = date,
                    size = c.getLong(size),
                    width = c.getInt(width),
                    height = c.getInt(height),
                    mimeType = c.getString(mime) ?: "image/*",
                    generation = c.getLong(gen),
                    sourceApp = app,
                    sourcePackage = apps.packageFor(parsed.app),
                )
            }
        }
        return out
    }

    private fun MediaFields.toScreenshot() = Screenshot(
        id = id, displayName = displayName, relativePath = relativePath, dateTaken = dateTaken, size = size,
        width = width, height = height, mimeType = mimeType, generation = generation, sourceApp = sourceApp,
        sourcePackage = sourcePackage, analysisState = Analysis.PENDING,
    )

    companion object {
        /** A screenshot added this long after it was taken still counts as just taken. */
        const val FRESH_MS = 5 * 60 * 1000L
    }
}

/**
 * Visible app name → installed package, to show the app's icon. One UI writes the label in the
 * phone's language, which is the same label the launcher shows, so launcher labels match it.
 */
class InstalledApps(private val context: Context) {
    @Volatile private var byLabel: Map<String, String>? = null

    fun packageFor(label: String?): String? {
        if (label == null) return null
        val map = byLabel ?: load().also { byLabel = it }
        return map[label.lowercase()] ?: map[AppAliases.normalize(label)?.lowercase()]
    }

    fun refresh() {
        byLabel = null
    }

    private fun load(): Map<String, String> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION") // the flags overload needs Android 13
        return pm.queryIntentActivities(launcher, 0).associate {
            it.loadLabel(pm).toString().lowercase() to it.activityInfo.packageName
        }
    }
}
