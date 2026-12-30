package dev.martinvergara.capturas.work

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.ai.AiWorker
import dev.martinvergara.capturas.analysis.Analyzer
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.extras.RecentWidget
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.MediaIndex
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Analyzes screenshots waiting in the index, newest first. Fresh screenshots (just taken) come in
 * [KEY_FRESH] and are done first, then get their notification and per-category temporary rule.
 */
class AnalysisWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val dao = Graph.db.screenshots()
        val analyzer = Analyzer(applicationContext)
        val started = System.currentTimeMillis()
        try {
            val fresh = inputData.getLongArray(KEY_FRESH)?.toList().orEmpty()
            if (fresh.isNotEmpty()) {
                dao.getAll(fresh).filter { it.analysisState == Analysis.PENDING }.forEach { shot ->
                    save(listOf(read(analyzer, shot) ?: return@forEach))
                    // Read back: the user may have sorted or kept it while it was being analyzed
                    val done = dao.get(shot.id) ?: return@forEach
                    AfterAnalysis.onFresh(applicationContext, done)
                }
            }
            if (inputData.getBoolean(KEY_BACKLOG, true)) {
                while (!isStopped && System.currentTimeMillis() - started < BUDGET_MS) {
                    // Screenshots taken in the last minutes belong to the fresh worker, running alongside
                    val batch = dao.pendingTakenBefore(20, System.currentTimeMillis() - MediaIndex.FRESH_MS)
                    if (batch.isEmpty()) break
                    // Saved a few at a time: every save makes the lists on screen load again
                    batch.chunked(10).forEach { some ->
                        if (!isStopped) save(some.mapNotNull { if (isStopped) null else read(analyzer, it) })
                    }
                }
                // Out of time with work left: continue in a new run instead of hitting WorkManager's limit
                if (dao.pendingCount() > 0 && !isStopped) {
                    Jobs.analyzeBacklog(applicationContext, Graph.settings.settings.first().backlogOnlyCharging, ExistingWorkPolicy.APPEND_OR_REPLACE)
                }
            }
        } finally {
            analyzer.close()
        }
        return Result.success()
    }

    private suspend fun read(analyzer: Analyzer, shot: Screenshot): Analyzer.Result? {
        val dao = Graph.db.screenshots()
        return try {
            analyzer.analyze(shot, Graph.db.categories().enabledRules())
        } catch (e: CancellationException) {
            throw e // stopped by the system, not a bad file: it stays pending
        } catch (e: Exception) {
            // Deleted meanwhile, unreadable or corrupt: don't retry forever
            dao.setAnalysisState(shot.id, Analysis.FAILED)
            null
        }
    }

    private suspend fun save(results: List<Analyzer.Result>) {
        if (results.isEmpty()) return
        val dao = Graph.db.screenshots()
        Graph.db.withTransaction {
            results.forEach { result ->
                // Gone from the index while it was being read: there is nothing to save it on
                if (dao.saveAnalysis(result.screenshot, result.found)) {
                    Graph.db.expenses().saveRead(result.screenshot.id, result.expense)
                    Graph.duplicates.place(result.screenshot.id)
                }
            }
        }
    }

    companion object {
        const val KEY_FRESH = "fresh"
        const val KEY_BACKLOG = "backlog"
        private const val BUDGET_MS = 7 * 60 * 1000L
    }
}

/** What happens to a screenshot right after it was taken and read. */
object AfterAnalysis {
    suspend fun onFresh(context: Context, shot: Screenshot) {
        val settings = Graph.settings.settings.first()
        val dao = Graph.db.screenshots()
        var current = shot
        // Category with "temporary for N days" set, or the Quick Settings tile armed
        if (current.keepState == Keep.NONE) {
            val days = when {
                settings.nextIsTemporary -> settings.temporaryDays
                else -> current.category?.let { key -> Graph.db.categories().prefsNow().firstOrNull { it.category == key }?.temporaryDays }
            }
            if (days != null) {
                val expires = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(days.toLong())
                dao.setKeep(listOf(current.id), Keep.TEMPORARY, expires)
                current = current.copy(keepState = Keep.TEMPORARY, expiresAt = expires)
            }
            if (settings.nextIsTemporary) Graph.settings.update { it.copy(nextIsTemporary = false) }
        }
        if (settings.couponReminders && current.remindAt == null) {
            val zone = ZoneId.systemDefault()
            dao.foundNow(current.id).filter { it.type == FoundType.Coupon.name }.mapNotNull { it.at }.minOrNull()
                ?.let { Reminders.dayBefore(LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone), LocalDateTime.now()) }
                ?.let { Reminders.set(context, current.id, it.atZone(zone).toInstant().toEpochMilli()) }
        }
        if (settings.notifyNew) NewScreenshotNotification.show(context, current, dao.foundNow(current.id))
        // Not for one that is leaving in a few days
        if (current.keepState != Keep.TEMPORARY) AiWorker.read(context, current.id)
        runCatching { RecentWidget.refresh(context) }
    }
}

internal fun Jobs.enqueueAnalysis(context: Context, fresh: List<Long>, onlyCharging: Boolean) {
    val wm = WorkManager.getInstance(context)
    if (fresh.isNotEmpty()) {
        val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
            .setInputData(workDataOf(AnalysisWorker.KEY_FRESH to fresh.toLongArray(), AnalysisWorker.KEY_BACKLOG to false))
            .build()
        wm.enqueueUniqueWork("analysis-fresh", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
    analyzeBacklog(context, onlyCharging, ExistingWorkPolicy.KEEP)
}

/** [policy]: KEEP from syncs (a running worker picks new rows up), APPEND from the worker continuing itself. */
internal fun Jobs.analyzeBacklog(context: Context, onlyCharging: Boolean, policy: ExistingWorkPolicy) {
    val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
        .setConstraints(Constraints.Builder().setRequiresCharging(onlyCharging).setRequiresBatteryNotLow(true).build())
        // Being killed halfway counts as a failed try: without this, the wait doubles every time
        .setBackoffCriteria(BackoffPolicy.LINEAR, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork("analysis-backlog", policy, request)
}
