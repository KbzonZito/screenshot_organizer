package dev.martinvergara.capturas.work

import android.app.AlarmManager
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.MainActivity
import dev.martinvergara.capturas.Notifications
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.index.Screenshot
import dev.martinvergara.capturas.media.screenshotUri
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** "Remind me of this": a notification at a chosen time that opens the screenshot. */
object Reminders {
    enum class Preset { Tonight, Tomorrow, Saturday }

    fun presets(now: LocalDateTime): Map<Preset, LocalDateTime> = buildMap {
        if (now.hour < 19) put(Preset.Tonight, now.toLocalDate().atTime(20, 0))
        put(Preset.Tomorrow, now.toLocalDate().plusDays(1).atTime(9, 0))
        put(Preset.Saturday, now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).atTime(10, 0))
    }

    /** For something dated in the screenshot: two hours before, or that morning when it has no time. */
    fun before(date: LocalDateTime, allDay: Boolean, now: LocalDateTime): LocalDateTime? =
        (if (allDay) date.toLocalDate().atTime(LocalTime.of(9, 0)) else date.minusHours(2)).takeIf { it.isAfter(now) }

    /** For a coupon: the morning before its last day, or of that day when it is the only one left. */
    fun dayBefore(end: LocalDateTime, now: LocalDateTime): LocalDateTime? =
        listOf(end.toLocalDate().minusDays(1).atTime(10, 0), end.toLocalDate().atTime(9, 0)).firstOrNull { it.isAfter(now) }

    suspend fun set(context: Context, id: Long, at: Long) {
        Graph.db.screenshots().setReminder(id, at)
        schedule(context, id, at)
    }

    suspend fun cancel(context: Context, id: Long) {
        Graph.db.screenshots().setReminder(id, null)
        context.getSystemService(AlarmManager::class.java).cancel(intent(context, id))
    }

    /** Alarms are lost when the phone restarts. One that was due meanwhile goes off now. */
    suspend fun scheduleAll(context: Context) = Graph.db.screenshots().reminders().forEach { schedule(context, it.id, it.at) }

    // Not to the minute, which would need a special permission: a reminder can be a little late
    private fun schedule(context: Context, id: Long, at: Long) =
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context, id))

    private fun intent(context: Context, id: Long) = PendingIntent.getBroadcast(
        context, (id % 1_000_000_007).toInt(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Not the permission itself: Android 12 has none, and there notifications are on from the start. */
    fun canNotify(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    internal suspend fun fire(context: Context, id: Long) {
        val dao = Graph.db.screenshots()
        val shot = dao.get(id) ?: return // deleted meanwhile
        if (shot.remindAt == null) return
        if (canNotify(context)) notify(context, shot)
        dao.setReminder(id, null)
    }

    @SuppressLint("MissingPermission") // fire() checks canNotify first
    private fun notify(context: Context, shot: Screenshot) {
        val code = (shot.id % 1_000_000).toInt() * 4 + 2
        val open = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).putExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, shot.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        // One in the vault says nothing about itself
        if (!shot.vaulted) {
            builder.setContentText(shot.note.ifBlank { shot.text.lineSequence().firstOrNull { it.length > 3 }?.take(80) ?: shot.sourceApp ?: "" })
            runCatching { context.contentResolver.loadThumbnail(screenshotUri(shot.id), Size(360, 780), null) }.getOrNull()?.let(builder::setLargeIcon)
        }
        NotificationManagerCompat.from(context).notify(code, builder.build())
    }

    const val ACTION = "dev.martinvergara.capturas.REMIND"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                if (intent.action == Reminders.ACTION) Reminders.fire(context, intent.getLongExtra(NewScreenshotNotification.EXTRA_SCREENSHOT, -1))
                else Reminders.scheduleAll(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
