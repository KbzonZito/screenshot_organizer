package dev.martinvergara.capturas.extras

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Quick Settings tile: "the next screenshot is temporary". Arm it before a screenshot you only
 * need for a moment; it goes to the trash on its own after the usual days.
 */
class TemporaryTile : TileService() {
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { render(Graph.settings.settings.first().nextIsTemporary) }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            var on = false
            Graph.settings.update { s -> s.copy(nextIsTemporary = !s.nextIsTemporary).also { on = it.nextIsTemporary } }
            render(on)
        }
    }

    private suspend fun render(on: Boolean) {
        val tile = qsTile ?: return
        val days = Graph.settings.settings.first().temporaryDays
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.subtitle = if (on) resources.getQuantityString(R.plurals.days, days, days) else getString(R.string.tile_off)
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
