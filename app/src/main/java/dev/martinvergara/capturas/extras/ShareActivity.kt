package dev.martinvergara.capturas.extras

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Links
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.analysis.Extractors
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.SavedLink
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.theme.CapturasTheme
import java.time.LocalDateTime
import kotlinx.coroutines.launch

/** "Share → Shoebox" from any app: images go to Obsidian with a note, links to the list of links. */
class ShareActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val images = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
            // Only what other apps offer: never a path into this app's own files
            .filter { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (images.isEmpty() && text.isBlank()) {
            finish()
            return
        }
        setContent {
            val settings by Graph.settings.settings.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            CompositionLocalProvider(LocalAppSettings provides s) {
                CapturasTheme(s) { if (images.isEmpty()) SharedText(text) else SharedImages(images, text, s.vaultUri != null) }
            }
        }
    }

    private fun done(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    @Composable
    private fun SharedText(text: String) {
        val scope = rememberCoroutineScope()
        val now = remember { System.currentTimeMillis() }
        val links = remember(text) {
            Extractors.all(text, LocalDateTime.now())
                .filter { it.type == FoundType.Link }.map { SavedLink(it.value, it.display, null, now) }.distinctBy { it.url }
        }
        Sheet(stringResource(R.string.save_links_here)) {
            if (links.isEmpty()) Text(stringResource(R.string.share_no_links)) else links.forEach { Text(it.display, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            SolidButton(
                stringResource(R.string.save), {
                    scope.launch {
                        val n = Links.save(this@ShareActivity, links)
                        done(resources.getQuantityString(R.plurals.links_saved, n, n))
                    }
                },
                Modifier.fillMaxWidth(), enabled = links.isNotEmpty(),
            )
        }
    }

    @Composable
    private fun SharedImages(images: List<Uri>, text: String, connected: Boolean) {
        var note by remember { mutableStateOf(text) }
        var failed by remember { mutableStateOf(false) }
        var sending by remember { mutableStateOf(false) }
        // What is already in the vault is not sent twice when only some failed
        var left by remember { mutableStateOf(images) }
        val scope = rememberCoroutineScope()
        Sheet(stringResource(R.string.send_to_obsidian)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                left.forEach {
                    AsyncImage(
                        model = it, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.height(200.dp).clip(MaterialTheme.shapes.extraSmall),
                    )
                }
            }
            if (connected) {
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.obsidian_note)) }, minLines = 2)
            } else {
                Text(stringResource(R.string.obsidian_connect_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (failed) Text(stringResource(R.string.obsidian_failed), color = MaterialTheme.colorScheme.error)
            SolidButton(stringResource(R.string.send_to_obsidian), {
                sending = true
                scope.launch {
                    left = left.filterNot { Obsidian.sendShared(this@ShareActivity, it, note) }
                    sending = false
                    failed = left.isNotEmpty()
                    if (!failed) done(getString(R.string.obsidian_sent))
                }
            }, Modifier.fillMaxWidth(), enabled = connected && !sending)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Sheet(title: String, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(onDismissRequest = ::finish) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}
