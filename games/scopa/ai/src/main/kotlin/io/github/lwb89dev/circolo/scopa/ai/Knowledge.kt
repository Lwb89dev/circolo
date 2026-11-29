package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaValues

/**
 * Ciò che un giocatore attento ricava dalle informazioni pubbliche: quante
 * carte di ogni valore restano ignote e a che punto sono le categorie.
 */
internal class Knowledge(val observation: ScopaObservation) {
    val unseen: List<Card> = observation.unseen()

    private val unseenByValue = IntArray(11).also { counts -> unseen.forEach { counts[ScopaValues.capture(it)]++ } }

    /** Probabilità che [seat] abbia in mano almeno una carta di valore [value]. */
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

/** Cosa ha già raccolto una squadra: decide quanto valgono le prossime carte. */
internal class TeamPosition(
    val cards: Int,
    val coins: Int,
    /** Miglior valore di primiera per seme, 0 se il seme manca. */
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
