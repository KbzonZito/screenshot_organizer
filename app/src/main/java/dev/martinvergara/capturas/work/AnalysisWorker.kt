package dev.martinvergara.capturas.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.martinvergara.capturas.Graph
import com.google.mlkit.common.MlKitException
import dev.martinvergara.capturas.analysis.Analyzer
import dev.martinvergara.capturas.extras.RecentWidget
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.MediaIndex
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Analyzes screenshots waiting in the index, newest first. Fresh screenshots (just taken) come in
 * [KEY_FRESH] and are done first, then get their notification and per-category temporary rule.
 */
class AnalysisWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val dao = Graph.db.screenshots()
        val analyzer = Analyzer(applicationContext)
        val started = System.currentTimeMillis()
        // Models not on the phone yet (first run, or no Play services): leave everything pending
        // and try again later, with WorkManager's growing delay
        if (!analyzer.modelsReady()) {
            analyzer.close()
            return Result.retry()
        }
        try {
            val fresh = inputData.getLongArray(KEY_FRESH)?.toList().orEmpty()
            if (fresh.isNotEmpty()) {
                dao.getAll(fresh).filter { it.analysisState == Analysis.PENDING }.forEach { shot ->
                    val done = analyzeOne(analyzer, shot) ?: return@forEach
                    AfterAnalysis.onFresh(applicationContext, done)
                }
            }
            if (inputData.getBoolean(KEY_BACKLOG, true)) {
                while (!isStopped && System.currentTimeMillis() - started < BUDGET_MS) {
                    // Screenshots taken in the last minutes belong to the fresh worker, running alongside
                    val batch = dao.pendingTakenBefore(20, System.currentTimeMillis() - MediaIndex.FRESH_MS)
                    if (batch.isEmpty()) break
                    batch.forEach { if (!isStopped) analyzeOne(analyzer, it) }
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

    private suspend fun analyzeOne(analyzer: Analyzer, shot: Screenshot): Screenshot? {
        val dao = Graph.db.screenshots()
        val rules = Graph.db.categories().enabledRules()
        return try {
            val result = analyzer.analyze(shot, rules)
            dao.saveAnalysis(result.screenshot, result.found)
            result.screenshot
        } catch (e: MlKitException) {
            // The model went missing or is busy: keep it pending for the next run
            if (e.errorCode == MlKitException.UNAVAILABLE) return null
            dao.update(shot.copy(analysisState = Analysis.FAILED))
            null
        } catch (e: Exception) {
            // Deleted meanwhile, unreadable or corrupt: don't retry forever
            dao.update(shot.copy(analysisState = Analysis.FAILED))
            null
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
        if (settings.notifyNew) NewScreenshotNotification.show(context, current, dao.foundNow(current.id))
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
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork("analysis-backlog", policy, request)
}
