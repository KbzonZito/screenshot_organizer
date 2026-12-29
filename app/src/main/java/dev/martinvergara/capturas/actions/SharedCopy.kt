package dev.martinvergara.capturas.actions

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.content.FileProvider
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.analysis.OcrLine
import dev.martinvergara.capturas.index.Screenshot
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the system draws around an app, as parts of the height. */
data class Bars(val top: Float, val bottom: Float)

/** A copy to share, cropped and with parts covered. The screenshot itself is never touched. */
object SharedCopy {
    private val clock = Regex("""(?<!\d)\d{1,2}[:.]\d{2}(?!\d)""")

    /** The status bar only when its clock can be read: apps in full screen have none. */
    fun bars(context: Context, shot: Screenshot, lines: List<OcrLine>): Bars {
        val time = lines.filter { it.t < 0.06f && it.b < 0.08f && clock.containsMatchIn(it.text) }.maxByOrNull { it.b }
        val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
        val insets = metrics.windowInsets
        val taken = metrics.bounds.width() == shot.width && metrics.bounds.height() == shot.height
        if (!taken) return Bars(time?.let { it.b + (it.b - it.t) * 0.6f } ?: 0f, 0f)
        val status = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
        val navigation = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
        return Bars(if (time != null) status / shot.height.toFloat() else 0f, navigation / shot.height.toFloat())
    }

    /** [top] and [bottom]: how much to cut, 0..1. [covered]: what to paint over, in 0..1 of the whole image. */
    suspend fun make(context: Context, id: Long, top: Float, bottom: Float, covered: List<OcrLine>): Uri = withContext(Dispatchers.IO) {
        val source = Stitch.decode(context, id)
        val from = (top * source.height).toInt().coerceIn(0, source.height - 1)
        val to = (source.height - (bottom * source.height).toInt()).coerceIn(from + 1, source.height)
        val out = Bitmap.createBitmap(source.width, to - from, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, 0f, -from.toFloat(), null)
        // Solid paint, not a blur: what is under a blur can be recovered
        val paint = Paint().apply { color = Color.BLACK }
        val pad = source.width / 180f
        covered.forEach { b ->
            canvas.drawRect(b.l * source.width - pad, b.t * source.height - from - pad, b.r * source.width + pad, b.b * source.height - from + pad, paint)
        }
        source.recycle()
        write(context, out)
    }

    suspend fun write(context: Context, image: Bitmap): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        // The app that got the last one may still be reading it
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > TimeUnit.DAYS.toMillis(1) }?.forEach { it.delete() }
        // No date or app in the name: they would go along with the picture
        val file = File(dir, "screenshot-${System.currentTimeMillis()}.png")
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun share(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = android.content.ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
    }
}
