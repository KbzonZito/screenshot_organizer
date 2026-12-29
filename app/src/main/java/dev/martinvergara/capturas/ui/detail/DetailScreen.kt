package dev.martinvergara.capturas.ui.detail

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import dev.martinvergara.capturas.actions.Links
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.analysis.Sensitive
import dev.martinvergara.capturas.index.CustomCategory
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Rule
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.model.CategoryKey
import dev.martinvergara.capturas.model.categoryInfo
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.BrowseLists
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.ShareRoute
import dev.martinvergara.capturas.ui.components.AlbumPicker
import dev.martinvergara.capturas.ui.components.AppIcon
import dev.martinvergara.capturas.ui.components.BoxAction
import dev.martinvergara.capturas.ui.components.BoxBar
import dev.martinvergara.capturas.ui.components.CategoryPicker
import dev.martinvergara.capturas.ui.components.CollectionPicker
import dev.martinvergara.capturas.ui.components.HandRow
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.components.rememberTrash
import dev.martinvergara.capturas.ui.components.shareScreenshots
import dev.martinvergara.capturas.ui.expenses.ExpenseSheet
import dev.martinvergara.capturas.ui.vault.Locked
import dev.martinvergara.capturas.ui.vault.PrivateScreen
import dev.martinvergara.capturas.ui.vault.Vault
import dev.martinvergara.capturas.ui.vault.VaultConfirm
import kotlinx.coroutines.launch

/** Terms to highlight when the detail was opened from a search ("search:<query>"). */
fun highlightTerms(listKey: String): List<String> =
    if (listKey.startsWith("search:")) listKey.removePrefix("search:").split(Regex("\\s+")).filter { it.length >= 2 } else emptyList()

