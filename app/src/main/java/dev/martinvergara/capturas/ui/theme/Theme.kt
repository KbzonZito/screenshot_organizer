package dev.martinvergara.capturas.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.settings.AppSettings
import dev.martinvergara.capturas.settings.ThemeMode

@Composable
fun AppSettings.isDark(): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun CapturasTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = settings.isDark()
    val wallpaper = Color(LocalResources.current.getColor(android.R.color.system_accent1_200, null))
    val target = remember(settings.style, dark, wallpaper) { boxScheme(settings.style, dark, wallpaper) }
    MaterialTheme(colorScheme = animateColorScheme(target), typography = BoxTypography, shapes = BoxShapes, content = content)
}

private val Familjen = FontFamily(listOf(400, 500, 600, 700).map { weight ->
    Font(R.font.familjen_grotesk, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
})

private val BoxTypography = Typography().run {
    fun TextStyle.own(weight: Int? = null) = copy(fontFamily = Familjen, letterSpacing = 0.sp, fontWeight = weight?.let(::FontWeight) ?: fontWeight)
    Typography(
        displayLarge = displayLarge.own(600), displayMedium = displayMedium.own(600), displaySmall = displaySmall.own(600),
        headlineLarge = headlineLarge.own(600),
        // Title of every screen
        headlineMedium = headlineMedium.own(600).copy(fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.own(600),
        titleLarge = titleLarge.own(600), titleMedium = titleMedium.own(600).copy(fontSize = 18.sp), titleSmall = titleSmall.own(600).copy(fontSize = 16.sp),
        bodyLarge = bodyLarge.own(), bodyMedium = bodyMedium.own(), bodySmall = bodySmall.own(),
        labelLarge = labelLarge.own(600), labelMedium = labelMedium.own(500), labelSmall = labelSmall.own(500),
    )
}

/** Nearly straight corners, like the paper that goes in the box. */
private val BoxShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp), small = RoundedCornerShape(4.dp), medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp), extraLarge = RoundedCornerShape(8.dp),
)

/** Fades between color schemes when the theme or the box changes instead of snapping. */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    @Composable
    fun Color.animated(): Color = animateColorAsState(this, tween(450), label = "scheme").value
    return target.copy(
        primary = target.primary.animated(),
        onPrimary = target.onPrimary.animated(),
        primaryContainer = target.primaryContainer.animated(),
        onPrimaryContainer = target.onPrimaryContainer.animated(),
        inversePrimary = target.inversePrimary.animated(),
        secondary = target.secondary.animated(),
        onSecondary = target.onSecondary.animated(),
        secondaryContainer = target.secondaryContainer.animated(),
        onSecondaryContainer = target.onSecondaryContainer.animated(),
        tertiary = target.tertiary.animated(),
        onTertiary = target.onTertiary.animated(),
        tertiaryContainer = target.tertiaryContainer.animated(),
        onTertiaryContainer = target.onTertiaryContainer.animated(),
        background = target.background.animated(),
        onBackground = target.onBackground.animated(),
        surface = target.surface.animated(),
        onSurface = target.onSurface.animated(),
        surfaceVariant = target.surfaceVariant.animated(),
        onSurfaceVariant = target.onSurfaceVariant.animated(),
        surfaceTint = target.surfaceTint.animated(),
        inverseSurface = target.inverseSurface.animated(),
        inverseOnSurface = target.inverseOnSurface.animated(),
        outline = target.outline.animated(),
        outlineVariant = target.outlineVariant.animated(),
        surfaceBright = target.surfaceBright.animated(),
        surfaceDim = target.surfaceDim.animated(),
        surfaceContainer = target.surfaceContainer.animated(),
        surfaceContainerHigh = target.surfaceContainerHigh.animated(),
        surfaceContainerHighest = target.surfaceContainerHighest.animated(),
        surfaceContainerLow = target.surfaceContainerLow.animated(),
        surfaceContainerLowest = target.surfaceContainerLowest.animated(),
    )
}
