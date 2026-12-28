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

data class NameId(val displayName: String, val id: Long)

data class AppCount(val sourceApp: String, val sourcePackage: String?, val count: Int)

data class CategoryCount(val category: String, val count: Int)

data class HashRow(val id: Long, val dHash: Long, val dateTaken: Long, val width: Int, val height: Int, val size: Long, val sourceApp: String?)

data class GroupedHash(@Embedded val row: HashRow, val dupGroup: Long)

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
    @RawQuery(observedEntities = [Screenshot::class])
    fun pagedThumbs(query: SupportSQLiteQuery): PagingSource<Int, Thumb>

    @RawQuery
    suspend fun ids(query: SupportSQLiteQuery): List<Long>

    @RawQuery(observedEntities = [Screenshot::class])
    fun countOf(query: SupportSQLiteQuery): Flow<Int>

    @Query("SELECT $THUMB FROM screenshots ORDER BY dateTaken DESC, id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<Thumb>

    @Query(
        "SELECT $THUMB FROM screenshots WHERE reviewed = 0 AND analysisState = ${Analysis.DONE} " +
            "AND dateTaken > :since ORDER BY dateTaken DESC LIMIT 30",
    )
    fun justIn(since: Long): Flow<List<Thumb>>

    @Query(
        "SELECT sourceApp, MAX(sourcePackage) AS sourcePackage, COUNT(*) AS count FROM screenshots " +
            "WHERE sourceApp IS NOT NULL GROUP BY sourceApp ORDER BY count DESC",
    )
    fun apps(): Flow<List<AppCount>>

    @Query("SELECT category, COUNT(*) AS count FROM screenshots WHERE category IS NOT NULL GROUP BY category")
    fun categoryCounts(): Flow<List<CategoryCount>>

    @Query("SELECT COUNT(*) AS count, SUM(size) AS bytes, SUM(analysisState = ${Analysis.PENDING}) AS pending FROM screenshots")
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

    @Query("DELETE FROM found WHERE screenshotId = :id")
    suspend fun deleteFound(id: Long)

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

    @Query("SELECT id FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :now")
    suspend fun expired(now: Long): List<Long>

    @Query("SELECT id FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :now")
    fun observeExpired(now: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM screenshots WHERE keepState = ${Keep.TEMPORARY} AND expiresAt <= :until")
    suspend fun expiringBefore(until: Long): Int

    // --- Backup

    @Query("SELECT * FROM screenshots WHERE categoryManual = 1 OR keepState != ${Keep.NONE} OR note != ''")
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

    @Query("SELECT $HASH, dupGroup FROM screenshots WHERE dupGroup IS NOT NULL AND dHash IS NOT NULL")
    fun grouped(): Flow<List<GroupedHash>>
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
