package dev.martinvergara.capturas.analysis

import androidx.room.withTransaction
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.index.HashRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Keeps the groups of [Duplicates] stored in the index, updated one screenshot at a time as they
 * are read or deleted, so the screens that show them open right away. Each step only looks at the
 * screenshots it can affect, and gives the same groups as comparing everything again ([rebuild]).
 */
class DuplicateIndex(private val db: AppDatabase) {
    private val dao = db.screenshots()

    fun groups(): Flow<List<DuplicateGroup>> = dao.grouped().map { rows ->
        rows.groupBy({ it.dupGroup }, { it.row }).values.filter { it.size > 1 }
            .map(Duplicates::describe)
            .sortedByDescending { it.keep.dateTaken }
    }.flowOn(Dispatchers.Default)

    /** After [id] was read, or came back from the trash. Also takes it out of a group it no longer fits in. */
    suspend fun place(id: Long) = db.withTransaction {
        val before = dao.groupsOf(listOf(id))
        val row = dao.hashOf(id)
        val matches = if (row == null) emptyList() else {
            (dao.sameHash(id, row.dHash, row.width, row.height) +
                dao.hashesBetween(id, row.dateTaken - Duplicates.windowMs, row.dateTaken + Duplicates.windowMs, row.width, row.height))
                .distinctBy { it.id }
                .filter { Duplicates.match(row, it) }
        }
        if (before.isEmpty() && matches.isEmpty()) return@withTransaction
        val touched = (before + matches.map { it.id }.chunked(CHUNK).flatMap { dao.groupsOf(it) }).distinct()
        regroup(touched, matches + listOfNotNull(row))
    }

    /** Deletes screenshots from the index and sorts out the groups they leave behind. */
    suspend fun delete(ids: List<Long>) = db.withTransaction {
        ids.chunked(CHUNK).forEach { chunk ->
            val touched = dao.groupsOf(chunk)
            dao.deleteIds(chunk)
            if (touched.isNotEmpty()) regroup(touched, emptyList())
        }
    }

    /** Everything from scratch: once, for an index made before groups were stored. */
    suspend fun rebuild() = db.withTransaction {
        dao.clearAllGroups()
        store(dao.hashes())
    }

    private suspend fun regroup(groups: List<Long>, extra: List<HashRow>) {
        val members = groups.chunked(CHUNK).flatMap { dao.inGroups(it) }
        groups.chunked(CHUNK).forEach { dao.clearGroups(it) }
        store((members + extra).distinctBy { it.id })
    }

    private suspend fun store(rows: List<HashRow>) {
        Duplicates.group(rows).forEach { group ->
            val ids = group.others.map { it.id } + group.keep.id
            val name = ids.min()
            ids.chunked(CHUNK).forEach { dao.setGroup(it, name) }
        }
    }

    private companion object {
        const val CHUNK = 500
    }
}
