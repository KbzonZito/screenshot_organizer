package dev.martinvergara.capturas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_NEW = "new_screenshot"
    const val CHANNEL_CLEANUP = "cleanup"
    const val CHANNEL_REMINDERS = "reminders"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_NEW, context.getString(R.string.channel_new), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.channel_new_description)
                    setSound(null, null)
                },
                NotificationChannel(CHANNEL_CLEANUP, context.getString(R.string.channel_cleanup), NotificationManager.IMPORTANCE_LOW).apply {
                    description = context.getString(R.string.channel_cleanup_description)
                },
                NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_reminders_description)
                },
            ),
        )
    }
}
