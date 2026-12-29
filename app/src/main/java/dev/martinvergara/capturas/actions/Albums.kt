package dev.martinvergara.capturas.actions

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.media.IMAGES
import dev.martinvergara.capturas.media.screenshotUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Moving screenshots to an album of the Gallery, only when the user asks: categories never move files. */
object Albums {
    /** Folders right under Pictures, the most used first. */
    suspend fun names(context: Context): List<String> = withContext(Dispatchers.IO) {
        val counts = HashMap<String, Int>()
        val path = MediaStore.Images.Media.RELATIVE_PATH
        context.contentResolver.query(IMAGES, arrayOf(path), "$path LIKE ?", arrayOf("Pictures/%"), null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0).removePrefix("Pictures/").trim('/')
                if (name.isNotBlank() && '/' !in name && !name.contains("Screenshots", ignoreCase = true)) counts.merge(name, 1, Int::plus)
            }
        }
        counts.entries.sortedByDescending { it.value }.map { it.key }
    }

    /** What a folder can be called. */
    fun clean(name: String) = name.replace(Regex("""[\\/:*?"<>|\n]"""), " ").trim().trim('.').take(60)

    /** After the system has given permission to write these files. Returns how many moved. */
    suspend fun move(context: Context, ids: Collection<Long>, album: String): Int = withContext(Dispatchers.IO) {
        // First, so that a sync in the middle doesn't take them for deleted
        Graph.db.screenshots().setMoved(ids.toList())
        val values = ContentValues().apply { put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$album/") }
        ids.count { id -> runCatching { context.contentResolver.update(screenshotUri(id), values, null, null) > 0 }.getOrDefault(false) }
    }
}
