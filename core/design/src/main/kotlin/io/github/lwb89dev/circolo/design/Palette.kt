package io.github.lwb89dev.circolo.design

import androidx.compose.ui.graphics.Color

/**
 * The club's colours. The base is the art direction palette; the `…Light` variants are used where the contrast of
 * the original hue is not enough (ratios are checked in `PaletteContrastTest`).
 */
object Palette {
    val Felt = Color(0xFF294637)
    val DeepGreen = Color(0xFF1D3027)
    val Walnut = Color(0xFF53392B)
    val Ivory = Color(0xFFEDE1C5)
    val Brass = Color(0xFFB39153)
    val Bordeaux = Color(0xFF813B32)
    val Ink = Color(0xFF25231F)

    /** Light paper for menu backgrounds (like the project website). */
    val Paper = Color(0xFFF5EDDB)
    val PaperLight = Color(0xFFFAF4E7)

    /** Secondary text on paper. */
    val Faded = Color(0xFF655A4A)
    val Line = Color(0xFFD1C3A9)

    /** Lightened brass, for text and icons on green. */
    val BrassLight = Color(0xFFDFBF82)

    /** Lightened burgundy, for accents on dark backgrounds. */
    val BordeauxLight = Color(0xFFE0998C)
}
