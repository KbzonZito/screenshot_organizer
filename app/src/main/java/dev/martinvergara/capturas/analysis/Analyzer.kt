package dev.martinvergara.capturas.analysis

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextClassifier
import android.view.textclassifier.TextLinks
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reads one screenshot: text and image labels (ML Kit), what the text contains (links, dates,
 * places…), a perceptual hash for duplicates, and the category. The ML Kit models are kept by
 * Google Play services on the phone; the app has no internet permission and nothing leaves it.
 */
class Analyzer(private val context: Context) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build())
    }

    data class Result(val screenshot: Screenshot, val found: List<Found>)

    /**
     * Whether Play services has the models. If not, asks it to download them (it does so on its
     * own, also without the app open) and returns false: screenshots stay pending until then.
     */
    suspend fun modelsReady(): Boolean = runCatching {
        val client = ModuleInstall.getClient(context)
        if (client.areModulesAvailable(recognizer, labeler).await().areModulesAvailable()) return@runCatching true
        client.installModules(ModuleInstallRequest.newBuilder().addApi(recognizer).addApi(labeler).build())
        false
    }.getOrDefault(false)

    suspend fun analyze(shot: Screenshot, rules: List<Rule>): Result {
        val uri = screenshotUri(shot.id)
        val image = InputImage.fromFilePath(context, uri)
        val text = recognizer.process(image).await()
        val w = image.width.toFloat().coerceAtLeast(1f)
        val h = image.height.toFloat().coerceAtLeast(1f)
        val lines = text.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                OcrLine(line.text, box.left / w, box.top / h, box.right / w, box.bottom / h)
            }
        }
        val fullText = text.text
        val labels = runCatching { labeler.process(image).await().map { it.text } }.getOrDefault(emptyList())
        val hash = runCatching { dHash(context, shot) }.getOrNull()

        val zone = ZoneId.systemDefault()
        val taken = LocalDateTime.ofInstant(Instant.ofEpochMilli(shot.dateTaken), zone)
        val extracted = Extractors.all(fullText, taken, zone) + systemPlaces(fullText)
        val found = extracted.distinctBy { it.type to fold(it.value) }.map {
            Found(screenshotId = shot.id, type = it.type.name, value = it.value, display = it.display, at = it.at, allDay = it.allDay)
        }

        val signals = Signals(shot.sourceApp, fullText, labels, extracted.map { it.type }, lines.size)
        val verdict = Classifier.classify(signals, rules)
        val updated = shot.copy(
            analysisState = Analysis.DONE,
            text = fullText,
            lines = OcrLines.encode(lines),
            labels = labels.joinToString(" "),
            dHash = hash,
            category = if (shot.categoryManual) shot.category else verdict.category,
            categoryConfidence = if (shot.categoryManual) shot.categoryConfidence else verdict.confidence,
            hasLink = extracted.any { it.type == FoundType.Link },
            hasDate = extracted.any { it.type == FoundType.Date },
            hasPlace = extracted.any { it.type == FoundType.Place },
        )
        return Result(updated, found)
    }

    /**
     * Addresses from the system's own text classifier (on-device, the same one that underlines
     * addresses in other apps). Street patterns in [Extractors] cover phones where it finds nothing.
     */
    private fun systemPlaces(text: String): List<Extracted> = runCatching {
        if (text.isBlank()) return emptyList()
        val classifier = context.getSystemService(TextClassificationManager::class.java).textClassifier
        val limit = classifier.maxGenerateLinksTextLength
        val request = TextLinks.Request.Builder(text.take(limit))
            .setEntityConfig(TextClassifier.EntityConfig.createWithExplicitEntityList(listOf(TextClassifier.TYPE_ADDRESS)))
            .build()
        classifier.generateLinks(request).links.mapNotNull { link ->
            if (link.getConfidenceScore(TextClassifier.TYPE_ADDRESS) < 0.5f) return@mapNotNull null
            val value = text.substring(link.start, link.end).trim()
            Extracted(FoundType.Place, value, value, link.start until link.end)
        }
    }.getOrDefault(emptyList())

    /** 64-bit difference hash of a small grayscale copy: near-identical images differ in few bits. */
    private fun dHash(context: Context, shot: Screenshot): Long {
        val thumb = context.contentResolver.loadThumbnail(screenshotUri(shot.id), Size(96, 96), null)
        val small = Bitmap.createScaledBitmap(thumb, 9, 8, true)
        val pixels = IntArray(72)
        small.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        if (small !== thumb) small.recycle()
        thumb.recycle()
        return DHash.of(IntArray(72) { i -> gray(pixels[i]) })
    }

    private fun gray(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    fun close() {
        recognizer.close()
        labeler.close()
    }
}

object DHash {
    /** [gray] is 9×8, row by row. Bit set when a pixel is brighter than its right neighbor. */
    fun of(gray: IntArray): Long {
        require(gray.size == 72)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) for (x in 0 until 8) {
            if (gray[y * 9 + x] > gray[y * 9 + x + 1]) hash = hash or (1L shl bit)
            bit++
        }
        return hash
    }

    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
