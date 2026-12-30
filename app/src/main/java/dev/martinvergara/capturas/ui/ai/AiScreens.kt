package dev.martinvergara.capturas.ui.ai

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Albums
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.ai.AiApps
import dev.martinvergara.capturas.ai.AiBatchWorker
import dev.martinvergara.capturas.ai.AiReader
import dev.martinvergara.capturas.ai.AskTheBox
import dev.martinvergara.capturas.ai.Call
import dev.martinvergara.capturas.ai.Function
import dev.martinvergara.capturas.ai.Problem
import dev.martinvergara.capturas.ai.Reply
import dev.martinvergara.capturas.ai.Request
import dev.martinvergara.capturas.ai.ShoeboxAi
import dev.martinvergara.capturas.ai.Status
import dev.martinvergara.capturas.index.Ai
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.about.openWeb
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.BoxBar
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.settings.Section
import java.util.Locale
import kotlinx.coroutines.launch

fun problemText(context: Context, problem: String?): String = context.getString(
    when (Problem.entries.firstOrNull { it.name == problem }) {
        Problem.Off -> R.string.ai_problem_off
        Problem.NoKey -> R.string.ai_problem_no_key
        Problem.BadKey -> R.string.ai_problem_bad_key
        Problem.Cap -> R.string.ai_problem_cap
        Problem.Offline -> R.string.ai_problem_offline
        Problem.Busy -> R.string.ai_problem_busy
        Problem.Credit -> R.string.ai_problem_credit
        Problem.Refused -> R.string.ai_problem_refused
        else -> R.string.ai_problem_failed
    },
)

/** Millionths of a dollar, as money. */
fun dollars(micros: Long): String = "US$" + String.format(Locale.getDefault(), if (micros in 1..9_999) "%.4f" else "%.2f", micros / 1_000_000.0)

