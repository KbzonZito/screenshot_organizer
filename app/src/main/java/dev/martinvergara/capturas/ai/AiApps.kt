package dev.martinvergara.capturas.ai

import dev.martinvergara.capturas.analysis.fold
import dev.martinvergara.capturas.settings.AppSettings

/** Apps whose screenshots never go to the AI: banks, wallets and password managers from the start, others by hand. */
object AiApps {
    private val money = Regex(
        """\b(banco\w*|bank\w*|banca|banking|santander|bci|bbva|scotiabank|itau|bancolombia|davivienda|nequi|banorte|banamex|galicia|brubank|uala|naranja|""" +
            """caixa\w*|sabadell|openbank|bankinter|ing|hsbc|barclays|monzo|starling|revolut|n26|wise|nubank|nu|chase|wells fargo|capital one|citi\w*|""" +
            """american express|amex|paypal|venmo|cash app|zelle|mercado ?pago|mach|tenpo|cuentarut|fintual|""" +
            """binance|coinbase|metamask|kraken|trust wallet|buda|wallet|billetera|robinhood)\b""",
    )
    private val passwords = Regex("""1password|bitwarden|lastpass|dashlane|keepass|enpass|nordpass|proton ?pass|roboform|authenticator|autenticador|authy|\baegis\b|samsung pass|password|contrasena""")

    fun byDefault(app: String): Boolean = fold(app).let { money.containsMatchIn(it) || passwords.containsMatchIn(it) }

    fun isBlocked(app: String?, settings: AppSettings): Boolean =
        app != null && (app in settings.aiBlocked || (app !in settings.aiAllowed && byDefault(app)))

    fun set(settings: AppSettings, app: String, blocked: Boolean): AppSettings = settings.copy(
        aiBlocked = if (blocked && !byDefault(app)) settings.aiBlocked + app else settings.aiBlocked - app,
        aiAllowed = if (!blocked && byDefault(app)) settings.aiAllowed + app else settings.aiAllowed - app,
    )
}
