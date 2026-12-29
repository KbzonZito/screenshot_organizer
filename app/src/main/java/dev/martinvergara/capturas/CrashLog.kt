package dev.martinvergara.capturas

import android.content.Context
import android.os.Build
import java.io.File
import java.time.LocalDateTime

/**
 * The last crash, written to a file inside the app. Nothing is sent: "Report a problem" shows it,
 * and it only leaves the phone if the user sends it. Exceptions carry code, not screenshot text.
 */
object CrashLog {
    private const val MAX = 4000

    fun install(context: Context) {
        val file = file(context)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.writeText("${LocalDateTime.now().withNano(0)} · ${BuildConfig.VERSION_NAME}\n${trace(error)}")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Only the kind of each error and where it happened: messages could quote a file name or a text. */
    fun trace(error: Throwable): String = generateSequence(error) { it.cause }.take(5).joinToString("\nCaused by: ") { e ->
        e.javaClass.name + e.stackTrace.take(25).joinToString("") { "\n  at $it" }
    }.take(MAX)

    fun report(context: Context): String = buildString {
        appendLine("Shoebox ${BuildConfig.VERSION_NAME}")
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
        val crash = file(context).takeIf { it.exists() }?.readText()
        if (crash != null) {
            appendLine()
            appendLine("Last crash: $crash")
        }
    }.trim()

    fun clear(context: Context) {
        file(context).delete()
    }

    private fun file(context: Context) = File(context.filesDir, "last-crash.txt")
}
