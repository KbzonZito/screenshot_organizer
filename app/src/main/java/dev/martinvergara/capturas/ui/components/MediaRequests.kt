package dev.martinvergara.capturas.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.work.Jobs
import kotlinx.coroutines.launch

/**
 * Sends screenshots to the system trash. The system asks for confirmation, unless the app has
 * "Media management" access (MANAGE_MEDIA), in which case it goes straight through.
 * [onDone] gets whether they went to the trash.
 */
@Composable
fun rememberTrash(onDone: (Boolean) -> Unit = {}): (Collection<Long>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val ok = result.resultCode == Activity.RESULT_OK
        if (ok) scope.launch { Jobs.syncAndQueue(context) }
        onDone(ok)
    }
    return remember(launcher) {
        { ids ->
            if (ids.isNotEmpty()) {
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
