package dev.martinvergara.capturas.actions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.index.Found
import java.util.concurrent.TimeUnit

/**
 * What a tap on something found in a screenshot does. Everything goes through other apps by
 * intent (browser, calendar, maps, dialer), so this app needs no permission and no internet.
 */
object QuickActions {
    fun open(context: Context, found: Found, title: String? = null) {
        val intent = when (FoundType.of(found.type)) {
            FoundType.Link -> Intent(Intent.ACTION_VIEW, Uri.parse(found.value))
            FoundType.Email -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${found.value}"))
            FoundType.Phone -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${found.value}"))
            FoundType.Place -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(found.value)))
            FoundType.Date -> calendarIntent(found, title)
            FoundType.Money, null -> null
        }
        if (intent == null) copy(context, found.display) else runCatching { context.startActivity(intent) }.onFailure { copy(context, found.display) }
    }

    /** Opens the calendar app with the event filled in; the user saves it there. */
    fun calendarIntent(found: Found, title: String?): Intent {
        val start = found.at ?: System.currentTimeMillis()
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, found.allDay)
        if (!found.allDay) intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + TimeUnit.HOURS.toMillis(1))
        if (!title.isNullOrBlank()) intent.putExtra(CalendarContract.Events.TITLE, title)
        return intent
    }

    fun copy(context: Context, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", text))
    }
}
