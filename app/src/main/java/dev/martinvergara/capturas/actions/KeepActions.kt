package dev.martinvergara.capturas.actions

import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.index.Keep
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

    suspend fun markReviewed(ids: Collection<Long>) {
        dao.markReviewed(ids.toList())
    }
}
