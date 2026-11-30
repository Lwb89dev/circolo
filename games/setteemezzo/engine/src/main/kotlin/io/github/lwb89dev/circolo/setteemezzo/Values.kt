package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Valori in **mezzi punti interi**: sette e mezzo vale 15, una figura 1. */
object SetteValues {

    const val TARGET = 15

    fun isMatta(card: Card, matta: Boolean): Boolean = matta && card.suit == Suit.COINS && card.rank == Rank.KING

    /** Il valore di una carta che non sia la matta. */
    fun halves(card: Card): Int = when (card.rank) {
        Rank.ACE -> 2
        Rank.TWO -> 4
        Rank.THREE -> 6
        Rank.FOUR -> 8
        Rank.FIVE -> 10
        Rank.SIX -> 12
        Rank.SEVEN -> 14
        Rank.JACK, Rank.KNIGHT, Rank.QUEEN, Rank.KING -> 1
        else -> error("carta non prevista: $card")
    }

    /** I valori che la matta può assumere: mezzo punto oppure da 1 a 7. */
    private val MATTA_VALUES = intArrayOf(14, 12, 10, 8, 6, 4, 2, 1)

    /**
     * Il totale della mano. La matta prende il valore che porta il totale più vicino
     * a sette e mezzo senza sballare (chi la possiede sceglie nel modo migliore).
     */
    fun total(cards: List<Card>, matta: Boolean): Int {
        var sum = 0
        var wild = false
        for (card in cards) {
            if (isMatta(card, matta)) wild = true else sum += halves(card)
        }
        if (!wild) return sum
        return MATTA_VALUES.firstOrNull { sum + it <= TARGET }?.let { sum + it } ?: (sum + 1)
    }

    fun busted(cards: List<Card>, matta: Boolean): Boolean = total(cards, matta) > TARGET

    /** Sette e mezzo con due carte. */
    fun reale(cards: List<Card>, matta: Boolean): Boolean = cards.size == 2 && total(cards, matta) == TARGET

    /** Forza per il confronto con il banco: il reale supera gli altri sette e mezzo. */
    fun strength(cards: List<Card>, matta: Boolean): Int =
        if (reale(cards, matta)) TARGET + 1 else total(cards, matta)
}
