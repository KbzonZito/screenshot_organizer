package dev.martinvergara.capturas.actions

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.provider.MediaStore
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.IMAGES
import dev.martinvergara.capturas.media.screenshotUri
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Screenshots of one chat or page, taken while scrolling, as a single long image. The bars that
 * stay in place are left out of the joins, and the part both show is found by comparing rows.
 */
object Stitch {
    const val MAX = 12
    private const val SAMPLES = 24
    private const val MAX_HEIGHT = 30_000

    /** Brightness of [SAMPLES] points of every row: enough to recognize it. */
    class Rows(val height: Int, val gray: IntArray)

    /** Rows [from] until [to] of picture [image]. */
    data class Piece(val image: Int, val from: Int, val to: Int)

    /** [gaps]: neighbors with nothing in common, placed one below the other. */
    data class Plan(val order: List<Int>, val pieces: List<Piece>, val gaps: Int) {
        val height get() = pieces.sumOf { it.to - it.from }
    }

    private data class Join(val header: Int, val footer: Int, val shift: Int)

    fun plan(rows: List<Rows>): Plan {
        val order = rows.indices.toList()
        val down = joins(rows, order)
        if (down.none { it == null }) return pieces(rows, order, down)
        // Chats are read upward: the last one taken is the first one of the page
        val up = joins(rows, order.reversed())
        return if (up.count { it == null } < down.count { it == null }) pieces(rows, order.reversed(), up) else pieces(rows, order, down)
    }

    private fun joins(rows: List<Rows>, order: List<Int>): List<Join?> = order.zipWithNext { a, b -> join(rows[a], rows[b]) }

    private fun pieces(rows: List<Rows>, order: List<Int>, joins: List<Join?>): Plan {
        val out = ArrayList<Piece>()
        var from = 0
        order.forEachIndexed { i, image ->
            val join = joins.getOrNull(i)
            val height = rows[image].height
            val to = if (join == null) height else (height - join.footer).coerceAtLeast(from)
            if (to > from) out += Piece(image, from, to)
            from = if (join == null) 0 else (to - join.shift).coerceAtLeast(0)
        }
        return Plan(order, out, joins.count { it == null })
    }

    /** How far [b] scrolled from [a], or null when they don't share enough. */
    private fun join(a: Rows, b: Rows): Join? {
        if (a.height != b.height) return null
        val h = a.height
        // The clock changes from one to the next: a few different rows don't end the bar
        fun fixed(limit: Int, row: (Int) -> Int): Int {
            var last = 0
            var different = 0
            for (i in 0 until limit) {
                if (same(a, row(i), b, row(i))) last = i + 1 else if (++different > h / 40) break
            }
            return last
        }
        val header = fixed(h * 3 / 10) { it }
        val footer = fixed(h * 3 / 10) { h - 1 - it }
        val end = h - footer
        val plain = BooleanArray(h) { isPlain(b, it) }
        var best: Join? = null
        var bestScore = 0
        val least = (h / 60).coerceAtLeast(12)
        for (shift in 0 until end - header - least) {
            var good = 0
            var bad = 0
            var y = header
            while (y < end - shift) {
                if (!plain[y] || !isPlain(a, y + shift)) {
                    if (same(a, y + shift, b, y)) good++ else bad++
                    if (bad > 40 && bad * 5 > good) break
                }
                y++
            }
            val score = good - 6 * bad
            if (good >= least && good >= bad * 10 && score > bestScore) {
                bestScore = score
                best = Join(header, footer, shift)
            }
        }
        return best
    }

    /** One color from side to side: matches any other blank row, so it proves nothing. */
    private fun isPlain(r: Rows, y: Int): Boolean {
        val at = y * SAMPLES
        for (k in 1 until SAMPLES) if (abs(r.gray[at + k] - r.gray[at]) > 10) return false
        return true
    }

    /** Two points may differ: the scroll bar or a floating button. */
    private fun same(a: Rows, ya: Int, b: Rows, yb: Int): Boolean {
        var different = 0
        val pa = ya * SAMPLES
        val pb = yb * SAMPLES
        for (k in 0 until SAMPLES) if (abs(a.gray[pa + k] - b.gray[pb + k]) > 14 && ++different > 2) return false
        return true
    }

    fun rows(width: Int, height: Int, readRow: (Int, IntArray) -> Unit): Rows {
        val gray = IntArray(height * SAMPLES)
        val row = IntArray(width)
        for (y in 0 until height) {
            readRow(y, row)
            for (k in 0 until SAMPLES) {
                val c = row[(2 * k + 1) * width / (2 * SAMPLES)]
                gray[y * SAMPLES + k] = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
            }
        }
        return Rows(height, gray)
    }

    class Result(val image: Bitmap, val gaps: Int)

    /** Null when they don't have the same size or the result would be too long. */
    suspend fun make(context: Context, shots: List<Screenshot>): Result? = withContext(Dispatchers.Default) {
        val sorted = shots.sortedWith(compareBy({ it.dateTaken }, { it.id }))
        if (sorted.size !in 2..MAX || sorted.map { it.width to it.height }.distinct().size != 1) return@withContext null
        val rows = sorted.map { shot ->
            val bitmap = decode(context, shot.id)
            rows(bitmap.width, bitmap.height) { y, into -> bitmap.getPixels(into, 0, bitmap.width, 0, y, bitmap.width, 1) }.also { bitmap.recycle() }
        }
        if (rows.map { it.height }.distinct().size != 1) return@withContext null
        val plan = plan(rows)
        if (plan.height > MAX_HEIGHT) return@withContext null
        var out: Bitmap? = null
        var top = 0
        plan.pieces.forEach { piece ->
            val source = decode(context, sorted[piece.image].id)
            val image = out ?: Bitmap.createBitmap(source.width, plan.height, Bitmap.Config.ARGB_8888).also { out = it }
            val tall = piece.to - piece.from
            Canvas(image).drawBitmap(source, Rect(0, piece.from, source.width, piece.to), Rect(0, top, source.width, top + tall), null)
            top += tall
            source.recycle()
        }
        out?.let { Result(it, plan.gaps) }
    }

    /** Next to the other screenshots, with the app's name in the file, so it is sorted like them. Null if it can't be written. */
    suspend fun save(context: Context, image: Bitmap, like: Screenshot): Long? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val taken = Instant.ofEpochMilli(like.dateTaken).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val app = like.sourceApp?.replace(Regex("""[\\/:*?"<>|]"""), "")?.let { "_$it" }.orEmpty()
        val folder = like.relativePath.takeIf { it.startsWith("DCIM/") || it.startsWith("Pictures/") } ?: "Pictures/Screenshots/"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Screenshot_$taken$app.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, folder)
            put(MediaStore.Images.Media.DATE_TAKEN, like.dateTaken + 1)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(IMAGES, values) ?: return@withContext null
        val ok = runCatching { resolver.openOutputStream(uri)!!.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        if (!ok) {
            resolver.delete(uri, null, null)
            return@withContext null
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        uri.lastPathSegment?.toLongOrNull()
    }

    internal fun decode(context: Context, id: Long): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, screenshotUri(id))) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
}
