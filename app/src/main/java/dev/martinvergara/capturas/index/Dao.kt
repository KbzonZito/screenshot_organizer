package dev.martinvergara.capturas.index

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

/** Light row for grids and lists: what a thumbnail needs, nothing more. */
data class Thumb(
    val id: Long,
    val dateTaken: Long,
    val width: Int,
    val height: Int,
    val sourceApp: String?,
    val sourcePackage: String?,
    val category: String?,
    val keepState: Int,
    val expiresAt: Long?,
    val analysisState: Int,
)

data class IdGeneration(val id: Long, val generation: Long)

/** A screenshot and a moment: when it was taken, or when to remind of it. */
data class IdTime(val id: Long, val at: Long)

data class NameId(val displayName: String, val id: Long)

data class AppCount(val sourceApp: String, val sourcePackage: String?, val count: Int)

data class CategoryCount(val category: String, val count: Int)

data class HashRow(val id: Long, val dHash: Long, val dateTaken: Long, val width: Int, val height: Int, val size: Long, val sourceApp: String?)

data class GroupedHash(@Embedded val row: HashRow, val dupGroup: Long)

data class ExpenseRow(@Embedded val expense: Expense, val sourceApp: String?, val sourcePackage: String?)

data class Totals(val count: Int, val bytes: Long?, val pending: Int)

internal const val THUMB = "id, dateTaken, width, height, sourceApp, sourcePackage, category, keepState, expiresAt, analysisState"
private const val HASH = "id, dHash, dateTaken, width, height, size, sourceApp"

@Dao
interface ScreenshotDao {
    // --- Sync with MediaStore

