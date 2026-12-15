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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.ui.categories.CategoriesScreen
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.home.HomeScreen
import dev.martinvergara.capturas.ui.settings.SettingsScreen
import dev.martinvergara.capturas.ui.temporary.TemporaryScreen
import kotlinx.coroutines.launch

enum class Tab(val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    Home(R.string.tab_home, Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    Categories(R.string.tab_categories, Icons.Outlined.Category, Icons.Filled.Category),
    Temporary(R.string.tab_temporary, Icons.Outlined.HourglassBottom, Icons.Filled.HourglassBottom),
    Settings(R.string.tab_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
}

/**
 * Tabs live in a bottom navigation bar so everything is within thumb reach.
 * Screens that open on top of the tabs (screenshot detail, duplicates) arrive with Navigation 3 in phase 1.
 */
@Composable
fun CapturasApp(onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val tick = rememberTick()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val comingSoon = stringResource(R.string.coming_soon)
    val showComingSoon: () -> Unit = {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(comingSoon)
        }
    }

    // Back from another tab returns to Home before leaving the app
    BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home }

    // The surface paints the theme background (the window one follows the system, not the app's theme)
    // and sets the default text color for every screen
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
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
                    when (current) {
                        Tab.Home -> HomeScreen(onSearch = showComingSoon)
                        Tab.Categories -> CategoriesScreen(onOpenCategory = { showComingSoon() })
                        Tab.Temporary -> TemporaryScreen()
                        Tab.Settings -> SettingsScreen(onUpdate = onUpdateSettings)
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
            NavigationBar {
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
                        icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        }
    }
}
