package io.github.lwb89dev.circolo.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG contrast ratio. */
private fun contrast(a: Color, b: Color): Float {
    val high = maxOf(a.luminance(), b.luminance())
    val low = minOf(a.luminance(), b.luminance())
    return (high + 0.05f) / (low + 0.05f)
}

class PaletteContrastTest {

    private fun assertReadable(text: Color, background: Color, name: String, minimum: Float = 4.5f) {
        val ratio = contrast(text, background)
        assertTrue("$name: contrasto %.2f, minimo %.1f".format(ratio, minimum), ratio >= minimum)
    }

    @Test
    fun `text on menu surfaces is readable`() {
        listOf(Palette.Paper, Palette.PaperLight, Palette.Ivory).forEach { background ->
            assertReadable(Palette.Ink, background, "ink on paper")
            assertReadable(Palette.Bordeaux, background, "burgundy on paper")
            assertReadable(Palette.Felt, background, "green on paper")
        }
        assertReadable(Palette.Faded, Palette.Paper, "secondary text")
        assertReadable(Palette.PaperLight, Palette.Felt, "text on buttons")
    }

    @Test
    fun `text on green is readable`() {
        listOf(Palette.Felt, Palette.DeepGreen).forEach { background ->
            assertReadable(Palette.Ivory, background, "ivory on green")
            assertReadable(Palette.BrassLight, background, "light brass on green")
        }
        assertReadable(Palette.BordeauxLight, Palette.DeepGreen, "light burgundy on dark green")
    }

    @Test
    fun `every table setting has readable text and accent`() {
        TableTheme.entries.forEach { theme ->
            assertReadable(theme.onTable, theme.base, "text on ${theme.key}")
            // The accent marks turn and selection (graphical elements, minimum 3).
            assertReadable(theme.accent, theme.base, "accent on ${theme.key}", minimum = 3f)
        }
    }
}
