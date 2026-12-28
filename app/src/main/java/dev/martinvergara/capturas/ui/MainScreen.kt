package dev.martinvergara.capturas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.expiredNow
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.ui.categories.CategoriesScreen
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.home.HomeScreen
import dev.martinvergara.capturas.ui.settings.SettingsScreen
import dev.martinvergara.capturas.ui.temporary.TemporaryScreen

enum class Tab(val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    Home(R.string.tab_home, Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    Categories(R.string.tab_categories, Icons.Outlined.Category, Icons.Filled.Category),
    Temporary(R.string.tab_temporary, Icons.Outlined.HourglassBottom, Icons.Filled.HourglassBottom),
    Settings(R.string.tab_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
}

/** Tabs live in a bottom navigation bar so everything is within thumb reach. */
@Composable
fun MainScreen(navigator: Navigator, onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val tick = rememberTick()
    // Each tab keeps its scroll position while another one is open
    val tabStates = rememberSaveableStateHolder()
    val expiredIds by remember { Graph.db.screenshots().expiredNow() }.collectAsStateWithLifecycle(emptyList())

    // Back from another tab returns to Home before leaving the app
    BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = tab,
                // Material "fade through": the old tab fades out quickly, the new one fades in while growing slightly
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 90, easing = LinearOutSlowInEasing)) +
                        scaleIn(tween(220, delayMillis = 90, easing = FastOutSlowInEasing), initialScale = 0.94f)) togetherWith
                        fadeOut(tween(90))
                },
                label = "tab",
            ) { current ->
                tabStates.SaveableStateProvider(current.name) { when (current) {
                    Tab.Home -> HomeScreen(navigator, onSearch = { navigator.open(SearchRoute()) })
                    Tab.Categories -> CategoriesScreen(navigator)
                    Tab.Temporary -> TemporaryScreen(navigator)
                    Tab.Settings -> SettingsScreen(navigator, onUpdate = onUpdateSettings)
                } }
            }
        }
        NavigationBar {
            val expired = expiredIds.size
            Tab.entries.forEach { item ->
                val selected = item == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            tick()
                            tab = item
                        }
                    },
                    icon = {
                        BadgedBox(badge = { if (item == Tab.Temporary && expired > 0) Badge { Text(expired.toString()) } }) {
                            Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null)
                        }
                    },
                    label = { Text(stringResource(item.label)) },
                )
            }
        }
    }
}
