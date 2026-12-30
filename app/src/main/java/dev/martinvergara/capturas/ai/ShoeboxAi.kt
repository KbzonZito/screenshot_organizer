package dev.martinvergara.capturas.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import dev.martinvergara.capturas.BuildConfig
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.actions.Stitch
import dev.martinvergara.capturas.analysis.Sensitive
import dev.martinvergara.capturas.index.Ai
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.settings.AppSettings
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The way to Shoebox AI, the companion app with the internet permission this one doesn't have.
 * Everything that leaves passes through here: never the vault, blocked apps or screenshots marked
 * "no AI", and always with cards, passwords and codes covered.
 */
object ShoeboxAi {
    const val WEB = "https://github.com/KbzonZito/shoebox_ai/releases"
    private val PACKAGE = "dev.martinvergara.shoebox.ai" + if (BuildConfig.DEBUG) ".debug" else ""
    private const val MAX_TEXT = 6000
    private const val MAX_IMAGE = 1100

    private val json = Json { ignoreUnknownKeys = true }
    private val moment = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    /** Only the one signed with the same key: another app could take its name. */
    fun installed(context: Context): Boolean =
        context.packageManager.checkSignatures(context.packageName, PACKAGE) == PackageManager.SIGNATURE_MATCH

    fun launch(context: Context) {
        context.packageManager.getLaunchIntentForPackage(PACKAGE)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Null when it isn't installed or can't be used. */
    suspend fun status(context: Context): Status? = withContext(Dispatchers.IO) {
        if (!installed(context)) return@withContext null
        answer(context, Call.STATUS, null, null)?.let { runCatching { json.decodeFromString<Status>(it) }.getOrNull() }?.takeIf { it.protocol == PROTOCOL }
    }

    suspend fun run(context: Context, request: Request, method: String = Call.RUN, image: Bitmap? = null): Reply = withContext(Dispatchers.IO) {
        if (!installed(context)) return@withContext Reply(problem = Problem.Off.name)
        val raw = answer(context, method, json.encodeToString(request), image) ?: return@withContext Reply(problem = Problem.Failed.name)
        runCatching { json.decodeFromString<Reply>(raw) }.getOrElse { Reply(problem = Problem.Unreadable.name) }
    }

    private fun answer(context: Context, method: String, body: String?, image: Bitmap?): String? = runCatching {
        val files = ArrayList<File>()
        val open = ArrayList<ParcelFileDescriptor>()
        fun file(write: (File) -> Unit): ParcelFileDescriptor {
            val f = File.createTempFile("ask", null, context.cacheDir).also(files::add)
            write(f)
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).also(open::add)
        }
        try {
            val extras = Bundle()
            if (body != null) extras.putParcelable(Call.BODY, file { it.writeText(body) })
            if (image != null) extras.putParcelable(Call.IMAGE, file { f -> f.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 82, it) } })
            context.contentResolver.acquireUnstableContentProviderClient(Uri.parse("content://$PACKAGE"))?.use { client ->
                @Suppress("DEPRECATION") // the typed overload needs Android 13
                val out = client.call(method, null, extras)?.getParcelable<ParcelFileDescriptor>(Call.BODY)
                out?.let { ParcelFileDescriptor.AutoCloseInputStream(it).use { s -> s.readBytes().decodeToString() } }
            }
        } finally {
            open.forEach { runCatching { it.close() } }
            files.forEach { it.delete() }
        }
    }.onFailure { if (BuildConfig.DEBUG) android.util.Log.w("ShoeboxAi", it) }.getOrNull()

    /** Whether a screenshot may leave at all. */
    fun allowed(shot: Screenshot, settings: AppSettings): Boolean =
        !shot.vaulted && shot.aiState != Ai.NEVER && shot.analysisState == Analysis.DONE && !AiApps.isBlocked(shot.sourceApp, settings)

    suspend fun allowed(shot: Screenshot): Boolean = allowed(shot, Graph.settings.settings.first())

    fun item(shot: Screenshot, want: List<Function> = emptyList(), limit: Int = MAX_TEXT) = Item(
        id = shot.id,
        app = shot.sourceApp,
        at = Instant.ofEpochMilli(shot.dateTaken).atZone(ZoneId.systemDefault()).format(moment),
        text = Sensitive.mask(shot.text).take(limit),
        want = want.map { it.name },
    )

    /** Smaller, and with cards, passwords and codes painted over like in the text. */
    suspend fun picture(context: Context, shot: Screenshot): Bitmap = withContext(Dispatchers.IO) {
        val source = Stitch.decode(context, shot.id)
        val scale = minOf(1f, MAX_IMAGE / maxOf(source.width, source.height).toFloat())
        val out = Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true)
            .copy(Bitmap.Config.ARGB_8888, true)
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
        val canvas = android.graphics.Canvas(out)
        Sensitive.boxes(dev.martinvergara.capturas.analysis.OcrLines.decode(shot.lines))
            .filter { it.kind == Sensitive.Kind.Card || it.kind == Sensitive.Kind.Secret }
            .forEach { canvas.drawRect(it.l * out.width - 3, it.t * out.height - 3, it.r * out.width + 3, it.b * out.height + 3, paint) }
        out
    }

    fun language(context: Context): String = if (context.resources.configuration.locales[0].language == "es") "es" else "en"
}
