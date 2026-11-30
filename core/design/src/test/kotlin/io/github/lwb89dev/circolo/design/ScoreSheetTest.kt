package io.github.lwb89dev.circolo.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScoreSheetTest {

    @Test
    fun `pochi punti si contano uno a uno, tanti a salti fino al totale`() {
        assertEquals(listOf(1, 2, 3), countingSteps(0, 3))
        assertEquals(listOf(9, 8), countingSteps(10, 8))
        assertEquals(emptyList<Int>(), countingSteps(7, 7))
        val many = countingSteps(0, 305)
        assertEquals(14, many.size)
        assertEquals(305, many.last())
        assertEquals(-145, countingSteps(0, -145).last())
    }

    @Test
    fun `si contano solo i numeri, con il loro segno`() {
        assertEquals(12, countable("12"))
        assertEquals(3, countable("+3"))
        assertEquals(-45, countable("-45"))
        assertNull(countable("—"))
        assertNull(countable("22 •"))
        assertNull(countable("5½"))
        assertEquals("+2", written(2, "+3"))
        assertEquals("-2", written(-2, "-3"))
        assertEquals("0", written(0, "+3"))
    }
}
