package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Values and ranking: ace, three, king, knight (or queen), jack, 7, 6, 5, 4, 2. */
object BriscolaValues {

    const val TOTAL_POINTS = 120

    fun points(card: Card): Int = when (card.rank) {
        Rank.ACE -> 11
        Rank.THREE -> 10
        Rank.KING -> 4
        Rank.KNIGHT, Rank.QUEEN -> 3
        Rank.JACK -> 2
        else -> 0
    }

    /** Strength within the suit: higher wins. */
    fun strength(card: Card): Int = when (card.rank) {
        Rank.ACE -> 10
        Rank.THREE -> 9
        Rank.KING -> 8
        Rank.KNIGHT, Rank.QUEEN -> 7
        Rank.JACK -> 6
        Rank.SEVEN -> 5
        Rank.SIX -> 4
        Rank.FIVE -> 3
        Rank.FOUR -> 2
        Rank.TWO -> 1
        else -> error("card not used in Briscola: $card")
    }

    fun isCarico(card: Card): Boolean = card.rank == Rank.ACE || card.rank == Rank.THREE

    /** Who wins the trick: the highest trump if at least one was played, otherwise the highest card of the suit led. */
    fun winning(plays: List<PlayedCard>, trumpSuit: Suit): PlayedCard {
        var best = plays.first()
        for (index in 1 until plays.size) {
            if (beats(plays[index].card, best.card, trumpSuit)) best = plays[index]
        }
        return best
    }

    /** Does [challenger], played after [best], beat it? */
    fun beats(challenger: Card, best: Card, trumpSuit: Suit): Boolean = when {
        challenger.suit == best.suit -> strength(challenger) > strength(best)
        else -> challenger.suit == trumpSuit
    }
}
