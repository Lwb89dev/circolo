package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaValues

/**
 * Stime in "punti attesi": 1,0 vale quanto una scopa o il settebello.
 * I pesi sono scelte euristiche, verificate solo dal benchmark.
 */
internal object Heuristics {

    private const val CARD = 0.045
    private const val COIN = 0.09
    private const val SETTEBELLO = 1.0
    private const val PRIMIERA_STEP = 0.03
    private const val NEW_SUIT = 0.10
    private const val SWEEP = 1.0

    /** Valore di un insieme di carte raccolte, senza memoria di cosa si ha già. */
    fun naiveValue(cards: List<Card>): Double = cards.sumOf { card ->
        var value = CARD
        if (ScopaValues.isCoin(card)) value += COIN
        if (ScopaValues.isSettebello(card)) value += SETTEBELLO
        value += (ScopaValues.primiera(card) - 10).coerceAtLeast(0) * PRIMIERA_STEP * 0.6
        value
    }

    /** Valore che tiene conto di ciò che la squadra ha già in mucchio. */
    fun contextualValue(cards: List<Card>, position: TeamPosition): Double {
        var value = 0.0
        var coins = position.coins
        var count = position.cards
        val primiera = position.primiera.copyOf()
        cards.forEach { card ->
            // Oltre la maggioranza (21 carte, 6 denari) il punto è già assicurato.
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

    /** Il tavolo che resta dopo una giocata. */
    fun tableAfter(table: List<Card>, played: Card, take: List<Card>): List<Card> =
        if (take.isEmpty()) table + played else table.filterNot { it in take }

    /**
     * Quanto il prossimo avversario può guadagnare, in media, davanti a [table]:
     * per ogni valore che potrebbe avere si considera la sua presa migliore.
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
                // La carta con cui l'avversario prende finisce anch'essa nel suo mucchio.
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
