package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.TexasEvaluator
import kotlin.random.Random

/** Card codes (rank*4 + suit) of the 52-card French deck. */
internal val FULL_DECK: IntArray = (2..14).flatMap { value -> (0..3).map { value * 4 + it } }.toIntArray()

/** A set of cards as a bit mask (codes go from 8 to 59). */
internal fun maskOf(codes: IntArray): Long = codes.fold(0L) { mask, code -> mask or (1L shl code) }

/** The 1326 pairs of starting cards in Texas Hold'em. */
internal object Combos {
    val first: IntArray
    val second: IntArray

    init {
        val a = ArrayList<Int>()
        val b = ArrayList<Int>()
        for (i in FULL_DECK.indices) {
            for (j in i + 1 until FULL_DECK.size) {
                a.add(FULL_DECK[i])
                b.add(FULL_DECK[j])
            }
        }
        first = a.toIntArray()
        second = b.toIntArray()
    }

    val size: Int get() = first.size

    fun mask(combo: Int): Long = (1L shl first[combo]) or (1L shl second[combo])
}

/** Draws from [deck] (of [size] cards) a card not yet used. */
private fun draw(deck: IntArray, size: Int, used: Long, random: Random): Int {
    while (true) {
        val code = deck[random.nextInt(size)]
        if (used and (1L shl code) == 0L) return code
    }
}

/** Samples a pair according to the weights [cumulative], avoiding used cards. */
private fun sampleCombo(cumulative: FloatArray, used: Long, random: Random): Int {
    val total = cumulative.last()
    repeat(32) {
        val target = random.nextFloat() * total
        var low = 0
        var high = cumulative.lastIndex
        while (low < high) {
            val middle = (low + high) / 2
            if (cumulative[middle] > target) high = middle else low = middle + 1
        }
        if (Combos.mask(low) and used == 0L) return low
    }
    return -1
}

/** Probability of winning (ties count for their share). */
internal object Equity {

    /**
     * @param hole one's own two cards
     * @param board community cards already dealt
     * @param ranges for each opponent the cumulative weights of their pairs, or `null` for a random hand
     */
    fun texas(
        hole: IntArray,
        board: IntArray,
        ranges: List<FloatArray?>,
        samples: Int,
        random: Random,
    ): Double {
        val seven = IntArray(7)
        val other = IntArray(7)
        var won = 0.0
        var counted = 0
        val known = maskOf(hole) or maskOf(board)
        val opponents = ranges.size
        val theirFirst = IntArray(opponents)
        val theirSecond = IntArray(opponents)
        val full = IntArray(5)
        repeat(samples) {
            var used = known
            var valid = true
            for (o in 0 until opponents) {
                val range = ranges[o]
                if (range == null) {
                    val a = draw(FULL_DECK, FULL_DECK.size, used, random)
                    used = used or (1L shl a)
                    val b = draw(FULL_DECK, FULL_DECK.size, used, random)
                    used = used or (1L shl b)
                    theirFirst[o] = a
                    theirSecond[o] = b
                } else {
                    val combo = sampleCombo(range, used, random)
                    if (combo < 0) {
                        valid = false
                        break
                    }
                    theirFirst[o] = Combos.first[combo]
                    theirSecond[o] = Combos.second[combo]
                    used = used or Combos.mask(combo)
                }
            }
            if (!valid) return@repeat
            for (i in 0 until 5) {
                full[i] = if (i < board.size) {
                    board[i]
                } else {
                    val card = draw(FULL_DECK, FULL_DECK.size, used, random)
                    used = used or (1L shl card)
                    card
                }
            }
            seven[0] = hole[0]
            seven[1] = hole[1]
            full.copyInto(seven, 2)
            val mine = TexasEvaluator.evaluate(seven)
            full.copyInto(other, 2)
            var ties = 0
            var lost = false
            for (o in 0 until opponents) {
                other[0] = theirFirst[o]
                other[1] = theirSecond[o]
                val theirs = TexasEvaluator.evaluate(other)
                if (theirs > mine) {
                    lost = true
                    break
                }
                if (theirs == mine) ties++
            }
            counted++
            if (!lost) won += 1.0 / (1 + ties)
        }
        return if (counted == 0) 0.5 else won / counted
    }
}
