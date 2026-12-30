package dev.martinvergara.capturas.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.MainActivity
import dev.martinvergara.capturas.Notifications
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.WeeklyNote
import dev.martinvergara.capturas.analysis.Classifier
import dev.martinvergara.capturas.analysis.Extractors
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.Receipts
import dev.martinvergara.capturas.analysis.Signals
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.index.Screenshot
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Daily check of temporary screenshots. Moving files to the trash needs an activity (the system
 * request), so the worker only notifies: "tomorrow N go to the trash" and "N expired, tap to
 * move them". Opening the app moves expired ones on its own when "Media management" is allowed.
 */
class CleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        WeeklyNote.writeIfDue(context)
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val dao = Graph.db.screenshots()
        val now = System.currentTimeMillis()
        val expired = dao.expired(now).size
        val soon = dao.expiringBefore(now + TimeUnit.DAYS.toMillis(1)) - expired
        val settings = Graph.settings.settings.first()
        val manager = NotificationManagerCompat.from(context)
        val open = PendingIntent.getActivity(
            context, 77,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TRASH_EXPIRED, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val (title, text) = when {
            expired > 0 -> context.resources.getQuantityString(R.plurals.expired_count, expired, expired) to context.getString(R.string.expired_notification)
            soon > 0 && settings.warnBeforeTrash -> context.resources.getQuantityString(R.plurals.expiring_tomorrow, soon, soon) to context.getString(R.string.expiring_notification)
            else -> {
                manager.cancel(NOTIFICATION_ID)
                return Result.success()
            }
        }
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, Notifications.CHANNEL_CLEANUP)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return Result.success()
    }

    companion object {
        const val NOTIFICATION_ID = 7

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CleanupWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("cleanup", ExistingPeriodicWorkPolicy.KEEP, request)
            BackupWorker.schedule(context)
        }
    }
}

/** Sorts again every screenshot that was not sorted by hand, after rules change. No OCR needed. */
object Reclassify {
    /** Runs once after an update that changed the classifier. */
    suspend fun upgradeIfNeeded() {
        val settings = Graph.settings.settings.first()
        // Indexes from before 0.3 have hashes but no stored groups
        if (!settings.duplicatesGrouped) {
            Graph.duplicates.rebuild()
            Graph.settings.update { it.copy(duplicatesGrouped = true) }
        }
        if (settings.classifierVersion >= Classifier.VERSION) return
        run()
        // Receipts sorted by hand are not touched above, but their amounts are new too
        val dao = Graph.db.screenshots()
        dao.sortedByHand().forEach { id -> dao.get(id)?.let { readExpense(it) } }
        // 5: tracking numbers and coupons, found in the text already read
        if (settings.classifierVersion >= 4) findNewTypes()
        // Before 4 nobody looked for QR codes: every screenshot is read again in the background
        if (settings.classifierVersion < 4) dao.readAllAgain()
        Graph.settings.update { it.copy(classifierVersion = Classifier.VERSION) }
    }

    private suspend fun findNewTypes() {
        val dao = Graph.db.screenshots()
        val zone = ZoneId.systemDefault()
        var last = Long.MIN_VALUE
        while (true) {
            val batch = dao.analyzed(last, 200)
            if (batch.isEmpty()) return
            batch.forEach { shot ->
                val known = dao.foundNow(shot.id).map { it.type to it.value }
                val fresh = Extractors.all(shot.text, LocalDateTime.ofInstant(Instant.ofEpochMilli(shot.dateTaken), zone), zone)
                    .filter { (it.type == FoundType.Tracking || it.type == FoundType.Coupon) && (it.type.name to it.value) !in known }
                    .map { Found(screenshotId = shot.id, type = it.type.name, value = it.value, display = it.display, at = it.at, allDay = it.allDay) }
                if (fresh.isNotEmpty()) dao.insertFound(fresh)
            }
            last = batch.last().id
        }
    }

    suspend fun run() {
        val dao = Graph.db.screenshots()
        val rules = Graph.db.categories().enabledRules()
        var last = Long.MIN_VALUE
        while (true) {
            val batch = dao.autoClassified(last, 200)
            if (batch.isEmpty()) return
            batch.forEach { sort(it, rules) }
            last = batch.last().id
        }
    }

    private suspend fun sort(shot: Screenshot, rules: List<Rule>) {
        val dao = Graph.db.screenshots()
        val things = dao.foundNow(shot.id)
        readExpense(shot)
        val found = things.mapNotNull { FoundType.of(it.type) }
        val lines = OcrLines.decode(shot.lines)
        val signals = Signals(shot.sourceApp, shot.text, shot.labels.split(' ').filter { it.isNotBlank() }, found, lines.size)
        val verdict = Classifier.classify(signals, rules)
        if (verdict.category != shot.category) dao.setAutoCategory(shot.id, verdict.category, verdict.confidence)
    }

    private suspend fun readExpense(shot: Screenshot) {
        val dates = Graph.db.screenshots().foundNow(shot.id).filter { it.type == FoundType.Date.name }.mapNotNull { it.at }
        Graph.db.expenses().saveRead(shot.id, Receipts.expense(shot.id, OcrLines.decode(shot.lines), shot.sourceApp, shot.dateTaken, dates))
    }
}
