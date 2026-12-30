package dev.martinvergara.capturas.actions

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.index.Ai
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.index.Collection
import dev.martinvergara.capturas.index.SavedSearch
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.CategoryPrefs
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.index.SavedLink
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.settings.BoxStyle
import dev.martinvergara.capturas.work.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Backup of what can't be rebuilt from the photos: categories and rules made by the user, and per
 * screenshot the hand-picked category, kept/temporary, notes, vault, reminders and corrected
 * amounts; plus saved links and the look of the app. Screenshots are matched by file
 * name on import, so it also moves to a new phone with the screenshots copied over.
 */
object Backup {
    @Serializable
    data class File(
        /** Files from before 0.6 don't say it: those are 1. Newer fields have defaults, so any version reads the ones before it. */
        val version: Int = 1,
        val categories: List<Cat> = emptyList(),
        val rules: List<R> = emptyList(),
        val prefs: List<P> = emptyList(),
        val screenshots: List<S> = emptyList(),
        val links: List<L> = emptyList(),
        val style: BoxStyle? = null,
        val myStyle: BoxStyle? = null,
        /** Since 0.7. */
        val collections: List<C> = emptyList(),
        val searches: List<Q> = emptyList(),
        val noteTemplate: String = "",
    )

    @Serializable data class Cat(val id: Long, val name: String, val icon: String)
    @Serializable data class R(val field: String, val value: String, val category: String, val enabled: Boolean, val createdAt: Long)
    @Serializable data class P(val category: String, val temporaryDays: Int?)
    @Serializable data class S(
        val name: String, val category: String?, val manual: Boolean, val keep: Int, val expiresAt: Long?, val note: String,
        val vault: Boolean = false, val remindAt: Long? = null, val expense: E? = null,
        val title: String = "", val summary: String = "", val noAi: Boolean = false, val moved: Boolean = false,
    )
    /** [items]: file names, like everything else about screenshots here. */
    @Serializable data class C(val name: String, val createdAt: Long, val items: List<String>)
    @Serializable data class Q(val name: String, val filter: String, val createdAt: Long)
    @Serializable data class E(val merchant: String, val cents: Long, val currency: String, val at: Long, val excluded: Boolean)
    @Serializable data class L(val url: String, val display: String, val app: String?, val takenAt: Long, val savedAt: Long, val sentAt: Long?)

    private const val VERSION = 3
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; prettyPrint = true }

    suspend fun export(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val file = collect()
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(encode(file).encodeToByteArray()) }
        file.screenshots.size
    }

    fun encode(file: File): String = json.encodeToString(file)

    suspend fun collect(db: AppDatabase = Graph.db): File {
        val settings = Graph.settings.settings.first()
        val shots = db.screenshots().getAllWithUserData()
        val expenses = shots.map { it.id }.chunked(500).flatMap { db.expenses().of(it) }.filter { it.manual || it.excluded }.associateBy { it.screenshotId }
        return File(
            version = VERSION,
            categories = db.categories().custom().first().map { Cat(it.id, it.name, it.icon) },
            rules = db.categories().rules().first().map { R(it.field, it.value, it.category, it.enabled, it.createdAt) },
            prefs = db.categories().prefsNow().map { P(it.category, it.temporaryDays) },
            screenshots = shots.map { s ->
                S(
                    s.displayName, s.category, s.categoryManual, s.keepState, s.expiresAt, s.note, s.vaulted, s.remindAt,
                    expenses[s.id]?.let { E(it.merchant, it.cents, it.currency, it.at, it.excluded) },
                    s.title, s.summary, s.aiState == Ai.NEVER, s.moved,
                )
            },
            links = db.links().all().first().map { L(it.url, it.display, it.sourceApp, it.takenAt, it.savedAt, it.sentAt) },
            style = settings.style,
            myStyle = settings.myStyle,
            collections = db.collections().items().groupBy { it.collectionId }.let { items ->
                val names = shots.associate { it.id to it.displayName }
                db.collections().allNow().map { c -> C(c.name, c.createdAt, items[c.id].orEmpty().mapNotNull { names[it.screenshotId] }) }
            },
            searches = db.searches().all().first().map { Q(it.name, it.filter, it.createdAt) },
            noteTemplate = settings.noteTemplate,
        )
    }

    /** Returns how many screenshots got their data back. */
    suspend fun import(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val file = decode(text)
        val restored = restore(file)
        Graph.settings.update { it.copy(style = file.style ?: it.style, myStyle = file.myStyle ?: it.myStyle, noteTemplate = file.noteTemplate.ifBlank { it.noteTemplate }) }
        Reminders.scheduleAll(context)
        restored
    }

    fun decode(text: String): File = json.decodeFromString(text)

    suspend fun restore(file: File, db: AppDatabase = Graph.db): Int {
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
                if (s.vault) dao.putInVault(listOf(id))
                s.remindAt?.let { dao.setReminder(id, it) }
                s.expense?.let { db.expenses().save(Expense(id, it.merchant, it.cents, it.currency, it.at, manual = true, excluded = it.excluded)) }
                if (s.title.isNotBlank() || s.summary.isNotBlank()) dao.saveAi(id, s.title, s.summary)
                if (s.noAi) dao.setAiState(listOf(id), Ai.NEVER)
                if (s.moved) dao.setMoved(listOf(id))
                restored++
            }
            val collections = db.collections().allNow()
            file.collections.forEach { c ->
                val id = collections.firstOrNull { it.name.equals(c.name, ignoreCase = true) }?.id
                    ?: db.collections().insert(Collection(name = c.name, createdAt = c.createdAt))
                db.collections().add(id, c.items.mapNotNull { byName[it] })
            }
            val searches = db.searches().all().first()
            file.searches.forEach { q ->
                // Categories of the user have new ids here
                val filter = SearchFilter.decode(q.filter)?.let { it.copy(category = key(it.category)).encode() } ?: return@forEach
                if (searches.none { it.name == q.name && it.filter == filter }) db.searches().insert(SavedSearch(name = q.name, filter = filter, createdAt = q.createdAt))
            }
            db.links().insert(file.links.map { SavedLink(it.url, it.display, it.app, it.takenAt, it.savedAt, it.sentAt) })
        }
        return restored
    }
}
