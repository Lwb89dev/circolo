package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit

object ScopaScoring {

    /** La miglior carta di ogni seme; meno di quattro elementi se manca un seme. */
    fun primieraCards(cards: List<Card>): List<Card> = Suit.entries.mapNotNull { suit ->
        cards.filter { it.suit == suit }.maxByOrNull { ScopaValues.primiera(it) }
    }

    /** Totale di primiera, `null` se non ci sono tutti e quattro i semi. */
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
        // Chi non ha tutti i semi non concorre; a parità il punto non si assegna.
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
