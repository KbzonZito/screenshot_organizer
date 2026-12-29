package dev.martinvergara.capturas.ui

import android.provider.MediaStore
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.martinvergara.capturas.BuildConfig
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.about.AboutScreen
import dev.martinvergara.capturas.ui.about.LicensesScreen
import dev.martinvergara.capturas.ui.about.WhatsNewSheet
import dev.martinvergara.capturas.ui.categories.CategoryScreen
import dev.martinvergara.capturas.ui.categories.RulesScreen
import dev.martinvergara.capturas.ui.components.TrashUndoHost
import dev.martinvergara.capturas.ui.components.rememberTrash
import dev.martinvergara.capturas.ui.detail.DetailScreen
import dev.martinvergara.capturas.ui.duplicates.DuplicatesScreen
import dev.martinvergara.capturas.ui.expenses.ExpensesScreen
import dev.martinvergara.capturas.ui.links.LinksScreen
import dev.martinvergara.capturas.ui.review.ReviewScreen
import dev.martinvergara.capturas.ui.search.SearchScreen
import dev.martinvergara.capturas.ui.settings.SettingsScreen
import dev.martinvergara.capturas.ui.stats.StatsScreen
import dev.martinvergara.capturas.ui.vault.VaultScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object MainRoute : NavKey

/** One screenshot, swiping through the list it was opened from ([BrowseLists]). */
@Serializable
data class DetailRoute(val id: Long, val listKey: String) : NavKey

@Serializable
data class SearchRoute(val app: String? = null) : NavKey

@Serializable
data class CategoryRoute(val key: String) : NavKey

@Serializable
data object RulesRoute : NavKey

@Serializable
data object DuplicatesRoute : NavKey

@Serializable
data object StatsRoute : NavKey

@Serializable
data object ReviewRoute : NavKey

@Serializable
data object ExpensesRoute : NavKey

@Serializable
data object LinksRoute : NavKey

@Serializable
data object VaultRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object AboutRoute : NavKey

@Serializable
data object LicensesRoute : NavKey

/** Something the activity was asked to do from outside (a notification). */
sealed interface AppRequest {
    data class Open(val id: Long) : AppRequest
    data object TrashExpired : AppRequest
}

/** Where screens send the user. One object instead of a lambda per destination. */
class Navigator(private val backStack: MutableList<NavKey>) {
    fun open(route: NavKey) {
        backStack.add(route)
    }

    fun openScreenshot(id: Long, listKey: String, ids: List<Long>) {
        BrowseLists.put(listKey, ids)
        // The list is read before opening, so a quick double tap gets here twice
        if (backStack.lastOrNull() !is DetailRoute) backStack.add(DetailRoute(id, listKey))
    }

    fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
}

/**
 * Lists a detail screen swipes through, keyed by where it was opened from. Kept in memory only:
 * after process death the detail shows just the screenshot it was opened on.
 */
object BrowseLists {
    private val lists = HashMap<String, List<Long>>()
    fun put(key: String, ids: List<Long>) {
        lists[key] = ids
    }
    fun get(key: String): List<Long>? = lists[key]
}

private const val DURATION = 360

@Composable
fun CapturasApp(
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    request: AppRequest?,
    onRequestHandled: () -> Unit,
) {
    val backStack = rememberNavBackStack(MainRoute)
    val navigator = remember(backStack) { Navigator(backStack) }
    TrashUndoHost { AppContent(backStack, navigator, onUpdateSettings, request, onRequestHandled) }
}

@Composable
private fun AppContent(
    backStack: NavBackStack<NavKey>,
    navigator: Navigator,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    request: AppRequest?,
    onRequestHandled: () -> Unit,
) {
    val context = LocalContext.current
    val trash = rememberTrash()

    // Expired temporary screenshots: straight to the trash when the app has "Media management"
    // (no dialog), or when the user came from the cleanup notification (one confirmation)
    LifecycleResumeEffect(request) {
        val forced = request == AppRequest.TrashExpired
        val job = CoroutineScope(Dispatchers.Main).launch {
            if (forced || MediaStore.canManageMedia(context)) {
                val expired = Graph.db.screenshots().expired(System.currentTimeMillis())
                if (expired.isNotEmpty()) trash(expired)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(request) {
        when (val r = request) {
            is AppRequest.Open -> navigator.openScreenshot(r.id, "notification", listOf(r.id))
            AppRequest.TrashExpired, null -> {}
        }
        if (request != null) onRequestHandled()
    }

    News(onUpdateSettings)

    // The surface paints the theme background (the window one follows the system, not the app's theme)
    // and sets the default text color for every screen
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        NavDisplay(
            backStack = backStack,
            onBack = navigator::back,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { forward() },
            popTransitionSpec = { backward() },
            predictivePopTransitionSpec = { backward() },
            entryProvider = entryProvider {
                entry<MainRoute> { MainScreen(navigator, onUpdateSettings) }
                entry<DetailRoute> { DetailScreen(it.id, it.listKey, navigator) }
                entry<SearchRoute> { SearchScreen(it.app, navigator) }
                entry<CategoryRoute> { CategoryScreen(it.key, navigator) }
                entry<RulesRoute> { RulesScreen(navigator) }
                entry<DuplicatesRoute> { DuplicatesScreen(navigator) }
                entry<StatsRoute> { StatsScreen(navigator) }
                entry<ReviewRoute> { ReviewScreen(navigator) }
                entry<ExpensesRoute> { ExpensesScreen(navigator) }
                entry<LinksRoute> { LinksScreen(navigator) }
                entry<VaultRoute> { VaultScreen(navigator) }
                entry<SettingsRoute> { SettingsScreen(navigator, onUpdateSettings) }
                entry<AboutRoute> { AboutScreen(navigator) }
                entry<LicensesRoute> { LicensesScreen(navigator) }
            },
        )
    }
}

/** Once after an update. A fresh install has nothing new to tell. */
@Composable
private fun News(onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit) {
    val settings = LocalAppSettings.current
    val version = BuildConfig.VERSION_NAME.substringBefore('-')
    if (settings.seenVersion != version && settings.onboarded) WhatsNewSheet { onUpdateSettings { it.copy(seenVersion = version) } }
    LaunchedEffect(Unit) {
        if (settings.firstUsedAt == 0L) onUpdateSettings { it.copy(firstUsedAt = System.currentTimeMillis()) }
    }
}

// Forward: the new screen grows in from slightly smaller; back: it shrinks away
private fun forward(): ContentTransform =
    (fadeIn(tween(DURATION, easing = FastOutSlowInEasing)) +
        scaleIn(tween(DURATION, easing = FastOutSlowInEasing), initialScale = 0.92f)) togetherWith
        (fadeOut(tween(DURATION / 2)) + scaleOut(tween(DURATION), targetScale = 1.04f))

private fun backward(): ContentTransform =
    (fadeIn(tween(DURATION)) + scaleIn(tween(DURATION), initialScale = 1.04f)) togetherWith
        (fadeOut(tween(DURATION / 2)) + scaleOut(tween(DURATION, easing = FastOutSlowInEasing), targetScale = 0.92f))
