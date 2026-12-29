package dev.martinvergara.capturas.ui

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.expiredNow
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.ui.categories.CategoriesScreen
import dev.martinvergara.capturas.ui.components.BoxBar
import dev.martinvergara.capturas.ui.components.BoxMotion
import dev.martinvergara.capturas.ui.components.FallingScreenshots
import dev.martinvergara.capturas.ui.components.SelectionBar
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.home.HomeScreen
import dev.martinvergara.capturas.ui.settings.StyleScreen
import dev.martinvergara.capturas.ui.temporary.TemporaryScreen
import java.text.NumberFormat
import java.util.concurrent.TimeUnit

enum class Tab(val label: Int, val icon: ImageVector) {
    Home(R.string.tab_home, Icons.Outlined.Home),
    Categories(R.string.tab_categories, Icons.Outlined.Folder),
    Temporary(R.string.tab_temporary, Icons.Outlined.HourglassEmpty),
    Style(R.string.tab_style, Icons.Outlined.Tune),
}

/**
 * The tabs over the box. The box holds the search and the tabs, shrinks to just the search while
 * scrolling down, and turns into the actions while there is a selection.
 */
@Composable
fun MainScreen(navigator: Navigator, onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var selected by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var small by rememberSaveable { mutableStateOf(false) }
    // Each tab keeps its scroll position while another one is open
    val tabStates = rememberSaveableStateHolder()

    val shrink = remember {
        val spoken = context.getSystemService(AccessibilityManager::class.java)
        object : NestedScrollConnection {
            var moved = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y * moved < 0) moved = 0f
                moved += consumed.y
                // With a screen reader the tabs never go away
                if (moved < -60f && !spoken.isTouchExplorationEnabled) small = true
                if (moved > 30f) small = false
                return Offset.Zero
            }
        }
    }

    // A screenshot taken while the app is open falls into the box
    LaunchedEffect(Unit) {
        var last: Long? = null
        Graph.db.screenshots().newest().collect { shot ->
            val fresh = shot != null && System.currentTimeMillis() - shot.at < TimeUnit.MINUTES.toMillis(1)
            if (last != null && shot != null && shot.id != last && fresh) BoxMotion.fallIn(shot.id)
            last = shot?.id ?: -1
        }
    }

    // Back clears the selection, then returns to Home, before leaving the app
    BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home; small = false }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).nestedScroll(shrink)) {
            AnimatedContent(
                targetState = tab,
                // Material "fade through": the old tab fades out quickly, the new one fades in while growing slightly
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 90, easing = LinearOutSlowInEasing)) +
                        scaleIn(tween(220, delayMillis = 90, easing = FastOutSlowInEasing), initialScale = 0.96f)) togetherWith
                        fadeOut(tween(90))
                },
                label = "tab",
            ) { current ->
                tabStates.SaveableStateProvider(current.name) {
                    when (current) {
                        Tab.Home -> HomeScreen(navigator, selected, onSelect = { selected = it })
                        Tab.Categories -> CategoriesScreen(navigator)
                        Tab.Temporary -> TemporaryScreen(navigator, selected, onSelect = { selected = it })
                        Tab.Style -> StyleScreen(navigator, onUpdateSettings)
                    }
                }
            }
            FallingScreenshots()
        }
        AnimatedContent(
            targetState = selected.isNotEmpty(),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) },
            label = "box",
        ) { selecting ->
            if (selecting) {
                SelectionBar(selected, onClear = { selected = emptySet() }, navigator = navigator)
            } else {
                MainBox(tab, small, navigator) { tab = it; small = false }
            }
        }
    }
}

@Composable
private fun MainBox(tab: Tab, small: Boolean, navigator: Navigator, onTab: (Tab) -> Unit) {
    val dao = Graph.db.screenshots()
    val tick = rememberTick()
    val totals by remember { dao.totals() }.collectAsStateWithLifecycle(null)
    val expired by remember { dao.expiredNow() }.collectAsStateWithLifecycle(emptyList())
    val fresh by remember { dao.toReviewCount(System.currentTimeMillis() - REVIEW_WINDOW) }.collectAsStateWithLifecycle(0)
    val count = totals?.count ?: 0

    BoxBar {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { navigator.open(SearchRoute()) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (count == 0) stringResource(R.string.search_hint)
                    else pluralStringResource(R.plurals.search_in, count, NumberFormat.getIntegerInstance().format(count)),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tab == Tab.Home && fresh > 0) {
                Button(
                    onClick = { navigator.open(ReviewRoute) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.review_n, fresh)) }
            }
        }
        AnimatedVisibility(!small, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Tab.entries.forEach { item ->
                    TabItem(item, item == tab, if (item == Tab.Temporary) expired.size else 0) {
                        if (item != tab) {
                            tick()
                            onTab(item)
                        }
                    }
                }
            }
        }
        if (small) Spacer(Modifier.height(4.dp))
    }
}

/** The open tab shows its name; the others, only their icon. */
@Composable
private fun TabItem(tab: Tab, open: Boolean, badge: Int, onClick: () -> Unit) {
    val name = stringResource(tab.label)
    Row(
        Modifier
            .heightIn(min = 52.dp)
            .selectable(open, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = name }
            .padding(horizontal = 16.dp)
            .animateContentSize(tween(220)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgedBox(badge = { if (badge > 0) Badge(contentColor = MaterialTheme.colorScheme.onError) { Text(badge.toString()) } }) {
            Icon(tab.icon, contentDescription = null)
        }
        if (open) Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** How far back "new" goes: older ones are still in the review deck, but don't nag. */
private val REVIEW_WINDOW = TimeUnit.DAYS.toMillis(7)
