package io.github.lwb89dev.circolo.poker.ai.blueprint

import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.suitOf
import io.github.lwb89dev.circolo.poker.valueOf

/**
 * The hand groups of the abstract game. The computation is deterministic: the same hand always ends up in the same
 * group, in training as in play.
 */
object Buckets {

    const val PREFLOP = 169
    const val FLOP = 45
    const val TURN = 45
    const val RIVER = 40

    const val DRAW_FIRST = 53
    const val DRAW_SECOND = 54

    /** How many groups in a round. */
    fun count(variant: PokerVariant, street: Int): Int = if (variant == PokerVariant.TEXAS) {
        intArrayOf(PREFLOP, FLOP, TURN, RIVER)[street]
    } else {
        // The draw is decided with the hand from before.
        if (street == 2) DRAW_SECOND else DRAW_FIRST
    }

    // ------------------------------------------------------------- Texas

    /** The 169 starting hands: pairs, suited, offsuit. */
    fun preflop(a: Int, b: Int): Int {
        val high = maxOf(valueOf(a), valueOf(b))
        val low = minOf(valueOf(a), valueOf(b))
        if (high == low) return high - 2
        val index = (high - 2) * (high - 3) / 2 + (low - 2)
        return 13 + index + if (suitOf(a) == suitOf(b)) 0 else 78
    }

    /** Reduced SplitMix64: the randomness depends only on the cards seen. */
    private class Fixed(var state: Long) {
        fun below(bound: Int): Int {
            state += -0x61c8864680b583ebL
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return (((z xor (z ushr 31)) ushr 1) % bound).toInt()
        }
    }

    private const val FLOP_SAMPLES = 160

    /**
     * Flop and turn: probability of winning against a random hand (15 bands) and how often the hand improves in
     * category (3 bands).
     */
    fun draws(h0: Int, h1: Int, board: IntArray, size: Int): Int {
        var used = (1L shl h0) or (1L shl h1)
        for (i in 0 until size) used = used or (1L shl board[i])
        val random = Fixed(used * 31 + minOf(h0, h1) * 64L + maxOf(h0, h1))
        val seven = IntArray(7)
        val now = IntArray(2 + size)
        now[0] = h0
        now[1] = h1
        board.copyInto(now, 2, 0, size)
        val before = TexasEvaluator.category(TexasEvaluator.evaluate(now))
        var score = 0
        var improved = 0
        repeat(FLOP_SAMPLES) {
            var taken = used
            fun card(): Int {
                while (true) {
                    val code = 8 + random.below(52)
                    if (taken and (1L shl code) == 0L) {
                        taken = taken or (1L shl code)
                        return code
                    }
                }
            }
            for (i in 0 until 5) seven[2 + i] = if (i < size) board[i] else card()
            val o0 = card()
            val o1 = card()
            seven[0] = h0
            seven[1] = h1
            val mine = TexasEvaluator.evaluate(seven)
            if (TexasEvaluator.category(mine) > before) improved++
            seven[0] = o0
            seven[1] = o1
            val theirs = TexasEvaluator.evaluate(seven)
            score += if (mine > theirs) 2 else if (mine == theirs) 1 else 0
        }
        val equity = minOf(FLOP / 3 - 1, score * (FLOP / 3) / (2 * FLOP_SAMPLES))
        val share = improved * 100 / FLOP_SAMPLES
        val potential = if (share < 18) 0 else if (share < 38) 1 else 2
        return equity * 3 + potential
    }

    /** River: exact probability against all possible hands. */
    fun river(h0: Int, h1: Int, board: IntArray): Int {
        var used = (1L shl h0) or (1L shl h1)
        for (i in 0 until 5) used = used or (1L shl board[i])
        val seven = IntArray(7)
        board.copyInto(seven, 2, 0, 5)
        seven[0] = h0
        seven[1] = h1
        val mine = TexasEvaluator.evaluate(seven)
        var score = 0
        var count = 0
        for (a in 8 until 59) {
            if (used and (1L shl a) != 0L) continue
            for (b in a + 1 until 60) {
                if (used and (1L shl b) != 0L) continue
                seven[0] = a
                seven[1] = b
                val theirs = TexasEvaluator.evaluate(seven)
                score += if (mine > theirs) 2 else if (mine == theirs) 1 else 0
                count++
            }
        }
        return minOf(RIVER - 1, (score.toLong() * RIVER / (2L * count)).toInt())
    }

    // ------------------------------------------------------------- Italian

    /** 24-card deck (two players): from 9 to ace. */
    const val HEADS_UP_LOWEST = 9

    /** Before the draw: category, card that counts and draws. */
    fun beforeDraw(hand: IntArray, evaluator: ItalianEvaluator): Int {
        val category = evaluator.evaluate(hand).category
        val counts = IntArray(15)
        hand.forEach { counts[valueOf(it)]++ }
        val primary = (14 downTo 9).maxBy { counts[it] * 100 + it }
        val suits = IntArray(4)
        hand.forEach { suits[suitOf(it)]++ }
        var run = 0
        var mask = 0
        hand.forEach { mask = mask or (1 shl valueOf(it)) }
        for (low in 9..11) if (Integer.bitCount(mask and (0xF shl low)) == 4) run = 1
        val project = if (suits.any { it == 4 }) 1 else if (run == 1) 2 else 0
        return when (category) {
            HandCategory.HIGH_CARD -> (primary - 9) * 3 + project
            HandCategory.PAIR -> 18 + (primary - 9) * 3 + project
            HandCategory.TWO_PAIR -> 36 + primary - 9
            HandCategory.TRIPS -> 42 + primary - 9
            HandCategory.STRAIGHT -> 48
            HandCategory.FLUSH -> 49
            HandCategory.FULL_HOUSE -> 50
            HandCategory.QUADS -> 51
            HandCategory.STRAIGHT_FLUSH -> 52
        }
    }

    /** After the draw: category and card that counts. */
    fun afterDraw(hand: IntArray, evaluator: ItalianEvaluator): Int {
        val category = evaluator.evaluate(hand).category
        val counts = IntArray(15)
        hand.forEach { counts[valueOf(it)]++ }
        val primary = (14 downTo 9).maxBy { counts[it] * 100 + it }
        return category.ordinal * 6 + (primary - 9)
    }

    /**
     * The cards to discard in order to change [count]: the most useful are kept (copies, then suit or straight
     * companions, then high ones).
     */
    fun discards(hand: IntArray, count: Int): IntArray {
        val counts = IntArray(15)
        val suits = IntArray(4)
        var mask = 0
        hand.forEach {
            counts[valueOf(it)]++
            suits[suitOf(it)]++
            mask = mask or (1 shl valueOf(it))
        }
        val keepOrder = hand.sortedByDescending { code ->
            val value = valueOf(code)
            val neighbours = Integer.bitCount(mask and (0x1F shl (value - 2).coerceAtLeast(0))) - 1
            counts[value] * 1_000 + suits[suitOf(code)] * 20 + neighbours * 8 + value
        }
        return keepOrder.drop(5 - count).toIntArray()
    }
}
