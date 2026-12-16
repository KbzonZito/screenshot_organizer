package dev.martinvergara.capturas.work

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dev.martinvergara.capturas.analysis.OcrLines
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.MainActivity
import dev.martinvergara.capturas.Notifications
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.KeepActions
import dev.martinvergara.capturas.actions.Obsidian
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.Found
import dev.martinvergara.capturas.index.Keep
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import dev.martinvergara.capturas.model.CategoryKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Right after a screenshot: what it is and up to three actions that fit what was found
 * (save the link, create the event, temporary, keep, note to Obsidian). Actions run in the
 * background without opening the app, except the calendar, which opens prefilled.
 */
object NewScreenshotNotification {
    const val EXTRA_SCREENSHOT = "screenshot_id"
    const val KEY_NOTE = "note"

    suspend fun show(context: Context, shot: Screenshot, found: List<Found>) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val settings = Graph.settings.settings.first()
        val vault = settings.vaultUri != null
        val id = notificationId(shot.id)

        val category = shot.category?.let { key ->
            CategoryKey.base(key)?.let { context.getString(it.label) }
                ?: CategoryKey.customId(key)?.let { cid -> Graph.db.categories().custom().first().firstOrNull { it.id == cid }?.name }
        }
        val title = listOfNotNull(category, shot.sourceApp).joinToString(" · ").ifEmpty { context.getString(R.string.notification_new_title) }
        val firstFound = found.firstOrNull { it.type != FoundType.Money.name } ?: found.firstOrNull()
        val text = when {
            shot.keepState == Keep.TEMPORARY -> context.getString(R.string.notification_is_temporary)
            firstFound != null -> firstFound.display
            else -> shot.text.lineSequence().firstOrNull { it.length > 3 }?.take(80) ?: ""
        }

        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_SCREENSHOT, shot.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_NEW)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)

        runCatching { context.contentResolver.loadThumbnail(screenshotUri(shot.id), Size(720, 1560), null) }.getOrNull()?.let {
            builder.setLargeIcon(it)
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(band(it, shot)).bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText(text))
        }

        val actions = ArrayList<NotificationCompat.Action>()
        val links = found.filter { it.type == FoundType.Link.name }
        val date = found.firstOrNull { it.type == FoundType.Date.name }
        if (links.isNotEmpty() && vault) actions += action(context, shot.id, ACTION_SAVE_LINK, R.string.notification_save_link)
        if (date != null) {
            val calendar = PendingIntent.getActivity(
                context, id + 1, QuickActions.calendarIntent(date, null),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            actions += NotificationCompat.Action(0, context.getString(R.string.notification_event), calendar)
        }
        actions += if (shot.keepState == Keep.TEMPORARY) {
            action(context, shot.id, ACTION_KEEP, R.string.action_keep)
        } else {
            action(context, shot.id, ACTION_TEMPORARY, R.string.action_temporary)
        }
        if (vault) {
            val input = RemoteInput.Builder(KEY_NOTE).setLabel(context.getString(R.string.obsidian_note)).build()
            actions += NotificationCompat.Action.Builder(0, context.getString(R.string.notification_obsidian), receiverIntent(context, shot.id, ACTION_OBSIDIAN, mutable = true))
                .addRemoteInput(input)
                .setAllowGeneratedReplies(false)
                .build()
        }
        actions.take(3).forEach(builder::addAction)
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    /**
     * The notification shows a wide 2:1 picture and Android crops its center, which for a tall
     * screenshot is often empty. Crop a band starting at the first text instead.
     */
    private fun band(bitmap: android.graphics.Bitmap, shot: Screenshot): android.graphics.Bitmap {
        val height = (bitmap.width / 2).coerceAtMost(bitmap.height)
        val firstText = OcrLines.decode(shot.lines).minOfOrNull { it.t } ?: 0.05f
        val top = ((firstText * bitmap.height).toInt() - bitmap.height / 40).coerceIn(0, bitmap.height - height)
        return android.graphics.Bitmap.createBitmap(bitmap, 0, top, bitmap.width, height)
    }

    fun cancel(context: Context, screenshotId: Long) = NotificationManagerCompat.from(context).cancel(notificationId(screenshotId))

    private fun notificationId(screenshotId: Long) = (screenshotId % 1_000_000).toInt() * 4

    private fun action(context: Context, id: Long, action: String, label: Int) =
        NotificationCompat.Action(0, context.getString(label), receiverIntent(context, id, action))

    private fun receiverIntent(context: Context, id: Long, action: String, mutable: Boolean = false): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (notificationId(id) + action.hashCode()) and 0x7fffffff,
            Intent(context, NotificationActionReceiver::class.java).setAction(action).putExtra(EXTRA_SCREENSHOT, id),
            // RemoteInput needs a mutable intent to receive the typed text
            (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    const val ACTION_SAVE_LINK = "dev.martinvergara.capturas.SAVE_LINK"
    const val ACTION_TEMPORARY = "dev.martinvergara.capturas.TEMPORARY"
    const val ACTION_KEEP = "dev.martinvergara.capturas.KEEP"
    const val ACTION_OBSIDIAN = "dev.martinvergara.capturas.OBSIDIAN"
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, -1)
        if (id < 0) return
        val pending = goAsync()
        scope.launch {
            try {
                val dao = Graph.db.screenshots()
                when (intent.action) {
                    NewScreenshotNotification.ACTION_TEMPORARY -> KeepActions.makeTemporary(listOf(id))
                    NewScreenshotNotification.ACTION_KEEP -> KeepActions.keep(listOf(id))
                    NewScreenshotNotification.ACTION_SAVE_LINK -> dao.get(id)?.let { shot ->
                        Obsidian.saveLinks(context, shot, dao.foundNow(id).filter { it.type == FoundType.Link.name })
                    }
                    NewScreenshotNotification.ACTION_OBSIDIAN -> dao.get(id)?.let { shot ->
                        val note = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(NewScreenshotNotification.KEY_NOTE)?.toString() ?: ""
                        if (note.isNotBlank()) dao.setNote(id, note)
                        Obsidian.sendScreenshot(context, shot.copy(note = note), note)
                    }
                }
                NewScreenshotNotification.cancel(context, id)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
