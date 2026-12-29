package dev.martinvergara.capturas.extras

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.martinvergara.capturas.ui.theme.boxScheme
import kotlinx.coroutines.flow.first
import android.widget.RemoteViews
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.MainActivity
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.work.NewScreenshotNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home screen widget with the three latest screenshots; each opens in the app. */
class RecentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                render(context, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val images = intArrayOf(R.id.widget_image_1, R.id.widget_image_2, R.id.widget_image_3)

        /** Called after a new screenshot is analyzed. */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RecentWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val latest = Graph.db.screenshots().latest(3)
            val views = RemoteViews(context.packageName, R.layout.widget_recent)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_title))
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val scheme = boxScheme(Graph.settings.settings.first().style, night, Color(context.getColor(android.R.color.system_accent1_200)))
            views.setInt(R.id.widget_title, "setBackgroundColor", scheme.primaryContainer.toArgb())
            views.setTextColor(R.id.widget_title, scheme.onPrimaryContainer.toArgb())
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            images.forEachIndexed { i, view ->
                val thumb = latest.getOrNull(i)
                if (thumb == null) {
                    views.setImageViewBitmap(view, null)
                    return@forEachIndexed
                }
                runCatching { context.contentResolver.loadThumbnail(screenshotUri(thumb.id), Size(300, 540), null) }
                    .getOrNull()?.let { views.setImageViewBitmap(view, it) }
                val open = PendingIntent.getActivity(
                    context, 100 + i,
                    Intent(context, MainActivity::class.java)
                        .putExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, thumb.id)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(view, open)
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
