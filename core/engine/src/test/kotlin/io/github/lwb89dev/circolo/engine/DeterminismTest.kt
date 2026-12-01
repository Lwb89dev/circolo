package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.DeckCompositions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DeterminismTest {

    @Test
    fun `SplitMix64 produces the reference values`() {
        // First outputs of the reference sequence with seed 0.
        val random = SplitMix64(0)
        assertEquals(0xE220A8397B1DCDAFuL.toLong(), random.nextLong())
        assertEquals(0x6E789E6AA1B965F4uL.toLong(), random.nextLong())
        assertEquals(0x06C45D188009454FuL.toLong(), random.nextLong())
    }

    @Test
    fun `same seed same deck, different deals different decks`() {
        val deck = DeckCompositions.LATIN_40.instantiate()
        val first = SeededDeckAuthority(1234).order(0, deck)
        assertEquals(first, SeededDeckAuthority(1234).order(0, deck))
        assertNotEquals(first, SeededDeckAuthority(1234).order(1, deck))
        assertNotEquals(first, SeededDeckAuthority(1235).order(0, deck))
        assertEquals(deck.map { it.id }.toSet(), first.toSet())
    }

    @Test
    fun `the shuffle favours no position`() {
        // 40,000 shuffles: each card must end up on top about 1,000 times.
        val deck = DeckCompositions.LATIN_40.instantiate()
        val counts = IntArray(deck.size)
        for (seed in 0 until 40_000L) counts[SeededDeckAuthority(seed).order(0, deck).first().value]++
        counts.forEach { assert(it in 850..1150) { "unbalanced distribution: ${counts.toList()}" } }
    }
}
