package dev.martinvergara.capturas.extras

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.theme.CapturasTheme
import kotlinx.coroutines.launch

/** "Share → Capturas" from any app: the image goes to Obsidian with a note. */
class ShareActivity : AppCompatActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (uri == null) {
            finish()
            return
        }
        setContent {
            val settings by Graph.settings.settings.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            CompositionLocalProvider(LocalAppSettings provides s) {
                CapturasTheme(s) {
                    var note by remember { mutableStateOf(intent.getStringExtra(Intent.EXTRA_TEXT) ?: "") }
                    var status by remember { mutableStateOf<String?>(null) }
                    val scope = rememberCoroutineScope()
                    ModalBottomSheet(onDismissRequest = ::finish) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(stringResource(R.string.send_to_obsidian), style = MaterialTheme.typography.titleLarge)
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp)),
                            )
                            if (s.vaultUri == null) {
                                Text(stringResource(R.string.obsidian_connect_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it },
                                    label = { Text(stringResource(R.string.obsidian_note)) },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                                TextButton(onClick = ::finish) { Text(stringResource(R.string.cancel)) }
                                Button(enabled = s.vaultUri != null, onClick = {
                                    scope.launch {
                                        if (Obsidian.sendShared(this@ShareActivity, uri, note)) {
                                            android.widget.Toast.makeText(this@ShareActivity, R.string.obsidian_sent, android.widget.Toast.LENGTH_SHORT).show()
                                            finish()
                                        } else {
                                            status = getString(R.string.obsidian_failed)
                                        }
                                    }
                                }) { Text(stringResource(R.string.send_to_obsidian)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
