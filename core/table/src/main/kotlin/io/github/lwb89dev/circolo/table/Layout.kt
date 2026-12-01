package io.github.lwb89dev.circolo.table

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.lwb89dev.circolo.design.CARD_RATIO
import kotlin.math.roundToInt

/** Width of each card and cards per row. */
data class CardGrid(val width: Dp, val columns: Int)

/**
 * The layout with the largest cards in which all [count] cards fit in the area. Rows are built by hand: a "flow"
 * container silently drops what does not fit, and a card must never disappear from the table.
 */
fun fitCards(count: Int, width: Dp, height: Dp, maxHeight: Dp, gap: Dp, ratio: Float = CARD_RATIO): CardGrid {
    val cards = count.coerceAtLeast(1)
    val cap = min(maxHeight * ratio, width / 2)
    var best = CardGrid(0.dp, cards)
    for (columns in 1..cards) {
        val rows = (cards + columns - 1) / columns
        val byWidth = (width - gap * (columns - 1)) / columns
        val byHeight = ((height - gap * (rows - 1)) / rows) * ratio
        // One dp of margin absorbs pixel rounding.
        val candidate = min(min(byWidth, byHeight), cap) - 1.dp
        // At equal size the longer row wins (fewer rows).
        if (candidate >= best.width) best = CardGrid(candidate, columns)
    }
    return best.copy(width = maxOf(best.width, 0.dp))
}

/**
 * The position where a card dragged by ([dx], [dy]) from column [column] of row [row] ends up. Rows are centred and
 * may have different lengths.
 */
fun dropIndex(rowSizes: List<Int>, row: Int, column: Int, dx: Float, dy: Float, step: Float, rowPitch: Float): Int {
    val targetRow = (row + (dy / rowPitch).roundToInt()).coerceIn(0, rowSizes.lastIndex)
    val fromCentre = (column - (rowSizes[row] - 1) / 2f) * step + dx
    val targetColumn = (fromCentre / step + (rowSizes[targetRow] - 1) / 2f).roundToInt()
        .coerceIn(0, rowSizes[targetRow] - 1)
    return rowSizes.take(targetRow).sum() + targetColumn
}

/** Distance between the start of one card and of the next in an overlapping hand. */
fun handStep(count: Int, cardWidth: Dp, available: Dp, gap: Dp): Dp {
    if (count <= 1) return cardWidth + gap
    return min(cardWidth + gap, (available - cardWidth) / (count - 1))
}
