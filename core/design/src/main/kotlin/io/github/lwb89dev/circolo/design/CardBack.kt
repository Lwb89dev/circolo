package io.github.lwb89dev.circolo.design

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.max

/** Which back the cards that are face down are drawn with. */
enum class CardBackStyle {
    /** The deck's own scanned back, as on its record; where there is none, the regional one. */
    DECK,

    /**
     * At the table: the Italian decks (and the other regional ones) wear the regional back, a lattice of diamonds on
     * blue, whatever was scanned; a French deck keeps its own.
     */
    TABLE,

    /** The classic poker back, whatever the deck: red, a white margin and a lattice of diamonds. */
    POKER,
}

/** The back in use; every table is [CardBackStyle.TABLE] unless it asks for another, as poker does. */
val LocalCardBackStyle = compositionLocalOf { CardBackStyle.DECK }

private val POKER_RED = Color(0xFFB92A31)
private val REGIONAL_BLUE = Color(0xFF244870)
private val REGIONAL_INK = Color(0xFFEADFC2)

/**
 * A card back drawn with lines, so that it is sharp at any size and weighs nothing: a paper margin, a field with a
 * lattice of diamonds and a lozenge in the middle. [poker]: red and white, like the casino decks; otherwise the blue
 * and cream of the regional decks.
 */
@androidx.compose.runtime.Composable
internal fun PatternedBack(poker: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawBack(poker) }
}

private fun DrawScope.drawBack(poker: Boolean) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val paper = Palette.PaperLight
    val field = if (poker) POKER_RED else REGIONAL_BLUE
    val ink = if (poker) Color.White else REGIONAL_INK

    drawRect(paper)
    val margin = width * if (poker) 0.075f else 0.06f
    val left = margin
    val top = margin
    val right = width - margin
    val bottom = height - margin
    val inner = Size(right - left, bottom - top)
    drawRoundRect(field, Offset(left, top), inner, CornerRadius(margin * 0.55f))

    val stroke = max(1f, width * 0.008f)
    val step = inner.width / if (poker) 8f else 7f
    // Diamonds as tall as the card is: the lines run along its diagonal.
    val rise = step * (inner.height / inner.width) * if (poker) 0.9f else 1f
    val slope = step / rise
    val lattice = ink.copy(alpha = if (poker) 0.8f else 0.5f)
    clipRect(left, top, right, bottom) {
        var x = left - inner.height * slope
        while (x < right + inner.height * slope) {
            drawLine(lattice, Offset(x, top), Offset(x + inner.height * slope, bottom), stroke)
            drawLine(lattice, Offset(x + inner.height * slope, top), Offset(x, bottom), stroke)
            x += step
        }
        // A small mark in the middle of every diamond.
        val mark = width * if (poker) 0.016f else 0.011f
        var row = 0
        var y = top
        while (y <= bottom + rise) {
            val shift = if (row % 2 == 0) 0f else step / 2
            var cx = left + step / 2 + shift - step
            while (cx <= right + step) {
                if (poker) {
                    drawPath(diamond(Offset(cx, y + rise / 2), mark, mark * 1.5f), ink.copy(alpha = 0.9f))
                } else {
                    drawCircle(ink.copy(alpha = 0.75f), mark, Offset(cx, y + rise / 2))
                }
                cx += step
            }
            y += rise / 2
            row++
        }
    }

    // A thin frame inside the field, and the lozenge in the middle.
    val gap = margin * 0.38f
    drawRoundRect(
        paper.copy(alpha = if (poker) 0.9f else 0.7f),
        Offset(left + gap, top + gap),
        Size(inner.width - gap * 2, inner.height - gap * 2),
        CornerRadius(margin * 0.3f),
        Stroke(stroke),
    )
    val centre = Offset(width / 2, height / 2)
    val halfWide = width * if (poker) 0.2f else 0.17f
    val halfTall = halfWide * 1.55f
    drawPath(diamond(centre, halfWide, halfTall), field)
    drawPath(diamond(centre, halfWide, halfTall), paper, style = Stroke(stroke * 1.6f))
    drawPath(diamond(centre, halfWide * 0.62f, halfTall * 0.62f), ink.copy(alpha = 0.9f), style = Stroke(stroke))
    drawPath(diamond(centre, halfWide * 0.24f, halfTall * 0.24f), paper)
}

private fun diamond(centre: Offset, halfWide: Float, halfTall: Float) = Path().apply {
    moveTo(centre.x, centre.y - halfTall)
    lineTo(centre.x + halfWide, centre.y)
    lineTo(centre.x, centre.y + halfTall)
    lineTo(centre.x - halfWide, centre.y)
    close()
}
