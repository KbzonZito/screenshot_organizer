package dev.martinvergara.capturas

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.martinvergara.capturas.analysis.DuplicateIndex
import dev.martinvergara.capturas.analysis.Duplicates
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.index.SearchFilter
import dev.martinvergara.capturas.index.SearchQuery
import dev.martinvergara.capturas.index.Thumb
import dev.martinvergara.capturas.index.ThumbQuery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Queries and stored duplicate groups against a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IndexTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val dao = db.screenshots()
    private val duplicates = DuplicateIndex(db)
    private val hour = 3_600_000L

    @After fun close() = db.close()

    private fun shot(id: Long, at: Long = id, hash: Long? = null, text: String = "", category: String? = null) = Screenshot(
        id = id, displayName = "$id.jpg", relativePath = "", dateTaken = at, size = 1, width = 1080, height = 2340,
        mimeType = "image/jpeg", generation = 1, dHash = hash, text = text, category = category, analysisState = Analysis.DONE,
    )

    private suspend fun stored() = duplicates.groups().first().map { g -> (g.others + g.keep).map { it.id }.toSet() }.toSet()
    private suspend fun fromScratch() = Duplicates.group(dao.hashes()).map { g -> (g.others + g.keep).map { it.id }.toSet() }.toSet()

    @Test
    fun storedGroupsMatchComparingEverything() = runBlocking {
        // Few different hashes, a few bits apart and spread over days: chains, merges and exact copies
        val random = Random(7)
        val alive = ArrayList<Long>()
        repeat(150) { i ->
            val id = i + 1L
            var hash = random.nextLong(6) * 0x0F0F_0F0F_0F0FL
            repeat(random.nextInt(5)) { hash = hash xor (1L shl random.nextInt(64)) }
            dao.insertAll(listOf(shot(id, at = random.nextLong(400) * hour, hash = hash)))
            duplicates.place(id)
            alive += id
            if (i % 5 == 4) {
                val gone = List(2) { alive.removeAt(random.nextInt(alive.size)) }
                duplicates.delete(gone)
            }
            assertEquals("after step $i", fromScratch(), stored())
        }
        assertTrue(stored().isNotEmpty())
        val incremental = stored()
        duplicates.rebuild()
        assertEquals(incremental, stored())
    }

    @Test
    fun editedScreenshotLeavesItsGroup() = runBlocking {
        dao.insertAll(listOf(shot(1, hash = 5), shot(2, hash = 5), shot(3, hash = 5)))
        listOf(1L, 2L, 3L).forEach { duplicates.place(it) }
        assertEquals(setOf(setOf(1L, 2L, 3L)), stored())
        dao.saveAnalysis(shot(1, hash = -1), emptyList())
        duplicates.place(1)
        assertEquals(setOf(setOf(2L, 3L)), stored())
    }

    @Test
    fun analysisKeepsWhatTheUserDecidedMeanwhile() = runBlocking {
        val read = shot(1).copy(analysisState = Analysis.PENDING)
        dao.insertAll(listOf(read))
        dao.setKeep(listOf(1), Keep.TEMPORARY, 99)
        dao.setCategory(listOf(1), "mine")
        dao.setNote(1, "note")
        dao.saveAnalysis(read.copy(analysisState = Analysis.DONE, text = "hola", category = "web"), emptyList())
        val now = dao.get(1)!!
        assertEquals(listOf("hola", "mine", Keep.TEMPORARY, 99L, "note"), listOf(now.text, now.category, now.keepState, now.expiresAt, now.note))
    }

    @Test
    fun analysisOfADeletedScreenshotIsDropped() = runBlocking {
        val found = Found(screenshotId = 1, type = "Link", value = "a.cl", display = "a.cl")
        assertEquals(false, dao.saveAnalysis(shot(1), listOf(found)))
        assertEquals(null, dao.get(1))
    }

    @Test
    fun pagesFollowTheSameOrderAsIds() = runBlocking {
        // Many taken at the same moment: pages must not repeat or skip any
        dao.insertAll((1L..2500L).map { shot(it, at = it / 100, category = if (it % 2 == 0L) "receipts" else null) })
        for (query in listOf(ThumbQuery.ALL, ThumbQuery.category("receipts"))) {
            val source = dao.pagedThumbs(query.thumbs())
            val seen = ArrayList<Long>()
            var key: Int? = null
            do {
                val page = source.load(
                    if (key == null) PagingSource.LoadParams.Refresh(null, 60, false) else PagingSource.LoadParams.Append(key, 60, false),
                ) as PagingSource.LoadResult.Page<Int, Thumb>
                seen += page.data.map { it.id }
                key = page.nextKey
            } while (key != null)
            assertEquals(dao.ids(query.ids()), seen)
            assertEquals(seen.size, dao.countOf(query.count()).first())
        }
        assertEquals(2500, dao.countOf(ThumbQuery.ALL.count()).first())
    }

    @Test
    fun searchHasNoLimitAndCanPutWholeWordsFirst() = runBlocking {
        dao.insertAll((1L..2100L).map { shot(it, text = "cafeteria") } + shot(0, at = 0, text = "Un café or té"))
        val newest = SearchQuery.build(SearchFilter(text = "cafe"))
        assertEquals(2101, dao.ids(newest.ids()).size)
        assertEquals(2100L, dao.ids(newest.ids()).first())
        val best = dao.ids(SearchQuery.build(SearchFilter(text = "cafe", bestFirst = true)).ids())
        assertEquals(2101, best.size)
        assertEquals(0L, best.first())
        // "or" typed as a word, not as an operator
        assertEquals(listOf(0L), dao.ids(SearchQuery.build(SearchFilter(text = "cafe OR te", bestFirst = true)).ids()))
    }
}
