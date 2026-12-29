package dev.martinvergara.capturas.actions

import android.content.Context
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.SavedLink
import dev.martinvergara.capturas.index.Screenshot
import kotlinx.coroutines.flow.first

/** Links saved from screenshots: always in the app's own list, and in Obsidian when a vault is connected. */
object Links {
    /** Returns how many were not saved yet. */
    suspend fun save(context: Context, shot: Screenshot, found: List<Found>): Int =
        save(context, found.filter { it.type == FoundType.Link.name }.map { SavedLink(it.value, it.display, shot.sourceApp, shot.dateTaken) })

    suspend fun save(context: Context, links: List<SavedLink>): Int {
        val added = Graph.db.links().insert(links.distinctBy { it.url }).count { it >= 0 }
        if (Graph.settings.settings.first().vaultUri != null) sendPending(context)
        return added
    }

    /** Writes the ones not in Obsidian yet. Returns how many were written, or -1 if the vault can't be. */
    suspend fun sendPending(context: Context): Int {
        val pending = Graph.db.links().unsent()
        if (pending.isEmpty()) return 0
        val written = Obsidian.appendLinks(context, pending)
        if (written >= 0) Graph.db.links().markSent(pending.map { it.url }, System.currentTimeMillis())
        return written
    }
}
