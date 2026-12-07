package io.github.lwb89dev.circolo.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Presentation preferences that components read everywhere. */
data class Presentation(
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = false,
    /** Multiplier of animation duration (fast < 1 < relaxed). */
    val motionScale: Float = 1f,
    /** Overlay with value and suit on the cards, for those who find them hard to read. */
    val cardLabels: Boolean = false,
) {
    fun millis(base: Int): Int = if (reducedMotion) 0 else (base * motionScale).toInt()
}

val LocalPresentation = staticCompositionLocalOf { Presentation() }

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int, style: FontStyle = FontStyle.Normal) = Font(
    resId = res,
    weight = FontWeight(weight),
    style = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Titles: EB Garamond. Fonts bundled in the app, never downloaded. */
val TitleFont = FontFamily(
    variable(R.font.eb_garamond, 500),
    variable(R.font.eb_garamond, 600),
    variable(R.font.eb_garamond, 700),
    variable(R.font.eb_garamond_italic, 500, FontStyle.Italic),
)

/** Text, numbers and controls: Source Sans 3. */
val TextFont = FontFamily(
    variable(R.font.source_sans, 400),
    variable(R.font.source_sans, 600),
    variable(R.font.source_sans, 700),
)

private fun title(size: Int, line: Int, weight: Int = 600) = TextStyle(
    fontFamily = TitleFont, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight),
)

private fun body(size: Int, line: Int, weight: Int = 400) = TextStyle(
    fontFamily = TextFont, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight),
)

private val CircoloTypography = Typography(
    displayLarge = title(48, 52),
    displayMedium = title(40, 44),
    displaySmall = title(34, 38),
    headlineLarge = title(30, 36),
    headlineMedium = title(26, 32),
    headlineSmall = title(23, 28),
    titleLarge = title(22, 28),
    titleMedium = body(18, 24, 600),
    titleSmall = body(16, 22, 600),
    bodyLarge = body(18, 26),
    bodyMedium = body(16, 23),
    bodySmall = body(14, 19),
    labelLarge = body(17, 22, 700),
    labelMedium = body(14, 18, 600),
    labelSmall = body(12, 16, 600),
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Palette.Felt,
    onPrimary = Palette.PaperLight,
    primaryContainer = Color(0xFFD6E2D8),
    onPrimaryContainer = Palette.DeepGreen,
    secondary = Palette.Bordeaux,
    onSecondary = Palette.PaperLight,
    secondaryContainer = Color(0xFFF0DCD3),
    onSecondaryContainer = Color(0xFF4A1F19),
    tertiary = Palette.Walnut,
    onTertiary = Palette.PaperLight,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Paper,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperLight,
    onSurfaceVariant = Palette.Faded,
    surfaceContainerLowest = Palette.PaperLight,
    surfaceContainerLow = Palette.PaperLight,
    surfaceContainer = Palette.PaperLight,
    surfaceContainerHigh = Color(0xFFF0E6D1),
    surfaceContainerHighest = Palette.Ivory,
    outline = Color(0xFF857762),
    outlineVariant = Palette.Line,
    error = Color(0xFF8C1D18),
    onError = Palette.PaperLight,
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Palette.BrassLight,
    onPrimary = Palette.Ink,
    primaryContainer = Palette.Felt,
    onPrimaryContainer = Palette.Ivory,
    secondary = Palette.BordeauxLight,
    onSecondary = Color(0xFF3B140F),
    secondaryContainer = Palette.Bordeaux,
    onSecondaryContainer = Palette.Paper,
    tertiary = Palette.Ivory,
    onTertiary = Palette.Walnut,
    background = Color(0xFF17251E),
    onBackground = Palette.Ivory,
    surface = Color(0xFF17251E),
    onSurface = Palette.Ivory,
    surfaceVariant = Palette.DeepGreen,
    onSurfaceVariant = Color(0xFFC9BDA2),
    surfaceContainerLowest = Color(0xFF111C17),
    surfaceContainerLow = Palette.DeepGreen,
    surfaceContainer = Color(0xFF22382D),
    surfaceContainerHigh = Color(0xFF284032),
    surfaceContainerHighest = Palette.Felt,
    outline = Color(0xFF9C8F74),
    outlineVariant = Color(0xFF45564A),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

private fun ColorScheme.contrasted(dark: Boolean): ColorScheme {
    val ink = if (dark) Color.White else Color.Black
    val paper = if (dark) Color.Black else Color.White
    return copy(
        background = paper, onBackground = ink, surface = paper, onSurface = ink,
        onSurfaceVariant = ink, outline = ink, outlineVariant = ink,
        surfaceVariant = paper, surfaceContainerLow = paper, surfaceContainer = paper,
    )
}

private val CircoloShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

private fun TextStyle.scaled(factor: Float): TextStyle =
    if (factor == 1f) this else copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)

internal fun Typography.scaled(factor: Float): Typography = if (factor == 1f) {
    this
} else {
    Typography(
        displayLarge = displayLarge.scaled(factor),
        displayMedium = displayMedium.scaled(factor),
        displaySmall = displaySmall.scaled(factor),
        headlineLarge = headlineLarge.scaled(factor),
        headlineMedium = headlineMedium.scaled(factor),
        headlineSmall = headlineSmall.scaled(factor),
        titleLarge = titleLarge.scaled(factor),
        titleMedium = titleMedium.scaled(factor),
        titleSmall = titleSmall.scaled(factor),
        bodyLarge = bodyLarge.scaled(factor),
        bodyMedium = bodyMedium.scaled(factor),
        bodySmall = bodySmall.scaled(factor),
        labelLarge = labelLarge.scaled(factor),
        labelMedium = labelMedium.scaled(factor),
        labelSmall = labelSmall.scaled(factor),
    )
}

@Composable
fun CircoloTheme(
    presentation: Presentation = Presentation(),
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val base = if (dark) DarkScheme else LightScheme
    val scheme = if (presentation.highContrast) base.contrasted(dark) else base
    val typography = CircoloTypography.scaled(adaptiveTextScale(LocalConfiguration.current.smallestScreenWidthDp))
    CompositionLocalProvider(LocalPresentation provides presentation) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = CircoloShapes, content = content)
    }
}
