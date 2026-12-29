package dev.martinvergara.capturas.ui.components

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Albums
import dev.martinvergara.capturas.index.Collection
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.work.Jobs
import kotlin.collections.Collection as Many
import kotlinx.coroutines.launch

/** A sheet with a title and its content, all of it above the keyboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitledSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

@Composable
fun SheetRow(icon: ImageVector, title: Int, summary: String?, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(stringResource(title)) },
    supportingContent = summary?.let { { Text(it) } },
    leadingContent = { Icon(icon, null) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
)

@Composable
fun NameDialog(title: Int, initial: String = "", onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.category_name)) }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Puts screenshots in one or several collections. With a single one, also takes it out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectionPicker(ids: Many<Long>, onDone: () -> Unit) {
    val dao = Graph.db.collections()
    val all by remember { dao.all() }.collectAsStateWithLifecycle(null)
    var marked by remember { mutableStateOf<Set<Long>?>(null) }
    var before by remember { mutableStateOf(emptySet<Long>()) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        before = ids.singleOrNull()?.let { dao.of(it).toSet() }.orEmpty()
        marked = before
    }
    TitledSheet(stringResource(R.string.collection_add), onDone) {
        if (all?.isEmpty() == true) Text(stringResource(R.string.collections_none_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            all.orEmpty().forEach { c ->
                val on = c.id in marked.orEmpty()
                FilterChip(on, { marked = marked.orEmpty().let { if (on) it - c.id else it + c.id } }, { Text(c.name) })
            }
            AssistChip({ creating = true }, { Text(stringResource(R.string.collection_new)) }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
        }
        SolidButton(stringResource(R.string.save), {
            val now = marked.orEmpty()
            scope.launch {
                (now - before).forEach { dao.add(it, ids) }
                (before - now).forEach { dao.remove(it, ids.toList()) }
                onDone()
            }
        }, Modifier.fillMaxWidth(), enabled = marked != null && marked != before)
    }
    if (creating) {
        NameDialog(R.string.collection_new, onSave = { name ->
            creating = false
            scope.launch { marked = marked.orEmpty() + dao.insert(Collection(name = name)) }
        }, onDismiss = { creating = false })
    }
}

/** Asks for an album and moves the files there. The system confirms first, unless "Media management" is allowed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumPicker(ids: Many<Long>, onDone: (moved: Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val albums by produceState<List<String>>(emptyList()) { value = Albums.names(context) }
    var name by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) scope.launch {
            Albums.move(context, ids, name)
            Jobs.syncNow(context)
            onDone(true)
        }
    }
    fun move(album: String) {
        name = Albums.clean(album)
        if (name.isBlank()) return
        val request = MediaStore.createWriteRequest(context.contentResolver, ids.map(::screenshotUri))
        launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }
    TitledSheet(stringResource(R.string.album_move), { onDone(false) }) {
        Text(stringResource(R.string.album_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            albums.take(20).forEach { a -> FilterChip(a == name, { name = a }, { Text(a) }) }
        }
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.album_name)) }, singleLine = true)
        SolidButton(stringResource(R.string.album_move_here), { move(name) }, Modifier.fillMaxWidth(), enabled = Albums.clean(name).isNotBlank())
    }
}

/** A screen's title with a line under it. */
@Composable
fun ScreenTitle(title: String, note: String?, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
    if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
