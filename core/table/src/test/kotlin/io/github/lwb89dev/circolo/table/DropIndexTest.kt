package io.github.lwb89dev.circolo.table

import org.junit.Assert.assertEquals
import org.junit.Test

class DropIndexTest {

    // Due righe da 7 e 6 carte, passo 50 px, righe distanti 90 px.
    private val rows = listOf(7, 6)

    private fun drop(row: Int, column: Int, dx: Float, dy: Float = 0f) =
        dropIndex(rows, row, column, dx, dy, step = 50f, rowPitch = 90f)

    @Test
    fun `piccoli spostamenti lasciano la carta dov'è`() {
        assertEquals(3, drop(0, 3, 10f))
        assertEquals(9, drop(1, 2, -20f, 30f))
    }

    @Test
    fun `lungo la riga si avanza di un posto per passo, fino ai bordi`() {
        assertEquals(5, drop(0, 3, 100f))
        assertEquals(1, drop(0, 3, -100f))
        assertEquals(0, drop(0, 3, -900f))
        assertEquals(6, drop(0, 3, 900f))
    }

    @Test
    fun `trascinando in basso si passa alla riga sotto, tenendo la posizione orizzontale`() {
        // La carta centrale della prima riga finisce a metà della seconda.
        val index = drop(0, 3, 0f, 90f)
        assertEquals(true, index in 9..10)
        assertEquals(0, drop(1, 0, -50f, -90f))
        assertEquals(12, drop(0, 6, 400f, 500f))
    }
}
