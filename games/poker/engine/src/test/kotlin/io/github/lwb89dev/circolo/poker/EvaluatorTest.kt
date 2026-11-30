package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.engine.SplitMix64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tutte le combinazioni di cinque carte tra [codes]. */
private inline fun hands(codes: IntArray, visit: (IntArray) -> Unit) {
    val hand = IntArray(5)
    val n = codes.size
    for (a in 0 until n) for (b in a + 1 until n) for (c in b + 1 until n) for (d in c + 1 until n) for (e in d + 1 until n) {
        hand[0] = codes[a]
        hand[1] = codes[b]
        hand[2] = codes[c]
        hand[3] = codes[d]
        hand[4] = codes[e]
        visit(hand)
    }
}

private fun deck(lowest: Int) = (lowest..14).flatMap { value -> (0..3).map { value * 4 + it } }.toIntArray()

/** «As Kh Td» come codici: picche s, cuori h, quadri d, fiori c. */
private fun cards(text: String): IntArray = text.split(' ').map { card ->
    val value = "23456789TJQKA".indexOf(card[0]) + 2
    val suit = "scdh".indexOf(card[1])
    value * 4 + suit
}.toIntArray()

class EvaluatorTest {

    @Test
    fun `tutte le mani francesi hanno le frequenze note`() {
        val counts = IntArray(HandCategory.entries.size)
        hands(deck(2)) { counts[TexasEvaluator.category(TexasEvaluator.evaluate(it)).ordinal]++ }
        assertEquals(
            listOf(1_302_540, 1_098_240, 123_552, 54_912, 10_200, 5_108, 3_744, 624, 40),
            counts.toList(),
        )
    }

    @Test
    fun `tutte le mani del mazzo da trentadue hanno le frequenze calcolate`() {
        val evaluator = ItalianEvaluator(7)
        val counts = IntArray(HandCategory.entries.size)
        hands(deck(7)) { counts[evaluator.evaluate(it).category.ordinal]++ }
        // Colore (204) più raro del full (1344): per questo vale di più.
        assertEquals(listOf(52_020, 107_520, 24_192, 10_752, 5_100, 204, 1_344, 224, 20), counts.toList())
    }

    @Test
    fun `con sette carte vale la migliore delle ventuno combinazioni`() {
        val all = deck(2)
        val random = SplitMix64(11)
        repeat(20_000) {
            val seven = random.shuffled(all.toList()).take(7).toIntArray()
            var best = 0
            hands(seven) { best = maxOf(best, TexasEvaluator.evaluate(it)) }
            assertEquals(seven.joinToString(), best, TexasEvaluator.evaluate(seven))
        }
    }

    @Test
    fun `confronti del Texas`() {
        fun strength(text: String) = TexasEvaluator.evaluate(cards(text))
        assertTrue(strength("As 2d 3h 4c 5s") < strength("2s 3d 4h 5c 6s"))
        assertTrue(strength("Ks Kd Kh 2c 2s") > strength("As Qs 9s 5s 3s"))
        assertTrue(strength("As Ad 9h 9c Ks") > strength("As Ad 9h 9c Qs"))
        assertEquals(strength("As Kd Qh Jc 9s"), strength("Ah Kc Qs Jd 9h"))
        // Due full: conta il tris.
        assertTrue(strength("3s 3d 3h 2c 2s Ad Ah") > strength("3s 3d 2h 2c 2d Ks Kh"))
    }

    private fun italian(text: String, lowest: Int = 7) = ItalianEvaluator(lowest).evaluate(cards(text))

    @Test
    fun `colore sopra il full e scala minima con l'asso`() {
        val evaluator = ItalianEvaluator(7)
        val flush = italian("Ah Kh Th 9h 7h")
        val full = italian("As Ac Ad Kc Ks")
        assertEquals(listOf(1), evaluator.winners(mapOf(0 to full, 1 to flush)))
        val low = italian("Ah 7d 8s 9c Th")
        assertEquals(HandCategory.STRAIGHT, low.category)
        assertEquals(listOf(1), evaluator.winners(mapOf(0 to low, 1 to italian("7h 8d 9s Tc Jh"))))
    }

    @Test
    fun `i semi decidono tra punti uguali, cuori in testa`() {
        val evaluator = ItalianEvaluator(7)
        val hearts = italian("Ah Ac Kd Qs 9d")
        val spades = italian("As Ad Kc Qc 9c")
        assertEquals(listOf(1), evaluator.winners(mapOf(0 to spades, 1 to hearts)))
        assertEquals(listOf(0), evaluator.winners(mapOf(0 to italian("Ah Kh Th 9h 7h"), 1 to italian("As Ks Ts 9s 7s"))))
    }

    @Test
    fun `la minima batte la massima, la massima la media, la media la minima`() {
        val evaluator = ItalianEvaluator(7)
        val minimum = italian("Ah 7h 8h 9h Th")
        val medium = italian("8s 9s Ts Js Qs")
        val maximum = italian("Td Jd Qd Kd Ad")
        assertEquals(StraightFlushClass.MINIMUM, minimum.straightFlush)
        assertEquals(StraightFlushClass.MAXIMUM, maximum.straightFlush)
        assertEquals(listOf(0), evaluator.winners(mapOf(0 to minimum, 1 to maximum)))
        assertEquals(listOf(0), evaluator.winners(mapOf(0 to maximum, 1 to medium)))
        assertEquals(listOf(0), evaluator.winners(mapOf(0 to medium, 1 to minimum)))
        assertEquals(setOf(0, 1, 2), evaluator.winners(mapOf(0 to minimum, 1 to medium, 2 to maximum)).toSet())
    }
}
