package dev.martinvergara.capturas

import android.Manifest
import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import dev.martinvergara.capturas.index.Analysis
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.CapturasApp
import dev.martinvergara.capturas.ui.onboarding.OnboardingScreen
import dev.martinvergara.capturas.ui.theme.CapturasTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Only what the screens need: the real one also starts background work. */
class ScreensApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}

/** The way in and the way out, through the real screens. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = ScreensApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val dao get() = Graph.db.screenshots()
    private fun text(id: Int) = app.getString(id)

    @Before fun clean() = runBlocking(Dispatchers.IO) { Graph.db.clearAllTables() }

    @Test
    fun welcomeAsksForAccessAndSaysWhatToDoWithoutIt() {
        var granted = false
        compose.setContent { CapturasTheme(AppSettings()) { OnboardingScreen(onGranted = { granted = true }) } }
        compose.onNodeWithText(text(R.string.welcome_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.welcome_grant)).performClick()
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).lastRequestedPermission
        assertTrue(Manifest.permission.READ_MEDIA_IMAGES in asked.requestedPermissions)

        // Said no: the button now leads to the settings, where it can still be allowed
        compose.runOnUiThread {
            compose.activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, IntArray(asked.requestedPermissions.size) { -1 })
        }
        compose.waitUntilAtLeastOneExists(hasText(text(R.string.welcome_denied)), 5_000)
        assertEquals(false, granted)
        compose.onNodeWithText(text(R.string.welcome_open_settings)).performClick()
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun temporaryFromTheDetailShowsUpInItsTab() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        runBlocking {
            dao.insertAll(
                listOf(
                    Screenshot(
                        id = 1, displayName = "a.png", relativePath = "Pictures/Screenshots/", dateTaken = System.currentTimeMillis(), size = 1, width = 1080, height = 2340,
                        mimeType = "image/png", generation = 1, text = "hola", sourceApp = "Maps", category = "Place", analysisState = Analysis.DONE,
                    ),
                ),
            )
        }
        val settings = AppSettings(onboarded = true, seenVersion = BuildConfig.VERSION_NAME.substringBefore('-'))
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides settings) {
                CapturasTheme(settings) { CapturasApp(onUpdateSettings = {}, request = null, onRequestHandled = {}) }
            }
        }
        val thumb = hasContentDescription("Maps", substring = true) and hasClickAction()
        compose.waitUntilAtLeastOneExists(thumb, 10_000)
        compose.onAllNodes(thumb)[0].performClick()

        val mark = (hasText(text(R.string.action_temporary)) or hasContentDescription(text(R.string.action_temporary))) and hasClickAction()
        compose.waitUntilAtLeastOneExists(hasText(text(R.string.action_share)), 10_000)
        compose.onAllNodes(mark).let { nodes -> nodes[nodes.fetchSemanticsNodes().lastIndex] }.performClick()
        compose.waitUntil(5_000) { runBlocking { dao.get(1) }?.keepState == Keep.TEMPORARY }
        assertNotNull(runBlocking { dao.get(1) }!!.expiresAt)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        val tab = hasContentDescription(text(R.string.tab_temporary)) or hasText(text(R.string.tab_temporary))
        compose.waitUntilAtLeastOneExists(tab and hasClickAction(), 10_000)
        compose.onAllNodes(tab and hasClickAction())[0].performClick()
        compose.waitUntilAtLeastOneExists(thumb, 10_000)
        compose.onNodeWithText(text(R.string.temporary_empty_title)).assertDoesNotExist()
    }
}
