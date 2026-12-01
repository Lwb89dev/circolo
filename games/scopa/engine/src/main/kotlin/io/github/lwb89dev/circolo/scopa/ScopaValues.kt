package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Card values in Scopa. */
object ScopaValues {

    /** Capture value: ace 1, 2 to 7 their number, jack 8, knight or queen 9, king 10. */
    fun capture(rank: Rank): Int = when (rank) {
        Rank.ACE -> 1
        Rank.TWO -> 2
        Rank.THREE -> 3
        Rank.FOUR -> 4
        Rank.FIVE -> 5
        Rank.SIX -> 6
        Rank.SEVEN -> 7
        Rank.JACK -> 8
        Rank.KNIGHT, Rank.QUEEN -> 9
        Rank.KING -> 10
        Rank.EIGHT, Rank.NINE, Rank.TEN -> error("Card foreign to the 40-card deck: $rank")
    }

    /** Value for the primiera. */
    fun primiera(rank: Rank): Int = when (rank) {
        Rank.SEVEN -> 21
        Rank.SIX -> 18
        Rank.ACE -> 16
        Rank.FIVE -> 15
        Rank.FOUR -> 14
        Rank.THREE -> 13
        Rank.TWO -> 12
        Rank.JACK, Rank.KNIGHT, Rank.QUEEN, Rank.KING -> 10
        Rank.EIGHT, Rank.NINE, Rank.TEN -> error("Card foreign to the 40-card deck: $rank")
    }

    fun capture(card: Card): Int = capture(requireNotNull(card.rank))

    fun primiera(card: Card): Int = primiera(requireNotNull(card.rank))

    fun isCoin(card: Card): Boolean = card.suit == Suit.COINS

    fun isSettebello(card: Card): Boolean = card.suit == Suit.COINS && card.rank == Rank.SEVEN
}
