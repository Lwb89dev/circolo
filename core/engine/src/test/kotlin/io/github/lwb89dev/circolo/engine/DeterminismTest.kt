package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.DeckCompositions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DeterminismTest {

    @Test
    fun `SplitMix64 produce i valori di riferimento`() {
        // Prime uscite della sequenza di riferimento con seme 0.
        val random = SplitMix64(0)
        assertEquals(0xE220A8397B1DCDAFuL.toLong(), random.nextLong())
        assertEquals(0x6E789E6AA1B965F4uL.toLong(), random.nextLong())
        assertEquals(0x06C45D188009454FuL.toLong(), random.nextLong())
    }

    @Test
    fun `stesso seme stesso mazzo, smazzate diverse mazzi diversi`() {
        val deck = DeckCompositions.LATIN_40.instantiate()
        val first = SeededDeckAuthority(1234).order(0, deck)
        assertEquals(first, SeededDeckAuthority(1234).order(0, deck))
        assertNotEquals(first, SeededDeckAuthority(1234).order(1, deck))
        assertNotEquals(first, SeededDeckAuthority(1235).order(0, deck))
        assertEquals(deck.map { it.id }.toSet(), first.toSet())
    }

    @Test
    fun `la mescolata non privilegia nessuna posizione`() {
        // 40 000 mescolate: ogni carta deve finire in cima circa 1000 volte.
        val deck = DeckCompositions.LATIN_40.instantiate()
        val counts = IntArray(deck.size)
        for (seed in 0 until 40_000L) counts[SeededDeckAuthority(seed).order(0, deck).first().value]++
        counts.forEach { assert(it in 850..1150) { "distribuzione sbilanciata: ${counts.toList()}" } }
    }
}
