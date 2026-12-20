package io.github.lwb89dev.circolo.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardStyleTest {
    @Test
    fun `exactly seven distinct realistic board styles exist including endgrain walnut and maple`() {
        assertEquals(7, BoardStyle.entries.size)
        assertTrue(BoardStyle.ENDGRAIN_WALNUT_MAPLE in BoardStyle.entries)
        assertEquals(7, BoardStyle.entries.map { it.squareDrawable }.toSet().size)
        assertEquals(7, BoardStyle.entries.map { it.backgammonDrawable }.toSet().size)
        assertEquals(7, BoardStyle.entries.map { it.titleRes }.toSet().size)
    }
}
