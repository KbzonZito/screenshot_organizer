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
import dev.martinvergara.capturas.analysis.Classifier
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.Signals
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Daily check of temporary screenshots. Moving files to the trash needs an activity (the system
 * request), so the worker only notifies: "tomorrow N go to the trash" and "N expired, tap to
 * move them". Opening the app moves expired ones on its own when "Media management" is allowed.
 */
class CleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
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
        }
    }
}

/** Sorts again every screenshot that was not sorted by hand, after rules change. No OCR needed. */
object Reclassify {
    /** Runs once after an update that changed the classifier. */
    suspend fun upgradeIfNeeded() {
        if (Graph.settings.settings.first().classifierVersion >= Classifier.VERSION) return
        run()
        Graph.settings.update { it.copy(classifierVersion = Classifier.VERSION) }
    }

    suspend fun run() {
        val dao = Graph.db.screenshots()
        val rules = Graph.db.categories().enabledRules()
        dao.autoClassified().forEach { shot ->
            val found = dao.foundNow(shot.id).mapNotNull { FoundType.of(it.type) }
            val signals = Signals(shot.sourceApp, shot.text, shot.labels.split(' ').filter { it.isNotBlank() }, found, OcrLines.decode(shot.lines).size)
            val verdict = Classifier.classify(signals, rules)
            if (verdict.category != shot.category) dao.setAutoCategory(shot.id, verdict.category, verdict.confidence)
        }
    }
}
