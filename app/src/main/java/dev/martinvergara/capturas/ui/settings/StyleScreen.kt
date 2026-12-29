package dev.martinvergara.capturas.ui.settings

import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.BoxColor
import dev.martinvergara.capturas.settings.BoxStyle
import dev.martinvergara.capturas.settings.Hand
import dev.martinvergara.capturas.settings.LocalAppSettings
import dev.martinvergara.capturas.settings.ThemeMode
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.SettingsRoute
import dev.martinvergara.capturas.ui.about.Web
import dev.martinvergara.capturas.ui.about.openWeb
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.SolidButton
import dev.martinvergara.capturas.ui.components.TabPage
import dev.martinvergara.capturas.ui.components.rememberTick
import dev.martinvergara.capturas.ui.theme.boxScheme
import dev.martinvergara.capturas.ui.theme.isDark
import java.util.concurrent.TimeUnit

/** How the box looks, live. Settings that are not about looks are one tap away, at the end. */
@Composable
fun StyleScreen(navigator: Navigator, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val settings = LocalAppSettings.current
    val style = settings.style
    val dark = settings.isDark()
    val tick = rememberTick()
    val update: ((AppSettings) -> AppSettings) -> Unit = { tick(); onUpdate(it) }
    val restyle: ((BoxStyle) -> BoxStyle) -> Unit = { change -> update { it.copy(style = change(it.style)) } }

    TabPage(stringResource(R.string.tab_style)) {
        SupportCard(settings, onUpdate)
        Section(stringResource(R.string.style_sets)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (BoxStyle.PRESETS + listOfNotNull(settings.myStyle)).forEachIndexed { i, option ->
                    val name = if (i == BoxStyle.PRESETS.size) stringResource(R.string.style_mine) else stringResource(R.string.style_set, i + 1)
                    MiniBox(option, dark, selected = option == style, name = name, modifier = Modifier.weight(1f)) { restyle { option } }
                }
            }
            if (style != settings.myStyle && style !in BoxStyle.PRESETS) {
                LineButton(stringResource(R.string.style_save), { update { it.copy(myStyle = it.style) } }, Modifier.fillMaxWidth())
            }
        }
        Section(stringResource(R.string.style_box)) {
            BoxColors(style.box, dark) { color -> restyle { it.copy(box = color) } }
        }
        Section(stringResource(R.string.style_interior)) {
            Choice(
                options = ThemeMode.entries,
                selected = settings.themeMode,
                label = {
                    when (it) {
                        ThemeMode.System -> R.string.theme_system
                        ThemeMode.Light -> R.string.theme_light
                        ThemeMode.Dark -> R.string.theme_dark
                    }.let { id -> stringResource(id) }
                },
                onSelect = { mode -> update { s -> s.copy(themeMode = mode) } },
            )
            if (settings.themeMode != ThemeMode.Dark) {
                Label(stringResource(R.string.style_when_light))
                Choice(listOf(false, true), style.softLight, { stringResource(if (it) R.string.interior_gray else R.string.interior_white) }) { v -> restyle { it.copy(softLight = v) } }
            }
            if (settings.themeMode != ThemeMode.Light) {
                Label(stringResource(R.string.style_when_dark))
                Choice(listOf(false, true), style.pureBlack, { stringResource(if (it) R.string.interior_black else R.string.interior_dark) }) { v -> restyle { it.copy(pureBlack = v) } }
            }
        }
        Section(stringResource(R.string.settings_screenshots)) {
            Choice(listOf(false, true), style.joined, { stringResource(if (it) R.string.style_joined else R.string.style_apart) }) { v -> restyle { it.copy(joined = v) } }
            Choice(listOf(false, true), style.compact, { stringResource(if (it) R.string.style_compact else R.string.style_roomy) }) { v -> restyle { it.copy(compact = v) } }
            Label(stringResource(R.string.settings_columns, style.columns))
            Choice((2..6).toList(), style.columns, { it.toString() }) { n -> restyle { it.copy(columns = n) } }
            Text(stringResource(R.string.settings_columns_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section(stringResource(R.string.settings_hand)) {
            Text(stringResource(R.string.settings_hand_summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Choice(
                // Left on the left, as the hands are
                options = Hand.entries.reversed(),
                selected = settings.hand,
                label = { stringResource(if (it == Hand.Right) R.string.hand_right else R.string.hand_left) },
                onSelect = { hand -> update { s -> s.copy(hand = hand) } },
            )
            SwitchRow(
                title = stringResource(R.string.settings_haptics),
                summary = stringResource(R.string.settings_haptics_summary),
                checked = settings.haptics,
                // No tick here: turning vibration off should not vibrate
                onChange = { on -> onUpdate { s -> s.copy(haptics = on) } },
            )
        }
        Section(stringResource(R.string.settings_language)) { LanguageChoice(tick) }
        Section(stringResource(R.string.settings)) {
            ActionRow(Icons.Outlined.Settings, stringResource(R.string.settings_all), stringResource(R.string.settings_all_summary)) { navigator.open(SettingsRoute) }
        }
    }
}

/** A tiny Home with that style: interior, screenshots and the box. */
@Composable
private fun MiniBox(option: BoxStyle, dark: Boolean, selected: Boolean, name: String, modifier: Modifier, onClick: () -> Unit) {
    val scheme = boxScheme(option, dark, wallpaper())
    val line = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
    Column(
        modifier
            .aspectRatio(0.62f)
            .border(if (selected) 3.dp else 1.dp, line, MaterialTheme.shapes.small)
            .clip(MaterialTheme.shapes.small)
            .background(scheme.surface)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        val gap = if (option.joined) 0.5.dp else 3.dp
        Column(Modifier.weight(1f).padding(if (option.joined) 0.dp else 7.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(if (option.compact) 3 else 2) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(option.columns) { Box(Modifier.weight(1f).fillMaxHeight().background(scheme.outlineVariant)) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).background(scheme.primaryContainer))
    }
}

@Composable
private fun BoxColors(selected: BoxColor, dark: Boolean, onSelect: (BoxColor) -> Unit) {
    val wallpaper = wallpaper()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxColor.entries.forEach { option ->
            val scheme = boxScheme(BoxStyle(option), dark, wallpaper)
            val name = stringResource(option.label())
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(scheme.primaryContainer)
                    .border(if (option == selected) 3.dp else 1.dp, if (option == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .selectable(option == selected, role = Role.RadioButton) { onSelect(option) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (option == selected) Icon(Icons.Outlined.Check, null, tint = scheme.onPrimaryContainer)
            }
        }
    }
    Text(stringResource(selected.label()), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun wallpaper() = Color(LocalResources.current.getColor(android.R.color.system_accent1_200, null))

private fun BoxColor.label() = when (this) {
    BoxColor.Mustard -> R.string.box_mustard
    BoxColor.Tomato -> R.string.box_tomato
    BoxColor.Blue -> R.string.box_blue
    BoxColor.Green -> R.string.box_green
    BoxColor.Pink -> R.string.box_pink
    BoxColor.Black -> R.string.box_black
    BoxColor.System -> R.string.box_system
}

/** Asked once, after a month of use, and never again whatever the answer. */
@Composable
private fun SupportCard(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val old = settings.firstUsedAt > 0 && System.currentTimeMillis() - settings.firstUsedAt > TimeUnit.DAYS.toMillis(30)
    if (settings.supportAsked || !old) return
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.small).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.support_ask), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.support_body), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onUpdate { it.copy(supportAsked = true) } }) { Text(stringResource(R.string.support_no)) }
            SolidButton(stringResource(R.string.support), { openWeb(context, Web.KOFI); onUpdate { it.copy(supportAsked = true) } })
        }
    }
}

private enum class Language(val tag: String) { System(""), English("en"), Spanish("es") }

@Composable
private fun LanguageChoice(tick: () -> Unit) {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
    val selected = Language.entries.firstOrNull { it.tag == current && it != Language.System } ?: Language.System
    Choice(
        options = Language.entries,
        selected = selected,
        // Language names are shown in their own language
        label = {
            when (it) {
                Language.System -> stringResource(R.string.language_system)
                Language.English -> "English"
                Language.Spanish -> "Español"
            }
        },
        onSelect = {
            tick()
            AppCompatDelegate.setApplicationLocales(
                if (it == Language.System) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(it.tag),
            )
        },
    )
}