/** The optional companion: whether it is there, what never goes to it, and reading old screenshots. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiScreen(navigator: Navigator, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = LocalAppSettings.current
    val apps by remember { Graph.db.screenshots().apps() }.collectAsStateWithLifecycle(emptyList())
    var installed by remember { mutableStateOf(ShoeboxAi.installed(context)) }
    var status by remember { mutableStateOf<Status?>(null) }
    // The request for the old ones and what it would cost, shown before sending anything
    var batch by remember { mutableStateOf<Pair<Request, Long>?>(null) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val blocked = remember(apps, settings.aiAllowed, settings.aiBlocked) { apps.map { it.sourceApp }.filter { AiApps.isBlocked(it, settings) } }
    val unread by remember(blocked) { Graph.db.screenshots().unreadByAiCount(blocked) }.collectAsStateWithLifecycle(0)
    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            installed = ShoeboxAi.installed(context)
            status = ShoeboxAi.status(context)
            if ((status?.waiting ?: 0) > 0) AiBatchWorker.now(context)
        }
        onPauseOrDispose { job.cancel() }
    }

    Column(Modifier.fillMaxSize()) {
        TabPage("Shoebox AI", Modifier.weight(1f)) {
            val quiet = MaterialTheme.colorScheme.onSurfaceVariant
            Text(stringResource(R.string.ai_what), Modifier.fillMaxWidth())
            Section(stringResource(R.string.ai_never)) { Text(stringResource(R.string.ai_never_body), color = quiet) }
            if (apps.isNotEmpty()) Section(stringResource(R.string.ai_apps)) {
                Text(stringResource(R.string.ai_apps_body), color = quiet)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Blocked ones first
                    apps.sortedBy { it.sourceApp !in blocked }.take(60).forEach { a ->
                        val off = a.sourceApp in blocked
                        FilterChip(
                            selected = off,
                            onClick = { onUpdate { AiApps.set(it, a.sourceApp, !off) } },
                            label = { Text(a.sourceApp) },
                            leadingIcon = if (off) { { Icon(Icons.Outlined.Block, null, Modifier.size(18.dp)) } } else null,
                        )
                    }
                }
            }
            val s = status
            if (installed) Section(stringResource(R.string.ai_state)) {
                Text(
                    when {
                        s == null -> stringResource(R.string.ai_problem_failed)
                        !s.ready -> stringResource(R.string.ai_problem_no_key)
                        s.on.isEmpty() -> stringResource(R.string.ai_none_on)
                        else -> pluralStringResource(R.plurals.ai_on, s.on.size, s.on.size) + " · " + stringResource(R.string.ai_spent, dollars(s.spent), dollars(s.cap))
                    },
                    Modifier.fillMaxWidth(),
                )
                if ((s?.waiting ?: 0) > 0) Text(pluralStringResource(R.plurals.ai_waiting, s!!.waiting, s.waiting), color = quiet)
                else if (s?.has(Function.Titles) == true && unread > 0) {
                    val ready = batch
                    if (ready == null) LineButton(pluralStringResource(R.plurals.ai_old, unread, unread), {
                        working = true
                        message = null
                        scope.launch {
                            val request = AiBatchWorker.request(context, s)
                            val reply = request?.let { ShoeboxAi.run(context, it, Call.ESTIMATE) }
                            if (request != null && reply?.problem == null) batch = request to reply!!.cost else message = problemText(context, reply?.problem)
                            working = false
                        }
                    }, Modifier.fillMaxWidth(), Icons.Outlined.AutoAwesome, enabled = !working)
                    else {
                        val n = ready.first.items.size
                        Text(pluralStringResource(R.plurals.ai_old_confirm, n, n, dollars(ready.second)))
                        LineButton(stringResource(R.string.ai_old_send), {
                            working = true
                            scope.launch {
                                val reply = AiBatchWorker.start(context, ready.first)
                                message = if (reply.problem == null) resources.getString(R.string.ai_old_sent) else problemText(context, reply.problem)
                                batch = null
                                status = ShoeboxAi.status(context)
                                working = false
                            }
                        }, Modifier.fillMaxWidth(), Icons.AutoMirrored.Outlined.Send, enabled = !working)
                    }
                }
                message?.let { Text(it) }
            }
        }
        BackBox(navigator::back) {
            if (installed) SolidButton(stringResource(R.string.ai_open), { ShoeboxAi.launch(context) }, Modifier.weight(1f), Icons.Outlined.OpenInNew)
            else SolidButton(stringResource(R.string.ai_get), { openWeb(context, ShoeboxAi.WEB) }, Modifier.weight(1f), Icons.Outlined.GetApp)
        }
    }
}

/** A question to all the screenshots. The answer says which ones it came from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskScreen(initial: String, navigator: Navigator) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var question by rememberSaveable { mutableStateOf(initial) }
    var asked by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var sources by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var working by remember { mutableStateOf(false) }
    fun ask() {
        if (question.isBlank() || working) return
        keyboard?.hide()
        working = true
        scope.launch {
            val reply: Reply? = AskTheBox.ask(context, question)
            asked = question
            answer = when {
                reply == null -> resources.getString(R.string.ask_nothing)
                reply.problem != null -> problemText(context, reply.problem)
                else -> reply.text
            }
            sources = reply?.sources.orEmpty()
            working = false
        }
    }
    LaunchedEffect(Unit) { if (initial.isNotBlank() && asked.isEmpty()) ask() }

    Column(Modifier.fillMaxSize().imePadding()) {
        TabPage(stringResource(R.string.ask_title), Modifier.weight(1f)) {
            if (working) CircularProgressIndicator()
            else if (asked.isEmpty()) Text(stringResource(R.string.ask_body), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                Text(asked, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                SelectionContainer { Text(answer, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
                if (sources.isNotEmpty()) {
                    Text(stringResource(R.string.ask_sources), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val open = stringResource(R.string.expense_open)
                        sources.forEach { id ->
                            AsyncImage(
                                screenshotUri(id), open,
                                Modifier.width(96.dp).aspectRatio(0.75f).clip(MaterialTheme.shapes.small).clickable { navigator.openScreenshot(id, "ask", sources) },
                                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                            )
                        }
                    }
                    Text(stringResource(R.string.ask_check), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        BoxBar {
            HandRow(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = navigator::back, Modifier.size(56.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                TextField(
                    question, { question = it.take(400) }, Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.ask_hint)) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { ask() }),
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
                )
                IconButton(onClick = ::ask, enabled = question.isNotBlank() && !working) { Icon(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.ask_send)) }
            }
        }
    }
}

/** On the text of one screenshot: read it better, translate it, or turn it into a tidy note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiActions(shot: Screenshot) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = LocalAppSettings.current
    val status by produceState<Status?>(null) { value = ShoeboxAi.status(context) }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var formatted by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<Boolean?>(null) }
    val s = status ?: return
    if (!ShoeboxAi.allowed(shot, settings)) return
    fun run(f: Function) {
        working = true
        problem = null
        result = null
        sent = null
        scope.launch {
            val reply = if (f == Function.Titles) AiReader.read(context, shot.id, s) ?: Reply()
            else ShoeboxAi.run(context, Request(f.name, ShoeboxAi.language(context), listOf(ShoeboxAi.item(shot))))
            problem = reply.problem
            if (reply.problem == null && reply.text.isNotBlank()) result = reply.text
            formatted = f == Function.Format
            working = false
        }
    }
    val canRead = shot.aiState != Ai.DONE && (s.has(Function.Titles) || s.has(Function.Describe))
    if (!canRead && !s.has(Function.Translate) && !s.has(Function.Format)) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val icon: @Composable () -> Unit = { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)) }
        if (canRead) AssistChip({ run(Function.Titles) }, { Text(stringResource(R.string.ai_read)) }, enabled = !working, leadingIcon = icon)
        if (shot.text.isNotBlank()) {
            if (s.has(Function.Translate)) AssistChip({ run(Function.Translate) }, { Text(stringResource(R.string.ai_translate)) }, enabled = !working, leadingIcon = icon)
            if (s.has(Function.Format)) AssistChip({ run(Function.Format) }, { Text(stringResource(R.string.ai_format)) }, enabled = !working, leadingIcon = icon)
        }
        if (working) CircularProgressIndicator(Modifier.size(28.dp))
    }
    problem?.let { Text(problemText(context, it), color = MaterialTheme.colorScheme.error) }
    result?.let { text ->
        SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ QuickActions.copy(context, text) }, { Text(stringResource(R.string.copy_all)) }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)) })
            if (formatted && settings.vaultUri != null) AssistChip({
                scope.launch { sent = Obsidian.writeNote(context, Albums.clean(shot.title.ifBlank { shot.displayName.substringBeforeLast('.') }), text) }
            }, { Text(stringResource(R.string.send_to_obsidian)) }, leadingIcon = { Icon(Icons.Outlined.NoteAdd, null, Modifier.size(18.dp)) })
        }
        sent?.let { Text(stringResource(if (it) R.string.obsidian_sent else R.string.obsidian_failed)) }
    }
}
