package io.github.lwb89dev.circolo.design

import androidx.compose.ui.graphics.Color

/**
 * Colori del circolo. La base è la palette di direzione artistica; le varianti
 * `…Scuro` / `…Chiaro` servono dove il contrasto della tinta originale non basta
 * (i rapporti sono verificati in `PaletteContrastTest`).
 */
object Palette {
    val Felt = Color(0xFF294637)
    val DeepGreen = Color(0xFF1D3027)
    val Walnut = Color(0xFF53392B)
    val Ivory = Color(0xFFEDE1C5)
    val Brass = Color(0xFFB39153)
    val Bordeaux = Color(0xFF813B32)
    val Ink = Color(0xFF25231F)

    /** Carta chiara per gli sfondi dei menu (come il sito del progetto). */
    val Paper = Color(0xFFF5EDDB)
    val PaperLight = Color(0xFFFAF4E7)

    /** Testo secondario sulla carta. */
    val Faded = Color(0xFF655A4A)
    val Line = Color(0xFFD1C3A9)

    /** Ottone schiarito, per testo e icone sul verde. */
    val BrassLight = Color(0xFFDFBF82)

    /** Bordeaux schiarito, per accenti sugli sfondi scuri. */
    val BordeauxLight = Color(0xFFE0998C)
}
