package io.github.lwb89dev.circolo.table

import org.junit.Assert.assertEquals
import org.junit.Test

class DropIndexTest {

    // Two rows of 7 and 6 cards, step 50 px, rows 90 px apart.
    private val rows = listOf(7, 6)

    private fun drop(row: Int, column: Int, dx: Float, dy: Float = 0f) =
        dropIndex(rows, row, column, dx, dy, step = 50f, rowPitch = 90f)

    @Test
    fun `small movements leave the card where it is`() {
        assertEquals(3, drop(0, 3, 10f))
        assertEquals(9, drop(1, 2, -20f, 30f))
    }

    @Test
    fun `along the row it moves one position per step, up to the edges`() {
        assertEquals(5, drop(0, 3, 100f))
        assertEquals(1, drop(0, 3, -100f))
        assertEquals(0, drop(0, 3, -900f))
        assertEquals(6, drop(0, 3, 900f))
    }

    @Test
    fun `dragging downwards moves to the row below, keeping the horizontal position`() {
        // The middle card of the first row ends up halfway along the second.
        val index = drop(0, 3, 0f, 90f)
        assertEquals(true, index in 9..10)
        assertEquals(0, drop(1, 0, -50f, -90f))
        assertEquals(12, drop(0, 6, 400f, 500f))
    }
}
