package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaValues

/**
 * Estimates in "expected points": 1.0 is worth a scopa or the settebello. The weights are heuristic choices, checked
 * only by the benchmark.
 */
internal object Heuristics {

    private const val CARD = 0.045
    private const val COIN = 0.09
    private const val SETTEBELLO = 1.0
    private const val PRIMIERA_STEP = 0.03
    private const val NEW_SUIT = 0.10
    private const val SWEEP = 1.0

    /** Value of a set of captured cards, with no memory of what one already has. */
    fun naiveValue(cards: List<Card>): Double = cards.sumOf { card ->
        var value = CARD
        if (ScopaValues.isCoin(card)) value += COIN
        if (ScopaValues.isSettebello(card)) value += SETTEBELLO
        value += (ScopaValues.primiera(card) - 10).coerceAtLeast(0) * PRIMIERA_STEP * 0.6
        value
    }

    /** Value that takes into account what the team already has in its pile. */
    fun contextualValue(cards: List<Card>, position: TeamPosition): Double {
        var value = 0.0
        var coins = position.coins
        var count = position.cards
        val primiera = position.primiera.copyOf()
        cards.forEach { card ->
            // Beyond the majority (21 cards, 6 coins) the point is already secured.
            if (count < 21) value += CARD
            count++
            if (ScopaValues.isCoin(card)) {
                if (coins < 6) value += COIN
                coins++
            }
            if (ScopaValues.isSettebello(card)) value += SETTEBELLO
            val suit = requireNotNull(card.suit).ordinal
            val prime = ScopaValues.primiera(card)
            if (primiera[suit] == 0) value += NEW_SUIT
            value += (prime - maxOf(primiera[suit], 10)).coerceAtLeast(0) * PRIMIERA_STEP
            primiera[suit] = maxOf(primiera[suit], prime)
        }
        return value
    }

    fun captureValue(played: Card, take: List<Card>, sweep: Boolean, position: TeamPosition?): Double {
        if (take.isEmpty()) return 0.0
        val collected = take + played
        val base = if (position == null) naiveValue(collected) else contextualValue(collected, position)
        return if (sweep) base + SWEEP else base
    }

    /** The table left after a play. */
    fun tableAfter(table: List<Card>, played: Card, take: List<Card>): List<Card> =
        if (take.isEmpty()) table + played else table.filterNot { it in take }

    /**
     * How much the next opponent can gain, on average, facing [table]: for each value they might hold, their best
     * capture is considered.
     */
    fun exposure(
        table: List<Card>,
        chanceOfHolding: (value: Int) -> Double,
        position: TeamPosition?,
    ): Double {
        if (table.isEmpty()) return 0.0
        val threats = ArrayList<Pair<Double, Double>>(10)
        for (value in 1..10) {
            val chance = chanceOfHolding(value)
            if (chance <= 0.0) continue
            var best = 0.0
            Captures.options(table, value).forEach { option ->
                var gain = if (position == null) naiveValue(option) else contextualValue(option, position)
                if (option.size == table.size) gain += SWEEP
                // The card the opponent captures with also ends up in their pile.
                best = maxOf(best, gain + CARD)
            }
            if (best > 0.0) threats.add(best to chance)
        }
        threats.sortByDescending { it.first }
        var expected = 0.0
        var noneYet = 1.0
        threats.forEach { (gain, chance) ->
            expected += noneYet * chance * gain
            noneYet *= 1.0 - chance
        }
        return expected
    }
}
