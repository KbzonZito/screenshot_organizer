package dev.martinvergara.capturas.actions

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.index.CategoryPrefs
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.model.CategoryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Backup of what can't be rebuilt from the photos: categories and rules made by the user, and per
 * screenshot the hand-picked category, kept/temporary and notes. Screenshots are matched by file
 * name on import, so it also moves to a new phone with the screenshots copied over.
 */
object Backup {
    @Serializable
    data class File(
        val version: Int = 1,
        val categories: List<Cat> = emptyList(),
        val rules: List<R> = emptyList(),
        val prefs: List<P> = emptyList(),
        val screenshots: List<S> = emptyList(),
    )

    @Serializable data class Cat(val id: Long, val name: String, val icon: String)
    @Serializable data class R(val field: String, val value: String, val category: String, val enabled: Boolean, val createdAt: Long)
    @Serializable data class P(val category: String, val temporaryDays: Int?)
    @Serializable data class S(val name: String, val category: String?, val manual: Boolean, val keep: Int, val expiresAt: Long?, val note: String)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    suspend fun export(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val db = Graph.db
        val shots = db.screenshots().getAllWithUserData()
        val file = File(
            categories = db.categories().custom().first().map { Cat(it.id, it.name, it.icon) },
            rules = db.categories().rules().first().map { R(it.field, it.value, it.category, it.enabled, it.createdAt) },
            prefs = db.categories().prefsNow().map { P(it.category, it.temporaryDays) },
            screenshots = shots.map { S(it.displayName, it.category, it.categoryManual, it.keepState, it.expiresAt, it.note) },
        )
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.encodeToString(file).encodeToByteArray()) }
        shots.size
    }

    /** Returns how many screenshots got their data back. */
    suspend fun import(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val file = json.decodeFromString<File>(text)
        val db = Graph.db
        var restored = 0
        db.withTransaction {
            val existing = db.categories().custom().first()
            // Custom categories get new ids here: map old keys to new ones (same name = same category)
            val keys = HashMap<String, String>()
            file.categories.forEach { c ->
                val id = existing.firstOrNull { it.name.equals(c.name, ignoreCase = true) }?.id
                    ?: db.categories().insert(CustomCategory(name = c.name, icon = c.icon))
                keys[CategoryKey.custom(c.id)] = CategoryKey.custom(id)
            }
            fun key(k: String?) = k?.let { keys[it] ?: it }
            val rules = db.categories().rules().first()
            file.rules.forEach { r ->
                val category = key(r.category)!!
                if (rules.none { it.field == r.field && it.value == r.value && it.category == category }) {
                    db.categories().insertRule(Rule(field = r.field, value = r.value, category = category, enabled = r.enabled, createdAt = r.createdAt))
                }
            }
            file.prefs.forEach { db.categories().setPrefs(CategoryPrefs(key(it.category)!!, it.temporaryDays)) }
            val byName = db.screenshots().idsByName()
            file.screenshots.forEach { s ->
                val id = byName[s.name] ?: return@forEach
                val dao = db.screenshots()
                if (s.manual && s.category != null) dao.setCategory(listOf(id), key(s.category)!!)
                if (s.keep != Keep.NONE) dao.setKeep(listOf(id), s.keep, s.expiresAt)
                if (s.note.isNotBlank()) dao.setNote(id, s.note)
                restored++
            }
        }
        restored
    }
}
