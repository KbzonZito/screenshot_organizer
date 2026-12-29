package dev.martinvergara.capturas

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.martinvergara.capturas.actions.Backup
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.index.SavedLink
import dev.martinvergara.capturas.analysis.DuplicateIndex
import dev.martinvergara.capturas.analysis.Duplicates
import dev.martinvergara.capturas.index.Ai
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.SavedSearch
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

    @Test
    fun theVaultHidesEverywhereButInTheVault() = runBlocking {
        dao.insertAll(listOf(shot(1, text = "secreto", category = "receipts"), shot(2, category = "receipts")))
        dao.putInVault(listOf(1))
        suspend fun ids(q: ThumbQuery) = dao.pagedThumbs(q.thumbs()).load(PagingSource.LoadParams.Refresh(null, 50, false)).let { (it as PagingSource.LoadResult.Page<Int, Thumb>).data }.map { it.id }
        assertEquals(listOf(1L), ids(ThumbQuery.VAULT))
        assertEquals(emptyList<Long>(), ids(SearchQuery.build(SearchFilter("secreto"))))
        assertEquals(listOf(2L), dao.latestOf("receipts", 3).first().map { it.id })
        assertEquals(listOf(2L), dao.toReview(10).map { it.id })
        dao.takeOutOfVault(listOf(1))
        assertEquals(listOf(1L), ids(SearchQuery.build(SearchFilter("secreto"))))
    }

    @Test
    fun correctedExpensesSurviveReadingAgain() = runBlocking {
        dao.insertAll(listOf(shot(1), shot(2)))
        val expenses = db.expenses()
        expenses.saveRead(1, Expense(1, "Kiosko", 100, "$", 1))
        expenses.save(Expense(1, "Kiosko Sur", 250, "$", 1, manual = true))
        expenses.saveRead(1, Expense(1, "Kiosko", 100, "$", 1))
        assertEquals(250L, expenses.of(listOf(1)).single().cents)
        expenses.save(Expense(2, "", 5, "$", 1, manual = true, excluded = true))
        assertEquals(listOf(1L), expenses.all().first().map { it.expense.screenshotId })
    }

    @Test
    fun backupRoundTrip() = runBlocking {
        dao.insertAll(listOf(shot(1), shot(2)))
        dao.putInVault(listOf(1))
        dao.setReminder(2, 9_999_999_999_999)
        db.expenses().save(Expense(2, "Bar", 700, "USD", 5, manual = true))
        db.links().insert(listOf(SavedLink("https://a.cl", "a.cl", null, 1)))
        val trip = db.collections().insert(dev.martinvergara.capturas.index.Collection(name = "Viaje"))
        db.collections().add(trip, listOf(1L, 2L))
        db.searches().insert(SavedSearch(name = "Luz", filter = SearchFilter("luz").encode()))
        dao.saveAi(2, "Boleta de luz", "Diciembre")
        val text = Backup.encode(Backup.collect(db))
        assertTrue("\"version\": 3" in text)
        val copy = Backup.decode(text)
        assertEquals(1, Backup.decode("{}").version)
        val other = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        other.screenshots().insertAll(listOf(shot(1), shot(2)))
        Backup.restore(copy, other)
        assertTrue(other.screenshots().get(1)!!.vaulted)
        assertEquals(9_999_999_999_999, other.screenshots().get(2)!!.remindAt)
        assertEquals(700L, other.expenses().of(listOf(2)).single().cents)
        assertEquals("Viaje", other.collections().allNow().single().name)
        assertEquals(setOf(1L, 2L), other.collections().items().map { it.screenshotId }.toSet())
        assertEquals("luz", SearchFilter.decode(other.searches().all().first().single().filter)!!.text)
        assertEquals("Boleta de luz", other.screenshots().get(2)!!.title)
        // Twice changes nothing
        Backup.restore(copy, other)
        assertEquals(1, other.collections().allNow().size)
        assertEquals(1, other.searches().all().first().size)
        assertEquals("https://a.cl", other.links().all().first().single().url)
        other.close()
    }

    @Test
    fun collectionsCountAndListWhatIsNotInTheVault() = runBlocking {
        dao.insertAll(listOf(shot(1), shot(2), shot(3)))
        val c = db.collections()
        val id = c.insert(dev.martinvergara.capturas.index.Collection(name = "Compra"))
        c.add(id, listOf(1L, 2L, 3L))
        c.add(id, listOf(2L))
        dao.putInVault(listOf(3))
        assertEquals(2 to 2L, c.all().first().single().let { it.count to it.cover })
        assertEquals(listOf(2L, 1L), dao.ids(ThumbQuery.collection(id).ids()))
        c.remove(id, listOf(1L))
        assertEquals(listOf(2L), dao.ids(ThumbQuery.collection(id).ids()))
        c.delete(id)
        assertTrue(c.items().isEmpty())
        assertEquals(3, dao.count())
    }

    @Test
    fun theAiNeverGetsTheVaultBlockedAppsOrMarkedOnes() = runBlocking {
        val text = "la boleta de la luz de diciembre"
        dao.insertAll(listOf(shot(1, text = text), shot(2, text = text), shot(3, text = text).copy(sourceApp = "Banco"), shot(4, text = text)))
        dao.putInVault(listOf(1))
        dao.setAiState(listOf(2), Ai.NEVER)
        val match = SearchQuery.matchAny(listOf("luz", "agua"))!!
        assertEquals(listOf(4L), dao.candidates(match, 0, Long.MAX_VALUE, listOf("Banco")).map { it.id })
        assertEquals(listOf(4L), dao.unreadByAi(Long.MAX_VALUE, listOf("Banco"), 10).map { it.id })
        assertEquals(1, dao.unreadByAiCount(listOf("Banco")).first())
        // An answer that arrives late doesn't touch one marked meanwhile
        dao.saveAi(2, "x", "y")
        assertEquals("", dao.get(2)!!.title)
        dao.saveAi(4, "Cuenta de electricidad", "")
        assertEquals(listOf(4L), dao.ids(SearchQuery.build(SearchFilter("electricidad")).ids()))
        assertEquals(listOf(4L), dao.titled(listOf("Banco"), 10).map { it.id })
    }
}
