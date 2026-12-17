package dev.martinvergara.capturas.work

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.media.IMAGES
import kotlinx.coroutines.flow.first

/** Background work: noticing new screenshots, analyzing them, and the daily cleanup. */
object Jobs {
    private const val TRIGGER = "screenshot-trigger"
    private const val SYNC = "sync"

    fun schedule(context: Context) {
        if (!hasMediaAccess(context)) return
        watchForScreenshots(context, ExistingWorkPolicy.KEEP)
        CleanupWorker.schedule(context)
    }

    /**
     * WorkManager's content URI trigger fires once when MediaStore images change, even with the app
     * closed, and has to be enqueued again every time. No permanent notification needed.
     */
    fun watchForScreenshots(context: Context, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<TriggerWorker>()
            .setConstraints(
                Constraints.Builder()
                    .addContentUriTrigger(IMAGES, true)
                    .setTriggerContentUpdateDelay(java.time.Duration.ofMillis(800))
                    .setTriggerContentMaxDelay(java.time.Duration.ofSeconds(5))
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(TRIGGER, policy, request)
    }

    fun syncNow(context: Context) {
        if (!hasMediaAccess(context)) return
        WorkManager.getInstance(context)
            .enqueueUniqueWork(SYNC, ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().build())
    }

    fun hasMediaAccess(context: Context): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    /** Android 14 "Select photos": the app sees only what the user picked. */
    fun hasPartialAccessOnly(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 34 && !hasMediaAccess(context) &&
            context.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED

    /** Sync and everything that follows from it (analysis of new and edited screenshots). */
    suspend fun syncAndQueue(context: Context) {
        Reclassify.upgradeIfNeeded()
        val settings = Graph.settings.settings.first()
        val result = Graph.mediaIndex.sync(settings.extraFolders)
        if (result.added.isNotEmpty() || result.changed.isNotEmpty() || Graph.db.screenshots().pendingCount() > 0) {
            enqueueAnalysis(context, result.fresh, settings.backlogOnlyCharging)
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Jobs.hasMediaAccess(applicationContext)) return Result.success()
        Jobs.syncAndQueue(applicationContext)
        return Result.success()
    }
}

class TriggerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Jobs.hasMediaAccess(applicationContext)) return Result.success()
        try {
            Jobs.syncAndQueue(applicationContext)
        } finally {
            // Runs after this one finishes, with a fresh trigger
            Jobs.watchForScreenshots(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}
