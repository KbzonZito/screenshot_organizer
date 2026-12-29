package dev.martinvergara.capturas

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import dev.martinvergara.capturas.analysis.DuplicateIndex
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.media.InstalledApps
import dev.martinvergara.capturas.media.MediaIndex
import dev.martinvergara.capturas.settings.SettingsRepository
import dev.martinvergara.capturas.work.Jobs

/** The app's shared objects, created once. Small enough that a DI framework would cost more than it gives. */
object Graph {
    lateinit var app: Context
        private set
    val db by lazy { AppDatabase.create(app) }
    val settings by lazy { SettingsRepository(app) }
    val installedApps by lazy { InstalledApps(app) }
    val duplicates by lazy { DuplicateIndex(db) }
    val mediaIndex by lazy { MediaIndex(app, db.screenshots(), duplicates, installedApps) }

    fun init(context: Context) {
        app = context.applicationContext
    }
}

class CapturasApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifications.createChannels(this)
        Jobs.schedule(this)
        CrashLog.install(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .crossfade(true)
            .build()
}
