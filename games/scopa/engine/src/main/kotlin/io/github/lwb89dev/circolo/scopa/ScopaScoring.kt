package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit

object ScopaScoring {

    /** The best card of each suit; fewer than four elements if a suit is missing. */
    fun primieraCards(cards: List<Card>): List<Card> = Suit.entries.mapNotNull { suit ->
        cards.filter { it.suit == suit }.maxByOrNull { ScopaValues.primiera(it) }
    }

    /** Primiera total, `null` if not all four suits are there. */
    fun primiera(cards: List<Card>): Int? {
        val best = primieraCards(cards)
        return if (best.size < Suit.entries.size) null else best.sumOf { ScopaValues.primiera(it) }
    }

    fun score(captured: List<List<Card>>, sweeps: List<Int>): RoundScore {
        val cardsWinner = strictBest(captured.map { it.size })
        val coinsWinner = strictBest(captured.map { pile -> pile.count(ScopaValues::isCoin) })
        val settebelloWinner = captured.indexOfFirst { pile -> pile.any(ScopaValues::isSettebello) }
            .takeIf { it >= 0 }
        val primes = captured.map(::primiera)
        // Whoever lacks a suit does not compete; on a tie the point is not awarded.
        val primieraWinner = strictBest(primes.map { it ?: 0 })
        val teams = captured.indices.map { team ->
            val points = listOf(cardsWinner, coinsWinner, settebelloWinner, primieraWinner).count { it == team } +
                sweeps[team]
            TeamRoundScore(
                cards = captured[team].size,
                coins = captured[team].count(ScopaValues::isCoin),
                settebello = settebelloWinner == team,
                primiera = primes[team],
                primieraCards = primieraCards(captured[team]),
                sweeps = sweeps[team],
                points = points,
            )
        }
        return RoundScore(teams, cardsWinner, coinsWinner, settebelloWinner, primieraWinner)
    }

    private fun strictBest(values: List<Int>): Int? {
        val max = values.max()
        return values.indices.singleOrNull { values[it] == max }
    }
}
