package io.github.lwb89dev.circolo.scopa.ui

import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.CARD_RATIO
import org.junit.Assert.assertTrue
import org.junit.Test

/** No card on the table must ever end up outside the area, whatever the screen. */
class CardGridTest {

    @Test
    fun `all cards fit in the area for every format`() {
        val gap = 8.dp
        val widths = listOf(180, 280, 360, 411, 600, 840, 1280)
        val heights = listOf(90, 140, 220, 317, 500, 720)
        for (count in 1..20) for (w in widths) for (h in heights) {
            val grid = fitCards(count, w.dp, h.dp, maxHeight = 220.dp, gap = gap)
            val rows = (count + grid.columns - 1) / grid.columns
            val usedWidth = grid.width * grid.columns + gap * (grid.columns - 1)
            val usedHeight = grid.width / CARD_RATIO * rows + gap * (rows - 1)
            val case = "$count cards in ${w}x$h: ${grid.columns} columns of ${grid.width}"
            assertTrue(case, grid.width.value > 0f)
            assertTrue(case, usedWidth <= w.dp)
            assertTrue(case, usedHeight <= h.dp)
        }
    }

    @Test
    fun `with plenty of room cards sit on one row`() {
        val grid = fitCards(4, 900.dp, 300.dp, maxHeight = 200.dp, gap = 8.dp)
        assertTrue(grid.columns >= 4)
    }
}
