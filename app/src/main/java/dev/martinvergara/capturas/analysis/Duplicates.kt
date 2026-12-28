package dev.martinvergara.capturas.analysis

import dev.martinvergara.capturas.index.HashRow
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** A set of screenshots that look the same. [keep] is the suggested one to keep; the rest can go. */
data class DuplicateGroup(val keep: HashRow, val others: List<HashRow>, val exact: Boolean) {
    val bytes: Long get() = others.sumOf { it.size }
}

/**
 * Groups duplicates by perceptual hash. Exact copies (same picture, same size) are matched at
 * any distance in time; near duplicates (a few bits apart: a clock that changed, a notification)
 * only within [windowMs] of each other and with the same dimensions, which keeps it fast and
 * avoids pairing different screens of the same app.
 */
object Duplicates {
    const val NEAR_BITS = 5
    val windowMs = TimeUnit.HOURS.toMillis(36)

    fun group(rows: List<HashRow>): List<DuplicateGroup> {
        val parent = IntArray(rows.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        fun union(a: Int, b: Int) {
            parent[find(a)] = find(b)
        }

        // Exact: same hash and dimensions
        rows.indices.groupBy { Triple(rows[it].dHash, rows[it].width, rows[it].height) }.values
            .filter { it.size > 1 }
            .forEach { idx -> idx.drop(1).forEach { union(idx[0], it) } }

        // Near: sorted by time, compare within the window
        val byTime = rows.indices.sortedBy { rows[it].dateTaken }
        for (a in byTime.indices) {
            val i = byTime[a]
            var b = a + 1
            while (b < byTime.size && rows[byTime[b]].dateTaken - rows[i].dateTaken <= windowMs) {
                val j = byTime[b]
                if (rows[i].width == rows[j].width && rows[i].height == rows[j].height &&
                    DHash.distance(rows[i].dHash, rows[j].dHash) <= NEAR_BITS
                ) union(i, j)
                b++
            }
        }

        return rows.indices.groupBy(::find).values.filter { it.size > 1 }
            .map { idx -> describe(idx.map { rows[it] }) }
            .sortedByDescending { it.keep.dateTaken }
    }

    /** Whether [group] would join these two directly. */
    fun match(a: HashRow, b: HashRow): Boolean =
        a.width == b.width && a.height == b.height &&
            (a.dHash == b.dHash || (abs(a.dateTaken - b.dateTaken) <= windowMs && DHash.distance(a.dHash, b.dHash) <= NEAR_BITS))

    /** A group from its members (two or more): which one to keep, and whether they are all the same picture. */
    fun describe(members: List<HashRow>): DuplicateGroup {
        // Keep the newest: it is usually the most complete (scrolled further, loaded fully)
        val keep = members.maxWith(compareBy<HashRow> { it.width.toLong() * it.height }.thenBy { it.dateTaken }.thenBy { it.id })
        val exact = members.all { it.dHash == keep.dHash }
        return DuplicateGroup(keep, members.filter { it.id != keep.id }.sortedByDescending { it.dateTaken }, exact)
    }
}
