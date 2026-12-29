package dev.martinvergara.capturas.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.work.Jobs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What the index knew about screenshots sent to the trash, to put back on "Undo". */
class TrashedRows(val shots: List<Screenshot>, val found: List<Found>, val expenses: List<Expense>)

/** Offers "Undo" after screenshots go to the trash. Lives above navigation, so it outlasts the screen that trashed them. */
fun interface TrashUndo {
    fun offer(rows: TrashedRows)
}

val LocalTrashUndo = staticCompositionLocalOf<TrashUndo?> { null }

/**
 * Hosts the "Moved to trash · Undo" snackbar. Undo takes the files out of the system trash
 * (no dialog with "Media management" access) and restores what the index knew about them, so
 * categories, notes and kept/temporary survive. An expired temporary that comes back is kept.
 */
@Composable
fun TrashUndoHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var restoring by remember { mutableStateOf<TrashedRows?>(null) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val rows = restoring ?: return@rememberLauncherForActivityResult
        restoring = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        scope.launch {
            val now = System.currentTimeMillis()
            val dao = Graph.db.screenshots()
            // Groups may have changed since: place() below works them out again
            dao.insertAll(rows.shots.map { it.copy(dupGroup = null) }.map { if (it.keepState == Keep.TEMPORARY && (it.expiresAt ?: Long.MAX_VALUE) <= now) it.copy(keepState = Keep.KEPT, expiresAt = null) else it })
            dao.insertFound(rows.found)
            rows.expenses.forEach { Graph.db.expenses().save(it) }
            rows.shots.forEach { Graph.duplicates.place(it.id) }
            rows.shots.firstOrNull()?.let { BoxMotion.fallIn(it.id) }
            Jobs.syncAndQueue(context)
        }
    }
    val undo = remember(restore) {
        TrashUndo { rows ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val n = rows.shots.size
                val result = snackbar.showSnackbar(
                    message = resources.getQuantityString(R.plurals.moved_to_trash, n, n),
                    actionLabel = resources.getString(R.string.undo),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    restoring = rows
                    val request = MediaStore.createTrashRequest(context.contentResolver, rows.shots.map { screenshotUri(it.id) }, false)
                    restore.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }
            }
        }
    }
    CompositionLocalProvider(LocalTrashUndo provides undo) {
        Box(Modifier.fillMaxSize()) {
            content()
            // Above the bottom bars, still within thumb reach
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 152.dp))
        }
    }
}

/**
 * Sends screenshots to the system trash. The system asks for confirmation, unless the app has
 * "Media management" access (MANAGE_MEDIA), in which case it goes straight through.
 * [onDone] gets whether they went to the trash; then "Undo" is offered.
 */
@Composable
fun rememberTrash(onDone: (Boolean) -> Unit = {}): (Collection<Long>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalTrashUndo.current
    var saved by remember { mutableStateOf<TrashedRows?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val ok = result.resultCode == Activity.RESULT_OK
        if (ok) {
            saved?.let { undo?.offer(it); it.shots.firstOrNull()?.let { s -> BoxMotion.takeOut(s.id) } }
            Graph.app.let { app -> CoroutineScope(Dispatchers.IO).launch { Jobs.syncAndQueue(app) } }
        }
        saved = null
        onDone(ok)
    }
    return remember(launcher) {
        { ids ->
            if (ids.isNotEmpty()) scope.launch {
                // Remember the index rows before the files go: the sync after trashing removes them
                val dao = Graph.db.screenshots()
                val shots = dao.getAll(ids.toList())
                saved = TrashedRows(shots, shots.flatMap { dao.foundNow(it.id) }, ids.chunked(500).flatMap { Graph.db.expenses().of(it) })
                val request = MediaStore.createTrashRequest(context.contentResolver, ids.map(::screenshotUri), true)
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }
        }
    }
}

fun shareScreenshots(context: Context, ids: Collection<Long>) {
    val uris = ArrayList(ids.map(::screenshotUri))
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
}

/** Opens the screenshot in the Gallery (or whatever handles images). */
fun openInGallery(context: Context, id: Long) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(screenshotUri(id), "image/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(intent) }
}
