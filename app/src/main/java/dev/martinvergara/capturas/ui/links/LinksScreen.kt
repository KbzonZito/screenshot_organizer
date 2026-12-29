package dev.martinvergara.capturas.ui.links

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Links
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.SolidButton
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/** Links saved from screenshots. They live here; Obsidian is one more place they can go. */
@Composable
fun LinksScreen(navigator: Navigator) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val links by remember { Graph.db.links().all() }.collectAsStateWithLifecycle(null)
    val vault = LocalAppSettings.current.vaultUri != null
    val pending = links.orEmpty().count { it.sentAt == null }
    var message by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (links?.isEmpty() == true) {
                Box(Modifier.padding(20.dp)) { EmptyState(Icons.Outlined.Link, stringResource(R.string.links_none), stringResource(R.string.links_none_body)) }
            } else {
                LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 20.dp)) {
                    item { Text(stringResource(R.string.links), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 12.dp)) }
                    items(links.orEmpty(), key = { it.url }) { link ->
                        Column(Modifier.animateItem()) {
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f).clickable {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url))) }.onFailure { QuickActions.copy(context, link.url) }
                                    }.padding(vertical = 10.dp),
                                ) {
                                    Text(link.display, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val day = Instant.ofEpochMilli(link.takenAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                                    Text(
                                        listOfNotNull(link.sourceApp, day).joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { QuickActions.copy(context, link.url) }) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy)) }
                                IconButton(onClick = { scope.launch { Graph.db.links().delete(link) } }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
        BackBox(navigator::back) {
            if (vault && pending > 0) {
                SolidButton(stringResource(R.string.send_to_obsidian), {
                    scope.launch {
                        val n = Links.sendPending(context)
                        message = resources.getString(if (n >= 0) R.string.obsidian_sent else R.string.obsidian_failed)
                    }
                }, Modifier.weight(1f), Icons.Outlined.NoteAdd)
            }
        }
    }
}
