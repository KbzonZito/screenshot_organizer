package dev.martinvergara.capturas

import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.martinvergara.capturas.media.IMAGES
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.ui.AppRequest
import dev.martinvergara.capturas.ui.CapturasApp
import dev.martinvergara.capturas.ui.onboarding.OnboardingScreen
import dev.martinvergara.capturas.ui.theme.CapturasTheme
import dev.martinvergara.capturas.ui.theme.isDark
import dev.martinvergara.capturas.ui.vault.Vault
import dev.martinvergara.capturas.work.Jobs
import dev.martinvergara.capturas.work.NewScreenshotNotification
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// AppCompatActivity: lets the in-app language picker work on every Android version
class MainActivity : AppCompatActivity() {
    private var hasAccess by mutableStateOf(false)
    private var request by mutableStateOf<AppRequest?>(null)
    private var pendingSync: Job? = null

    /** While the app is open, a new screenshot shows up at once instead of waiting for WorkManager. */
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            pendingSync?.cancel()
            pendingSync = lifecycleScope.launch {
                delay(600)
                Jobs.syncAndQueue(applicationContext)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        hasAccess = Jobs.hasMediaAccess(this)
        handle(intent)

        setContent {
            val loaded: AppSettings? by Graph.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            // Keep the splash until settings load, so the theme never flashes
            splash.setKeepOnScreenCondition { loaded == null }
            val settings = loaded ?: return@setContent
            val dark = settings.isDark()

            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            CompositionLocalProvider(LocalAppSettings provides settings) {
                CapturasTheme(settings) {
                    val update: ((AppSettings) -> AppSettings) -> Unit = { transform ->
                        lifecycleScope.launch { Graph.settings.update(transform) }
                    }
                    if (!hasAccess) {
                        OnboardingScreen(onGranted = ::onAccessGranted)
                    } else {
                        CapturasApp(
                            onUpdateSettings = update,
                            request = request,
                            onRequestHandled = { request = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        hasAccess = Jobs.hasMediaAccess(this)
        if (hasAccess) {
            contentResolver.registerContentObserver(IMAGES, true, observer)
            lifecycleScope.launch { Jobs.syncAndQueue(applicationContext) }
        }
    }

    override fun onStop() {
        contentResolver.unregisterContentObserver(observer)
        if (!isChangingConfigurations) Vault.lock()
        super.onStop()
    }

    private fun onAccessGranted() {
        hasAccess = true
        lifecycleScope.launch { Graph.settings.update { it.copy(onboarded = true, seenVersion = BuildConfig.VERSION_NAME.substringBefore('-')) } }
        Jobs.schedule(this)
        contentResolver.registerContentObserver(IMAGES, true, observer)
        lifecycleScope.launch { Jobs.syncAndQueue(applicationContext) }
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val id = intent.getLongExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, -1)
        when {
            id >= 0 -> {
                NewScreenshotNotification.cancel(this, id)
                request = AppRequest.Open(id)
            }
            intent.getBooleanExtra(EXTRA_TRASH_EXPIRED, false) -> request = AppRequest.TrashExpired
        }
        intent.removeExtra(NewScreenshotNotification.EXTRA_SCREENSHOT)
        intent.removeExtra(EXTRA_TRASH_EXPIRED)
    }

    companion object {
        const val EXTRA_TRASH_EXPIRED = "trash_expired"
    }
}