    @Query("SELECT id, generation FROM screenshots")
    suspend fun generations(): List<IdGeneration>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<Screenshot>)

    @Update(entity = Screenshot::class)
    suspend fun updateMedia(items: List<MediaFields>)

    @Query("UPDATE screenshots SET analysisState = ${Analysis.PENDING} WHERE id IN (:ids)")
    suspend fun markPending(ids: List<Long>)

    @Query("DELETE FROM screenshots WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)

    // --- Reading

    @Query("SELECT * FROM screenshots WHERE id = :id")
    fun observe(id: Long): Flow<Screenshot?>

    @Query("SELECT * FROM screenshots WHERE id = :id")
    suspend fun get(id: Long): Screenshot?

    @Query("SELECT * FROM screenshots WHERE id IN (:ids)")
    suspend fun getAll(ids: List<Long>): List<Screenshot>

    /** Grids load by pages; [ThumbQuery] builds the three queries of a list so they always agree. */
    @RawQuery(observedEntities = [Screenshot::class, CollectionItem::class])
    fun pagedThumbs(query: SupportSQLiteQuery): PagingSource<Int, Thumb>

    @RawQuery
    suspend fun ids(query: SupportSQLiteQuery): List<Long>

    @RawQuery(observedEntities = [Screenshot::class, CollectionItem::class])
    fun countOf(query: SupportSQLiteQuery): Flow<Int>

    @Query("SELECT $THUMB FROM screenshots WHERE vaulted = 0 ORDER BY dateTaken DESC, id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<Thumb>

    @Query(
        "SELECT * FROM screenshots WHERE reviewed = 0 AND analysisState = ${Analysis.DONE} AND keepState = ${Keep.NONE} " +
            "AND vaulted = 0 ORDER BY dateTaken DESC, id DESC LIMIT :limit",
    )
    suspend fun toReview(limit: Int): List<Screenshot>

    @Query(
        "SELECT COUNT(*) FROM screenshots WHERE reviewed = 0 AND analysisState = ${Analysis.DONE} AND keepState = ${Keep.NONE} " +
            "AND vaulted = 0 AND dateTaken > :since",
    )
    fun toReviewCount(since: Long): Flow<Int>

    @Query(
        "SELECT sourceApp, MAX(sourcePackage) AS sourcePackage, COUNT(*) AS count FROM screenshots " +
            "WHERE sourceApp IS NOT NULL AND vaulted = 0 GROUP BY sourceApp ORDER BY count DESC",
    )
    fun apps(): Flow<List<AppCount>>

    @Query("SELECT category, COUNT(*) AS count FROM screenshots WHERE category IS NOT NULL AND vaulted = 0 GROUP BY category")
    fun categoryCounts(): Flow<List<CategoryCount>>

    @Query("SELECT COUNT(*) AS count, SUM(size) AS bytes, SUM(analysisState = ${Analysis.PENDING}) AS pending FROM screenshots WHERE vaulted = 0")
    fun totals(): Flow<Totals>

    @Query("SELECT COUNT(*) FROM screenshots")
    suspend fun count(): Int

    // --- Analysis queue

    @Query("SELECT * FROM screenshots WHERE analysisState = ${Analysis.PENDING} ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun pending(limit: Int): List<Screenshot>

    @Query("SELECT * FROM screenshots WHERE analysisState = ${Analysis.PENDING} AND dateTaken < :before ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun pendingTakenBefore(limit: Int, before: Long): List<Screenshot>

    @Query("SELECT COUNT(*) FROM screenshots WHERE analysisState = ${Analysis.PENDING}")
    suspend fun pendingCount(): Int

    @Update(entity = Screenshot::class)
    suspend fun updateAnalysis(item: AnalysisFields): Int

    @Query("UPDATE screenshots SET analysisState = :state WHERE id = :id")
    suspend fun setAnalysisState(id: Long, state: Int)

    /**
     * Writes only what the analysis found: the user may have sorted or kept it while it was being read.
     * False when the screenshot is no longer in the index.
     */
    @Transaction
    suspend fun saveAnalysis(item: Screenshot, found: List<Found>): Boolean {
        val updated = updateAnalysis(
            AnalysisFields(
                item.id, item.analysisState, item.text, item.lines, item.labels, item.dHash,
                item.hasLink, item.hasDate, item.hasPlace,
            ),
        )
        if (updated == 0) return false
        item.category?.let { setAutoCategory(item.id, it, item.categoryConfidence) }
        deleteFound(item.id)
        insertFound(found)
        return true
    }

    @Query("DELETE FROM found WHERE screenshotId = :id AND ai = 0")
    suspend fun deleteFound(id: Long)

    @Query("DELETE FROM found WHERE screenshotId = :id AND ai = 1")
    suspend fun deleteFoundByAi(id: Long)

    @Insert
    suspend fun insertFound(found: List<Found>)

    @Query("SELECT * FROM found WHERE screenshotId = :id ORDER BY type, id")
    fun found(id: Long): Flow<List<Found>>

    @Query("SELECT * FROM found WHERE screenshotId = :id ORDER BY type, id")
    suspend fun foundNow(id: Long): List<Found>

    /** By batches (id after the last one seen): with their text, thousands of rows don't fit in memory. */
    @Query(
        "SELECT * FROM screenshots WHERE analysisState = ${Analysis.DONE} AND categoryManual = 0 AND id > :after " +
            "ORDER BY id LIMIT :limit",
    )
    suspend fun autoClassified(after: Long, limit: Int): List<Screenshot>

    @Query("SELECT * FROM screenshots WHERE analysisState = ${Analysis.DONE} AND text != '' AND id > :after ORDER BY id LIMIT :limit")
    suspend fun analyzed(after: Long, limit: Int): List<Screenshot>

    @Query("SELECT id FROM screenshots WHERE analysisState = ${Analysis.DONE} AND categoryManual = 1")
    suspend fun sortedByHand(): List<Long>

    // --- User decisions

    @Query("UPDATE screenshots SET category = :category, categoryManual = 1, categoryConfidence = 1, reviewed = 1 WHERE id IN (:ids)")
    suspend fun setCategory(ids: List<Long>, category: String)

    @Query("UPDATE screenshots SET category = :category, categoryConfidence = :confidence WHERE id = :id AND categoryManual = 0")
    suspend fun setAutoCategory(id: Long, category: String, confidence: Float)

    @Query("UPDATE screenshots SET reviewed = 1 WHERE id IN (:ids)")
    suspend fun markReviewed(ids: List<Long>)

    @Query("UPDATE screenshots SET keepState = :state, expiresAt = :expiresAt WHERE id IN (:ids)")
    suspend fun setKeep(ids: List<Long>, state: Int, expiresAt: Long?)

    @Query("UPDATE screenshots SET note = :note WHERE id = :id")
    suspend fun setNote(id: Long, note: String)

    /** Into the vault. A temporary one stops being temporary: nothing in there should leave on its own. */
    @Query(
        "UPDATE screenshots SET vaulted = 1, reviewed = 1, expiresAt = NULL, " +
            "keepState = CASE keepState WHEN ${Keep.TEMPORARY} THEN ${Keep.NONE} ELSE keepState END WHERE id IN (:ids)",
    )
    suspend fun putInVault(ids: List<Long>)

    @Query("UPDATE screenshots SET vaulted = 0 WHERE id IN (:ids)")
    suspend fun takeOutOfVault(ids: List<Long>)

    /** Back to the review deck, after "Undo". */
    @Query("UPDATE screenshots SET reviewed = 0, keepState = ${Keep.NONE}, expiresAt = NULL WHERE id = :id")
    suspend fun unreview(id: Long)

    @Query("SELECT $THUMB FROM screenshots WHERE category = :category AND vaulted = 0 ORDER BY dateTaken DESC, id DESC LIMIT :limit")
    fun latestOf(category: String, limit: Int): Flow<List<Thumb>>

    @Query("SELECT id, dateTaken AS at FROM screenshots WHERE vaulted = 0 ORDER BY dateTaken DESC, id DESC LIMIT 1")
    fun newest(): Flow<IdTime?>

    @Query("UPDATE screenshots SET remindAt = :at WHERE id = :id")
    suspend fun setReminder(id: Long, at: Long?)

    @Query("SELECT id, remindAt AS at FROM screenshots WHERE remindAt IS NOT NULL")
    suspend fun reminders(): List<IdTime>

    /** Reads every screenshot again, for what older versions didn't look for (codes). */
    @Query("UPDATE screenshots SET analysisState = ${Analysis.PENDING}")
    suspend fun readAllAgain()

    @Query("SELECT id FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :now")
    suspend fun expired(now: Long): List<Long>

    @Query("SELECT id FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :now")
    fun observeExpired(now: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :until")
    suspend fun expiringBefore(until: Long): Int

    // --- Albums and putting back together

    @Query("UPDATE screenshots SET moved = 1 WHERE id IN (:ids)")
    suspend fun setMoved(ids: List<Long>)

    @Query("SELECT id FROM screenshots WHERE moved = 1")
    suspend fun movedIds(): List<Long>

    @Query("UPDATE screenshots SET sourceApp = :app, sourcePackage = :pkg WHERE id = :id")
    suspend fun setSource(id: Long, app: String?, pkg: String?)

    /** What the week left, for its note. Temporary ones are on their way out: not listed. */
    @Query(
        "SELECT * FROM screenshots WHERE vaulted = 0 AND keepState != ${Keep.TEMPORARY} AND dateTaken >= :from AND dateTaken < :until " +
            "ORDER BY category, dateTaken LIMIT 500",
    )
    suspend fun takenBetween(from: Long, until: Long): List<Screenshot>

    // --- Shoebox AI. The vault never takes part

    @Query("UPDATE screenshots SET title = :title, summary = :summary, aiState = ${Ai.DONE} WHERE id = :id AND aiState != ${Ai.NEVER}")
    suspend fun saveAi(id: Long, title: String, summary: String)

    @Query("UPDATE screenshots SET aiState = :state WHERE id IN (:ids)")
    suspend fun setAiState(ids: List<Long>, state: Int)

    @Query("UPDATE screenshots SET aiState = ${Ai.NONE} WHERE aiState = ${Ai.SENT}")
    suspend fun forgetSentToAi()

    @Query(
        "SELECT * FROM screenshots WHERE vaulted = 0 AND analysisState = ${Analysis.DONE} AND aiState = ${Ai.NONE} AND id < :before " +
            "AND length(text) > 20 AND (sourceApp IS NULL OR sourceApp NOT IN (:blocked)) ORDER BY id DESC LIMIT :limit",
    )
    suspend fun unreadByAi(before: Long, blocked: List<String>, limit: Int): List<Screenshot>

    @Query(
        "SELECT COUNT(*) FROM screenshots WHERE vaulted = 0 AND analysisState = ${Analysis.DONE} AND aiState = ${Ai.NONE} " +
            "AND length(text) > 20 AND (sourceApp IS NULL OR sourceApp NOT IN (:blocked))",
    )
    fun unreadByAiCount(blocked: List<String>): Flow<Int>

    @Query(
        "SELECT * FROM screenshots WHERE vaulted = 0 AND aiState != ${Ai.NEVER} AND analysisState = ${Analysis.DONE} " +
            "AND dateTaken BETWEEN :from AND :until AND (sourceApp IS NULL OR sourceApp NOT IN (:blocked)) " +
            "AND id IN (SELECT rowid FROM screenshots_fts WHERE screenshots_fts MATCH :match) ORDER BY dateTaken DESC LIMIT 200",
    )
    suspend fun candidates(match: String, from: Long, until: Long, blocked: List<String>): List<Screenshot>

    /** For proposing collections: only titles and dates leave. */
    @Query(
        "SELECT * FROM screenshots WHERE vaulted = 0 AND title != '' AND aiState = ${Ai.DONE} " +
            "AND (sourceApp IS NULL OR sourceApp NOT IN (:blocked)) ORDER BY dateTaken DESC LIMIT :limit",
    )
    suspend fun titled(blocked: List<String>, limit: Int): List<Screenshot>

    // --- Backup

    @Query("SELECT * FROM screenshots WHERE categoryManual = 1 OR aiState = ${Ai.NEVER} OR title != '' OR moved = 1 OR id IN (SELECT screenshotId FROM collection_items) OR keepState != ${Keep.NONE} OR note != '' OR vaulted = 1 OR remindAt IS NOT NULL OR id IN (SELECT screenshotId FROM expenses WHERE manual = 1 OR excluded = 1)")
    suspend fun getAllWithUserData(): List<Screenshot>

    @Query("SELECT displayName, id FROM screenshots")
    suspend fun names(): List<NameId>

    suspend fun idsByName(): Map<String, Long> = names().associate { it.displayName to it.id }

    // --- Duplicates (see DuplicateIndex)

    @Query("SELECT $HASH FROM screenshots WHERE dHash IS NOT NULL ORDER BY dateTaken")
    suspend fun hashes(): List<HashRow>

    @Query("SELECT $HASH FROM screenshots WHERE id = :id AND dHash IS NOT NULL")
    suspend fun hashOf(id: Long): HashRow?

    @Query("SELECT $HASH FROM screenshots WHERE dHash = :hash AND width = :width AND height = :height AND id != :id")
    suspend fun sameHash(id: Long, hash: Long, width: Int, height: Int): List<HashRow>

    @Query(
        "SELECT $HASH FROM screenshots WHERE dateTaken BETWEEN :from AND :until AND dHash IS NOT NULL " +
            "AND width = :width AND height = :height AND id != :id",
    )
    suspend fun hashesBetween(id: Long, from: Long, until: Long, width: Int, height: Int): List<HashRow>

    @Query("SELECT $HASH FROM screenshots WHERE dupGroup IN (:groups) AND dHash IS NOT NULL")
    suspend fun inGroups(groups: List<Long>): List<HashRow>

    @Query("SELECT DISTINCT dupGroup FROM screenshots WHERE id IN (:ids) AND dupGroup IS NOT NULL")
    suspend fun groupsOf(ids: List<Long>): List<Long>

    @Query("UPDATE screenshots SET dupGroup = NULL WHERE dupGroup IN (:groups)")
    suspend fun clearGroups(groups: List<Long>)

    @Query("UPDATE screenshots SET dupGroup = NULL WHERE dupGroup IS NOT NULL")
    suspend fun clearAllGroups()

    @Query("UPDATE screenshots SET dupGroup = :group WHERE id IN (:ids)")
    suspend fun setGroup(ids: List<Long>, group: Long)

    @Query("SELECT $HASH, dupGroup FROM screenshots WHERE dupGroup IS NOT NULL AND dHash IS NOT NULL AND vaulted = 0")
    fun grouped(): Flow<List<GroupedHash>>
}

@Dao
interface ExpenseDao {
    @Query(
        "SELECT e.*, s.sourceApp, s.sourcePackage FROM expenses e JOIN screenshots s ON s.id = e.screenshotId " +
            "WHERE e.excluded = 0 AND s.vaulted = 0 AND (s.category = 'Receipt' OR e.manual = 1) ORDER BY e.at DESC, e.screenshotId DESC",
    )
    fun all(): Flow<List<ExpenseRow>>

    @Query("SELECT * FROM expenses WHERE screenshotId IN (:ids)")
    suspend fun of(ids: List<Long>): List<Expense>

    @Upsert
    suspend fun save(expense: Expense)

    /** Read from the text: never replaces what the user corrected. */
    @Transaction
    suspend fun saveRead(screenshotId: Long, read: Expense?) {
        val known = of(listOf(screenshotId)).firstOrNull()
        if (known?.manual == true || known?.excluded == true) return
        if (read != null) save(read) else if (known != null) delete(screenshotId)
    }

    @Query("DELETE FROM expenses WHERE screenshotId = :id")
    suspend fun delete(id: Long)
}

@Dao
interface LinkDao {
    @Query("SELECT * FROM links ORDER BY savedAt DESC, url")
    fun all(): Flow<List<SavedLink>>

    @Query("SELECT * FROM links WHERE sentAt IS NULL ORDER BY savedAt")
    suspend fun unsent(): List<SavedLink>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(links: List<SavedLink>): List<Long>

    @Query("UPDATE links SET sentAt = :at WHERE url IN (:urls)")
    suspend fun markSent(urls: List<String>, at: Long)

    @Delete
    suspend fun delete(link: SavedLink)
}

data class CollectionRow(
    val id: Long, val name: String, val createdAt: Long, val count: Int,
    /** The newest one, for the cover. */
    val cover: Long?,
)

@Dao
interface CollectionDao {
    @Query(
        "SELECT c.id, c.name, c.createdAt, COUNT(s.id) AS count, " +
            "(SELECT s2.id FROM collection_items i2 JOIN screenshots s2 ON s2.id = i2.screenshotId WHERE i2.collectionId = c.id AND s2.vaulted = 0 " +
            "ORDER BY s2.dateTaken DESC, s2.id DESC LIMIT 1) AS cover " +
            "FROM collections c LEFT JOIN collection_items i ON i.collectionId = c.id " +
            "LEFT JOIN screenshots s ON s.id = i.screenshotId AND s.vaulted = 0 GROUP BY c.id ORDER BY c.createdAt DESC, c.id DESC",
    )
    fun all(): Flow<List<CollectionRow>>

    @Query("SELECT * FROM collections")
    suspend fun allNow(): List<Collection>

    @Query("SELECT * FROM collections WHERE id = :id")
    fun observe(id: Long): Flow<Collection?>

    @Query("SELECT collectionId FROM collection_items WHERE screenshotId = :id")
    suspend fun of(id: Long): List<Long>

    @Query("SELECT * FROM collection_items")
    suspend fun items(): List<CollectionItem>

    @Insert
    suspend fun insert(collection: Collection): Long

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    /** Only the group: its screenshots stay. */
    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(items: List<CollectionItem>)

    suspend fun add(id: Long, shots: kotlin.collections.Collection<Long>) = add(shots.map { CollectionItem(id, it) })

    @Query("DELETE FROM collection_items WHERE collectionId = :id AND screenshotId IN (:shots)")
    suspend fun remove(id: Long, shots: List<Long>)
}

@Dao
interface SearchDao {
    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC, id DESC")
    fun all(): Flow<List<SavedSearch>>

    @Insert
    suspend fun insert(search: SavedSearch): Long

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Expired temporary screenshots, looked at again every minute while someone is watching. */
@OptIn(ExperimentalCoroutinesApi::class)
fun ScreenshotDao.expiredNow(): Flow<List<Long>> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(60_000)
    }
}.flatMapLatest(::observeExpired).distinctUntilChanged()

@Dao
interface CategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY name")
    fun custom(): Flow<List<CustomCategory>>

    @Insert
    suspend fun insert(category: CustomCategory): Long

    @Update
    suspend fun update(category: CustomCategory)

    @Delete
    suspend fun delete(category: CustomCategory)

    @Query("UPDATE screenshots SET category = NULL, categoryManual = 0, analysisState = ${Analysis.PENDING} WHERE category = :key")
    suspend fun releaseScreenshots(key: String)

    @Query("DELETE FROM rules WHERE category = :key")
    suspend fun deleteRulesFor(key: String)

    @Query("SELECT * FROM category_prefs")
    fun prefs(): Flow<List<CategoryPrefs>>

    @Query("SELECT * FROM category_prefs")
    suspend fun prefsNow(): List<CategoryPrefs>

    @Upsert
    suspend fun setPrefs(prefs: CategoryPrefs)

    @Query("SELECT * FROM rules ORDER BY createdAt DESC")
    fun rules(): Flow<List<Rule>>

    @Query("SELECT * FROM rules WHERE enabled = 1")
    suspend fun enabledRules(): List<Rule>

    @Insert
    suspend fun insertRule(rule: Rule): Long

    @Update
    suspend fun updateRule(rule: Rule)

    @Delete
    suspend fun deleteRule(rule: Rule)
}
