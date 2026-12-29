package dev.martinvergara.capturas.actions

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.provider.CalendarContract
import android.provider.Settings
import dev.martinvergara.capturas.analysis.FoundType
import dev.martinvergara.capturas.analysis.WifiCode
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
            FoundType.Wifi -> WifiCode.parse(found.value)?.let(::wifiIntent)
            FoundType.Money, FoundType.Pass, FoundType.Code, FoundType.Tracking, FoundType.Coupon, null -> null
        }
        // Codes show shortened: what gets copied is the whole thing
        val text = if (FoundType.of(found.type) in listOf(FoundType.Code, FoundType.Pass)) found.value else found.display
        if (intent == null) copy(context, text) else runCatching { context.startActivity(intent) }.onFailure { copy(context, text) }
    }

    /** Opens the calendar app with the event filled in; the user saves it there. */
    fun calendarIntent(found: Found, title: String?): Intent {
        val start = found.at ?: System.currentTimeMillis()
        val name = found.title ?: title
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, found.allDay)
        if (!found.allDay) intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, found.until?.takeIf { it > start } ?: (start + TimeUnit.HOURS.toMillis(1)))
        if (!name.isNullOrBlank()) intent.putExtra(CalendarContract.Events.TITLE, name)
        if (!found.place.isNullOrBlank()) intent.putExtra(CalendarContract.Events.EVENT_LOCATION, found.place)
        return intent
    }

    /** The system's own "Save this network?" screen, with the network filled in. */
    private fun wifiIntent(code: WifiCode): Intent {
        val network = WifiNetworkSuggestion.Builder().setSsid(code.ssid).setIsHiddenSsid(code.hidden).apply {
            if (code.password != null) if (code.security == "SAE") setWpa3Passphrase(code.password) else setWpa2Passphrase(code.password)
        }.build()
        return Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(network))
    }

    /** Back to the page a screenshot came from: its title, searched in the browser. */
    fun searchWeb(context: Context, words: String) {
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, words)
        val page = Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(words)))
        runCatching { context.startActivity(search) }.recoverCatching { context.startActivity(page) }
    }

    fun copy(context: Context, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", text))
    }
}
