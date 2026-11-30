package io.github.lwb89dev.circolo.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rapporto di contrasto WCAG. */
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
    fun `i testi sulle superfici dei menu sono leggibili`() {
        listOf(Palette.Paper, Palette.PaperLight, Palette.Ivory).forEach { background ->
            assertReadable(Palette.Ink, background, "inchiostro su carta")
            assertReadable(Palette.Bordeaux, background, "bordeaux su carta")
            assertReadable(Palette.Felt, background, "verde su carta")
        }
        assertReadable(Palette.Faded, Palette.Paper, "testo secondario")
        assertReadable(Palette.PaperLight, Palette.Felt, "testo sui pulsanti")
    }

    @Test
    fun `i testi sul verde sono leggibili`() {
        listOf(Palette.Felt, Palette.DeepGreen).forEach { background ->
            assertReadable(Palette.Ivory, background, "avorio sul verde")
            assertReadable(Palette.BrassLight, background, "ottone chiaro sul verde")
        }
        assertReadable(Palette.BordeauxLight, Palette.DeepGreen, "bordeaux chiaro sul verde scuro")
    }

    @Test
    fun `ogni ambientazione ha testo e accento leggibili`() {
        TableTheme.entries.forEach { theme ->
            assertReadable(theme.onTable, theme.base, "testo su ${theme.key}")
            // L'accento segna turno e selezione (elementi grafici: minimo 3).
            assertReadable(theme.accent, theme.base, "accento su ${theme.key}", minimum = 3f)
        }
    }
}
