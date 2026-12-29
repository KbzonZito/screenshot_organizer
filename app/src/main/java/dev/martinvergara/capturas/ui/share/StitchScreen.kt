package dev.martinvergara.capturas.ui.share

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.SharedCopy
import dev.martinvergara.capturas.actions.Stitch
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.work.Jobs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The long image before it is saved. The screenshots it is made of stay as they are. */
@Composable
fun StitchScreen(ids: List<Long>, navigator: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // Full size to save; the preview goes in slices, since a view can't draw a picture this tall at once
    val made by produceState<Pair<Stitch.Result?, List<Bitmap>>?>(null) {
        value = withContext(Dispatchers.Default) {
            val result = runCatching { Stitch.make(context, Graph.db.screenshots().getAll(ids)) }.getOrNull()
            result to result?.image?.let(::slices).orEmpty()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val now = made
            when {
                now == null -> CircularProgressIndicator()
                now.first == null -> Box(Modifier.padding(20.dp)) { EmptyState(Icons.Outlined.BrokenImage, stringResource(R.string.stitch_failed), stringResource(R.string.stitch_failed_body, Stitch.MAX)) }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    now.second.forEach { Image(it.asImageBitmap(), null, Modifier.widthIn(max = 420.dp).fillMaxWidth(0.72f), contentScale = ContentScale.FillWidth) }
                }
            }
        }
        val result = made?.first
        if (result != null && result.gaps > 0) Text(pluralStringResource(R.plurals.stitch_gaps, result.gaps, result.gaps), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
        if (failed) Text(stringResource(R.string.stitch_not_saved), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
        BackBox(navigator::back) {
            SolidButton(stringResource(R.string.save), {
                saving = true
                scope.launch {
                    val last = Graph.db.screenshots().getAll(ids).maxByOrNull { it.dateTaken }
                    val id = if (last != null && result != null) Stitch.save(context, result.image, last) else null
                    saving = false
                    if (id == null) { failed = true; return@launch }
                    Jobs.syncAndQueue(context)
                    navigator.replace { openScreenshot(id, "stitch", listOf(id)) }
                }
            }, Modifier.weight(1f), Icons.Outlined.SaveAlt, enabled = result != null && !saving)
            IconButton(enabled = result != null, onClick = { scope.launch { result?.let { SharedCopy.share(context, SharedCopy.write(context, it.image)) } } }) {
                Icon(Icons.Outlined.Share, stringResource(R.string.action_share))
            }
        }
    }
}

private fun slices(image: Bitmap): List<Bitmap> {
    val width = minOf(image.width, 720)
    val step = 1600
    return (0 until image.height step step).map { top ->
        val tall = minOf(step, image.height - top)
        val slice = Bitmap.createBitmap(image, 0, top, image.width, tall)
        Bitmap.createScaledBitmap(slice, width, (tall * width / image.width).coerceAtLeast(1), true)
    }
}
