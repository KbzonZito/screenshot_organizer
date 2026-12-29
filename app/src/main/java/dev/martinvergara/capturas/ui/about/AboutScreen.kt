package dev.martinvergara.capturas.ui.about

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.martinvergara.capturas.BuildConfig
import dev.martinvergara.capturas.CrashLog
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.QuickActions
import dev.martinvergara.capturas.ui.LicensesRoute
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.settings.ActionRow
import dev.martinvergara.capturas.ui.settings.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pages opened in the browser: the app itself never goes online. */
object Web {
    const val REPO = "https://github.com/KbzonZito/screenshot_organizer"
    const val RELEASES = "$REPO/releases"
    const val NEW_ISSUE = "$REPO/issues/new"
    const val KOFI = "https://ko-fi.com/kbzonzito"
}

fun openWeb(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
fun AboutScreen(navigator: Navigator) {
    val context = LocalContext.current
    var news by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val privacy = Web.REPO + "/blob/main/" + stringResource(R.string.privacy_file)
    Column(Modifier.fillMaxSize()) {
        TabPage("Shoebox", Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), Modifier.fillMaxWidth())
            Text(stringResource(R.string.support_body), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Section(stringResource(R.string.about_project)) {
                ActionRow(Icons.Outlined.Code, stringResource(R.string.about_source), stringResource(R.string.settings_source)) { openWeb(context, Web.REPO) }
                ActionRow(Icons.Outlined.PrivacyTip, stringResource(R.string.about_privacy), stringResource(R.string.settings_privacy)) { openWeb(context, privacy) }
                ActionRow(Icons.Outlined.Gavel, stringResource(R.string.about_licenses), null) { navigator.open(LicensesRoute) }
            }
            Section(stringResource(R.string.settings_more)) {
                ActionRow(Icons.Outlined.NewReleases, stringResource(R.string.whats_new), null) { news = true }
                ActionRow(Icons.Outlined.SystemUpdate, stringResource(R.string.about_updates), stringResource(R.string.about_updates_summary)) { openWeb(context, Web.RELEASES) }
                ActionRow(Icons.Outlined.BugReport, stringResource(R.string.report), stringResource(R.string.report_summary)) { reporting = true }
                ActionRow(Icons.Outlined.Favorite, stringResource(R.string.support), stringResource(R.string.support_summary)) { openWeb(context, Web.KOFI) }
            }
        }
        BackBox(navigator::back)
    }
    if (news) WhatsNewSheet { news = false }
    if (reporting) ReportSheet { reporting = false }
}

/** What changed in this version, from the app itself. Shown once after updating. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.headlineMedium)
            stringArrayResource(R.array.whats_new).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            SolidButton(stringResource(R.string.got_it), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

/** Shows exactly what would be sent. Nothing leaves the phone unless the user takes it somewhere. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember { CrashLog.report(context) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.report), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.report_body), style = MaterialTheme.typography.bodyMedium)
            SelectionContainer { Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.heightIn(min = 40.dp)) }
            LineButton(stringResource(R.string.copy_all), { QuickActions.copy(context, text) }, Modifier.fillMaxWidth(), Icons.Outlined.ContentCopy)
            SolidButton(stringResource(R.string.report_open), {
                openWeb(context, Uri.parse(Web.NEW_ISSUE).buildUpon().appendQueryParameter("body", text).build().toString())
                CrashLog.clear(context)
                onDismiss()
            }, Modifier.fillMaxWidth())
        }
    }
}

/** What the app is built with, and the full text of the licenses. */
@Composable
fun LicensesScreen(navigator: Navigator) {
    val resources = LocalResources.current
    val texts by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            listOf(R.raw.license_ofl, R.raw.license_apache2).map { id -> resources.openRawResource(id).use { it.readBytes().decodeToString() } }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TabPage(stringResource(R.string.about_licenses), Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.licenses_body), style = MaterialTheme.typography.bodyLarge)
                Text("Android Jetpack, Jetpack Compose, Material Components, Material Symbols, Kotlin, kotlinx.coroutines, kotlinx.serialization, Coil, Okio — Apache License 2.0")
                Text("Familjen Grotesk — SIL Open Font License 1.1")
                Text("Google ML Kit (Text Recognition, Image Labeling, Barcode Scanning) — ML Kit Terms of Service, developers.google.com/ml-kit/terms")
                texts.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        BackBox(navigator::back)
    }
}
