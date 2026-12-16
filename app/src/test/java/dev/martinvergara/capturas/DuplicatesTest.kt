package dev.martinvergara.capturas

import dev.martinvergara.capturas.analysis.DHash
import dev.martinvergara.capturas.analysis.Duplicates
import dev.martinvergara.capturas.index.HashRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicatesTest {
    private val hour = 3_600_000L
    private fun row(id: Long, hash: Long, at: Long, w: Int = 1080, h: Int = 2340) = HashRow(id, hash, at, w, h, 100_000, "App")

    @Test
    fun exactCopiesMatchAtAnyTime() {
        val groups = Duplicates.group(listOf(row(1, 0xABCDL, 0), row(2, 0xABCDL, 900 * hour)))
        assertEquals(1, groups.size)
        assertEquals(2L, groups[0].keep.id)
        assertTrue(groups[0].exact)
    }

    @Test
    fun nearDuplicatesOnlyCloseInTime() {
        val a = 0b1111_0000L
        val b = 0b1111_0011L // 2 bits apart
        assertEquals(1, Duplicates.group(listOf(row(1, a, 0), row(2, b, hour))).size)
        assertTrue(Duplicates.group(listOf(row(1, a, 0), row(2, b, 100 * hour))).isEmpty())
    }

    @Test
    fun differentSizesNeverMatchAsNear() {
        assertTrue(Duplicates.group(listOf(row(1, 1L, 0), row(2, 3L, hour, w = 720))).isEmpty())
    }

    @Test
    fun farHashesDontMatch() {
        assertTrue(Duplicates.group(listOf(row(1, 0L, 0), row(2, 0xFFFFL, hour))).isEmpty())
    }

    @Test
    fun dHashComparesNeighbors() {
        // Brightness falling left to right on every row: all 64 bits set
        val falling = IntArray(72) { i -> 255 - (i % 9) * 20 }
        assertEquals(-1L, DHash.of(falling))
        assertEquals(0, DHash.distance(DHash.of(falling), DHash.of(falling)))
    }
}
