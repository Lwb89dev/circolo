package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaValues

/**
 * What an attentive player derives from public information: how many cards of each value are still unknown and where
 * the categories stand.
 */
internal class Knowledge(val observation: ScopaObservation) {
    val unseen: List<Card> = observation.unseen()

    private val unseenByValue = IntArray(11).also { counts -> unseen.forEach { counts[ScopaValues.capture(it)]++ } }

    /** Probability that [seat] holds at least one card of value [value]. */
    fun chanceOfHolding(seat: Int, value: Int): Double {
        val total = unseen.size
        val held = observation.handSizes[seat]
        val matching = unseenByValue[value]
        if (matching == 0 || held == 0) return 0.0
        var none = 1.0
        for (i in 0 until held) {
            none *= (total - matching - i).coerceAtLeast(0).toDouble() / (total - i)
        }
        return 1.0 - none
    }

    fun position(team: Int): TeamPosition = TeamPosition.of(observation.captured[team])
}

/** What a team has already captured: it decides how much the next cards are worth. */
internal class TeamPosition(
    val cards: Int,
    val coins: Int,
    /** Best primiera value per suit, 0 if the suit is missing. */
    val primiera: IntArray,
) {
    companion object {
        fun of(captured: List<Card>): TeamPosition {
            val primiera = IntArray(Suit.entries.size)
            var coins = 0
            captured.forEach { card ->
                val suit = requireNotNull(card.suit).ordinal
                primiera[suit] = maxOf(primiera[suit], ScopaValues.primiera(card))
                if (ScopaValues.isCoin(card)) coins++
            }
            return TeamPosition(captured.size, coins, primiera)
        }
    }
}
