package dev.martinvergara.capturas.work

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.actions.Backup
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Weekly backup in the folder the user picked, keeping the last four. Does nothing without a folder. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val folder = Graph.settings.settings.first().backupUri ?: return Result.success()
        val ok = runCatching { write(folder) }.getOrDefault(false)
        Graph.settings.update { it.copy(backupFailed = !ok, lastBackupAt = if (ok) System.currentTimeMillis() else it.lastBackupAt) }
        return Result.success()
    }

    private suspend fun write(folder: String): Boolean {
        val dir = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folder))?.takeIf { it.canWrite() } ?: return false
        val name = "$PREFIX${LocalDate.now()}.json"
        val file = dir.findFile(name) ?: dir.createFile("application/json", name) ?: return false
        Backup.export(applicationContext, file.uri)
        val names = dir.listFiles().mapNotNull { it.name }
        old(names).forEach { dir.findFile(it)?.delete() }
        return true
    }

    companion object {
        private const val PREFIX = "shoebox-auto-"
        private val ours = Regex("""shoebox-auto-\d{4}-\d{2}-\d{2}\.json""")

        /** The backups to delete: only files this worker named, past the newest four. */
        fun old(names: List<String>): List<String> = names.filter(ours::matches).sortedDescending().drop(4)

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("backup", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<BackupWorker>().build())
        }
    }
}
