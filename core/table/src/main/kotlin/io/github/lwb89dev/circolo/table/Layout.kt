package io.github.lwb89dev.circolo.table

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.lwb89dev.circolo.design.CARD_RATIO
import kotlin.math.roundToInt

/** Larghezza di ogni carta e carte per riga. */
data class CardGrid(val width: Dp, val columns: Int)

/**
 * La disposizione con le carte più grandi in cui tutte le [count] carte stanno
 * nell'area. Le righe sono costruite a mano: un contenitore "a flusso" scarta in
 * silenzio ciò che non entra, e sul tavolo non deve mai sparire una carta.
 */
fun fitCards(count: Int, width: Dp, height: Dp, maxHeight: Dp, gap: Dp, ratio: Float = CARD_RATIO): CardGrid {
    val cards = count.coerceAtLeast(1)
    val cap = min(maxHeight * ratio, width / 2)
    var best = CardGrid(0.dp, cards)
    for (columns in 1..cards) {
        val rows = (cards + columns - 1) / columns
        val byWidth = (width - gap * (columns - 1)) / columns
        val byHeight = ((height - gap * (rows - 1)) / rows) * ratio
        // Un dp di margine assorbe gli arrotondamenti in pixel.
        val candidate = min(min(byWidth, byHeight), cap) - 1.dp
        // A parità di grandezza vince la riga più lunga (meno righe).
        if (candidate >= best.width) best = CardGrid(candidate, columns)
    }
    return best.copy(width = maxOf(best.width, 0.dp))
}

/**
 * Il posto in cui finisce una carta trascinata di ([dx], [dy]) dalla colonna
 * [column] della riga [row]. Le righe sono centrate e possono avere lunghezze
 * diverse.
 */
fun dropIndex(rowSizes: List<Int>, row: Int, column: Int, dx: Float, dy: Float, step: Float, rowPitch: Float): Int {
    val targetRow = (row + (dy / rowPitch).roundToInt()).coerceIn(0, rowSizes.lastIndex)
    val fromCentre = (column - (rowSizes[row] - 1) / 2f) * step + dx
    val targetColumn = (fromCentre / step + (rowSizes[targetRow] - 1) / 2f).roundToInt()
        .coerceIn(0, rowSizes[targetRow] - 1)
    return rowSizes.take(targetRow).sum() + targetColumn
}

/** Distanza tra l'inizio di una carta e della successiva in una mano sovrapposta. */
fun handStep(count: Int, cardWidth: Dp, available: Dp, gap: Dp): Dp {
    if (count <= 1) return cardWidth + gap
    return min(cardWidth + gap, (available - cardWidth) / (count - 1))
}