@Composable
fun DetailScreen(startId: Long, listKey: String, navigator: Navigator) {
    val ids = remember(listKey, startId) { BrowseLists.get(listKey)?.takeIf { startId in it } ?: listOf(startId) }
    val pager = rememberPagerState(initialPage = ids.indexOf(startId).coerceAtLeast(0)) { ids.size }
    var zoomed by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    val terms = remember(listKey) { highlightTerms(listKey) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { ids[it] },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val shot by Graph.db.screenshots().observe(ids[page]).collectAsStateWithLifecycle(null)
            shot?.takeIf { !it.vaulted || Vault.unlocked }?.let { s ->
                val highlights = remember(s.lines, terms) { OcrLines.matching(OcrLines.decode(s.lines), terms) }
                val found by Graph.db.screenshots().found(s.id).collectAsStateWithLifecycle(emptyList())
                val marks = remember(s.lines, found) {
                    val lines = OcrLines.decode(s.lines)
                    found.mapNotNull { f -> lines.firstOrNull { f.display in it.text || f.value in it.text }?.let { it to f.display } }
                }
                ZoomableScreenshot(
                    marks = marks,
                    onMark = { QuickActions.copy(context, it) },
                    id = s.id,
                    width = s.width,
                    height = s.height,
                    highlights = highlights,
                    onZoomChange = { zoomed = it },
                    onTap = { chrome = !chrome },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
        }

        val currentId = ids.getOrNull(pager.currentPage)
        val current by remember(currentId) {
            currentId?.let { Graph.db.screenshots().observe(it) } ?: kotlinx.coroutines.flow.flowOf(null)
        }.collectAsStateWithLifecycle(null)

        // Also covers a screenshot of the vault reached any other way, such as a reminder
        if (current?.vaulted == true) {
            PrivateScreen()
            if (!Vault.unlocked) {
                Surface(Modifier.fillMaxSize()) { Locked(navigator::back) }
                return@Box
            }
        }

        AnimatedVisibility(
            visible = chrome && current != null,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            current?.let { DetailChrome(it, navigator, snackbar) }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
}

/** Everything over the image, at the bottom: what was found, then the actions. */
@Composable
private fun DetailChrome(shot: Screenshot, navigator: Navigator, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val tick = rememberTick()
    val found by Graph.db.screenshots().found(shot.id).collectAsStateWithLifecycle(emptyList())
    val custom by Graph.db.categories().custom().collectAsStateWithLifecycle(emptyList())
    val settings = LocalAppSettings.current
    var reminding by remember { mutableStateOf(false) }
    var collecting by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var locking by remember { mutableStateOf(false) }
    var expense by remember { mutableStateOf<Expense?>(null) }
    // The amount already known, or an empty one to fill in
    val openExpense: () -> Unit = {
        scope.launch {
            expense = Graph.db.expenses().of(listOf(shot.id)).firstOrNull()?.copy(excluded = false)
                ?: Expense(shot.id, shot.sourceApp.orEmpty(), 0, "$", shot.dateTaken)
        }
    }
    var picking by remember { mutableStateOf(false) }
    var textSheet by remember { mutableStateOf(false) }
    var moreSheet by remember { mutableStateOf(false) }
    val trash = rememberTrash { ok -> if (ok) navigator.back() }
    val category = categoryInfo(shot.category, custom)
    val ruleAction = stringResource(R.string.rule_create)

    BoxBar {
        // Header: app, category
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shot.sourcePackage != null) AppIcon(shot.sourcePackage, Modifier.size(22.dp))
            Text(
                shot.sourceApp ?: stringResource(R.string.unknown_app),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AssistChip(
                onClick = { picking = true },
                label = { Text(category?.name ?: stringResource(R.string.no_category)) },
                leadingIcon = { Icon(category?.icon ?: Icons.AutoMirrored.Outlined.Label, null, Modifier.size(18.dp)) },
            )
        }

        if (shot.title.isNotBlank()) {
            Text(shot.title, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        // Found things, as one-tap actions
        if (found.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                found.forEach { f ->
                    FoundChip(f) { if (f.type == FoundType.Money.name) openExpense() else QuickActions.open(context, f, shot.note.ifBlank { null }) }
                }
            }
        }

        // Actions
        HandRow(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            BoxAction(Icons.AutoMirrored.Outlined.ArrowBack, R.string.back) { navigator.back() }
            BoxAction(Icons.Outlined.TextSnippet, R.string.action_text) { textSheet = true }
            val temporary = shot.keepState == Keep.TEMPORARY
            val kept = shot.keepState == Keep.KEPT
            if (!shot.vaulted) BoxAction(Icons.Outlined.HourglassBottom, R.string.action_temporary, active = temporary) {
                tick()
                scope.launch { if (temporary) KeepActions.release(listOf(shot.id)) else KeepActions.makeTemporary(listOf(shot.id)) }
            }
            BoxAction(Icons.Outlined.PushPin, R.string.action_keep, active = kept) {
                tick()
                scope.launch { if (kept) KeepActions.release(listOf(shot.id)) else KeepActions.keep(listOf(shot.id)) }
            }
            BoxAction(Icons.Outlined.Share, R.string.action_share) {
                // With something private in it, first a look at what is going out
                if (Sensitive.find(shot.text).isEmpty()) shareScreenshots(context, listOf(shot.id)) else navigator.open(ShareRoute(shot.id))
            }
            BoxAction(Icons.Outlined.Delete, R.string.action_trash) { trash(listOf(shot.id)) }
            BoxAction(Icons.Outlined.MoreVert, R.string.action_more) { moreSheet = true }
        }
    }

    if (picking) {
        CategoryPicker(
            current = shot.category,
            onPick = { key ->
                picking = false
                val app = shot.sourceApp
                scope.launch {
                    KeepActions.setCategory(listOf(shot.id), key)
                    // A correction can become a rule for every screenshot from the same app
                    if (app != null && key != shot.category) {
                        val result = snackbar.showSnackbar(
                            ruleQuestionFor(context, app, key, custom),
                            actionLabel = ruleAction,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            Graph.db.categories().insertRule(Rule(field = "app", value = app, category = key))
                        }
                    }
                }
            },
            onDismiss = { picking = false },
        )
    }
    if (textSheet) TextSheet(shot, onDismiss = { textSheet = false })
    if (moreSheet) {
        MoreSheet(
            shot = shot,
            found = found,
            vaultReady = settings.vaultUri != null,
            onObsidian = { note ->
                scope.launch {
                    val ok = Obsidian.sendScreenshot(context, shot, note)
                    snackbar.showSnackbar(resources.getString(if (ok) R.string.obsidian_sent else R.string.obsidian_failed))
                }
            },
            onSaveLinks = {
                scope.launch {
                    val n = Links.save(context, shot, found)
                    snackbar.showSnackbar(resources.getQuantityString(R.plurals.links_saved, n, n))
                }
            },
            onRemind = { reminding = true },
            onCollect = { collecting = true },
            onAlbum = { moving = true },
            onCrop = { navigator.open(ShareRoute(shot.id)) },
            onExpense = openExpense,
            onVault = { if (shot.vaulted) scope.launch { KeepActions.takeOutOfVault(listOf(shot.id)) } else locking = true },
            onDismiss = { moreSheet = false },
        )
    }
    if (collecting) CollectionPicker(listOf(shot.id)) { collecting = false }
    if (moving) AlbumPicker(listOf(shot.id)) { moving = false }
    if (reminding) ReminderSheet(shot, found, onDismiss = { reminding = false })
    expense?.let { ExpenseSheet(it, onOpen = null, onDismiss = { expense = null }) }
    if (locking) VaultConfirm(setOf(shot.id), onDone = { locking = false; navigator.back() }, onDismiss = { locking = false })
}

private fun ruleQuestionFor(context: Context, app: String, key: String, custom: List<CustomCategory>): String {
    val name = CategoryKey.base(key)?.let { context.getString(it.label) }
        ?: custom.firstOrNull { CategoryKey.custom(it.id) == key }?.name ?: key
    return context.getString(R.string.rule_question, app, name)
}

fun foundIcon(type: String): ImageVector = when (FoundType.of(type)) {
    FoundType.Link -> Icons.Outlined.Link
    FoundType.Email -> Icons.Outlined.Email
    FoundType.Phone -> Icons.Outlined.Phone
    FoundType.Date -> Icons.Outlined.Event
    FoundType.Place -> Icons.Outlined.Place
    FoundType.Wifi -> Icons.Outlined.Wifi
    FoundType.Pass -> Icons.Outlined.ConfirmationNumber
    FoundType.Code -> Icons.Outlined.QrCode2
    FoundType.Tracking -> Icons.Outlined.LocalShipping
    FoundType.Coupon -> Icons.Outlined.LocalOffer
    FoundType.Money, null -> Icons.Outlined.AttachMoney
}

@Composable
private fun FoundChip(found: Found, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(found.display, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) },
        leadingIcon = { Icon(foundIcon(found.type), null, Modifier.size(18.dp)) },
    )
}
