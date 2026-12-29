package dev.martinvergara.capturas.ai

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.index.Ai
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** New screenshots, one by one, right after the phone has read them. Without signal it tries again later. */
class AiWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val status = ShoeboxAi.status(applicationContext) ?: return Result.success()
        val ids = inputData.getLongArray(IDS)?.toList().orEmpty()
        for (id in ids) {
            if (Graph.db.screenshots().get(id)?.aiState != Ai.NONE) continue
            val problem = AiReader.read(applicationContext, id, status)?.problem ?: continue
            // What the phone read stays; only what can get better on its own is worth another try
            if (problem == Problem.Offline.name || problem == Problem.Busy.name) return if (runAttemptCount < 5) Result.retry() else Result.success()
        }
        return Result.success()
    }

    companion object {
        private const val IDS = "ids"

        fun read(context: Context, id: Long) {
            if (!ShoeboxAi.installed(context)) return
            val request = OneTimeWorkRequestBuilder<AiWorker>().setInputData(workDataOf(IDS to longArrayOf(id)))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniqueWork("ai-$id", ExistingWorkPolicy.KEEP, request)
        }
    }
}

/** Old screenshots, all together and at half the price: the answers come within a day. */
class AiBatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        while (true) {
            val reply = ShoeboxAi.run(context, Request("", ShoeboxAi.language(context)), Call.BATCH_RESULTS)
            if (reply.problem == Problem.Off.name) return Result.success()
            if (reply.problem != null) break
            reply.reads.forEach { AiReader.apply(it) }
            when (reply.batch) {
                "waiting" -> break
                "more" -> continue
                else -> {
                    // Those without an answer can be asked about again
                    Graph.db.screenshots().forgetSentToAi()
                    return Result.success()
                }
            }
        }
        schedule(context, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        const val MOST = 500

        suspend fun blocked(): List<String> {
            val settings = Graph.settings.settings.first()
            return Graph.db.screenshots().apps().first().map { it.sourceApp }.filter { AiApps.isBlocked(it, settings) }
        }

        /** The next [MOST] screenshots as a request, or null when there are none to read. */
        suspend fun request(context: Context, status: Status): Request? {
            val shots = Graph.db.screenshots().unreadByAi(Long.MAX_VALUE, blocked(), MOST)
            val items = shots.mapNotNull { s -> AiReader.wanted(s, status).takeIf { it.isNotEmpty() }?.let { ShoeboxAi.item(s, it, 3000) } }
            if (items.isEmpty()) return null
            return Request(Function.Titles.name, ShoeboxAi.language(context), items, AiReader.categories(context))
        }

        suspend fun start(context: Context, request: Request): Reply {
            val reply = ShoeboxAi.run(context, request, Call.BATCH_START)
            if (reply.problem == null) {
                Graph.db.screenshots().setAiState(request.items.map { it.id }, Ai.SENT)
                schedule(context, ExistingWorkPolicy.REPLACE)
            }
            return reply
        }

        fun schedule(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<AiBatchWorker>().setInitialDelay(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniqueWork("ai-batch", policy, request)
        }

        fun now(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("ai-batch", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<AiBatchWorker>().build())
        }
    }
}
