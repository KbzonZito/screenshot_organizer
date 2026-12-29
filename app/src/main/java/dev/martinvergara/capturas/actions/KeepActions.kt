package dev.martinvergara.capturas.actions

import dev.martinvergara.capturas.Graph
import android.content.Context
import dev.martinvergara.capturas.extras.RecentWidget
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.work.NewScreenshotNotification
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** User decisions on screenshots: category, temporary, kept. */
object KeepActions {
    private val dao get() = Graph.db.screenshots()

    suspend fun makeTemporary(ids: Collection<Long>, days: Int? = null) {
        val d = days ?: Graph.settings.settings.first().temporaryDays
        dao.setKeep(ids.toList(), Keep.TEMPORARY, System.currentTimeMillis() + TimeUnit.DAYS.toMillis(d.toLong()))
        dao.markReviewed(ids.toList())
    }

    suspend fun keep(ids: Collection<Long>) {
        dao.setKeep(ids.toList(), Keep.KEPT, null)
        dao.markReviewed(ids.toList())
    }

    /** Back to neither temporary nor kept. */
    suspend fun release(ids: Collection<Long>) {
        dao.setKeep(ids.toList(), Keep.NONE, null)
    }

    suspend fun setCategory(ids: Collection<Long>, key: String) {
        dao.setCategory(ids.toList(), key)
    }

    /** Out of every list, the widget and the notifications. */
    suspend fun putInVault(context: Context, ids: Collection<Long>) {
        dao.putInVault(ids.toList())
        ids.forEach { NewScreenshotNotification.cancel(context, it) }
        runCatching { RecentWidget.refresh(context) }
    }

    suspend fun takeOutOfVault(ids: Collection<Long>) = dao.takeOutOfVault(ids.toList())

    suspend fun markReviewed(ids: Collection<Long>) {
        dao.markReviewed(ids.toList())
    }
}
