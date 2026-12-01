package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Values in **whole half points**: seven and a half is 15, a court card 1. */
object SetteValues {

    const val TARGET = 15

    fun isMatta(card: Card, matta: Boolean): Boolean = matta && card.suit == Suit.COINS && card.rank == Rank.KING

    /** The value of a card other than the matta. */
    fun halves(card: Card): Int = when (card.rank) {
        Rank.ACE -> 2
        Rank.TWO -> 4
        Rank.THREE -> 6
        Rank.FOUR -> 8
        Rank.FIVE -> 10
        Rank.SIX -> 12
        Rank.SEVEN -> 14
        Rank.JACK, Rank.KNIGHT, Rank.QUEEN, Rank.KING -> 1
        else -> error("unexpected card: $card")
    }

    /** The values the matta can take: half a point or 1 to 7. */
    private val MATTA_VALUES = intArrayOf(14, 12, 10, 8, 6, 4, 2, 1)

    /**
     * The hand total. The matta takes the value that brings the total closest to seven and a half without going bust
     * (its holder chooses the best way).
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

    /** Sette e mezzo with two cards. */
    fun reale(cards: List<Card>, matta: Boolean): Boolean = cards.size == 2 && total(cards, matta) == TARGET

    /** Strength for comparison with the banker: the royal beats other sette e mezzo. */
    fun strength(cards: List<Card>, matta: Boolean): Int =
        if (reale(cards, matta)) TARGET + 1 else total(cards, matta)
}
