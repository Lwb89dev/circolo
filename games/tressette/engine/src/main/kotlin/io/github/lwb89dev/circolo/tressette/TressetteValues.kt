package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Ranking 3 > 2 > ace > king > knight > jack > 7 > 6 > 5 > 4 and points in **whole thirds**: no decimals. */
object TressetteValues {

    const val THIRDS_PER_POINT = 3

    /** The point for the last trick. */
    const val LAST_TRICK_THIRDS = 3

    /** Total thirds in a hand: 11 points and two thirds. */
    const val TOTAL_THIRDS = 35

    fun thirds(card: Card): Int = when (card.rank) {
        Rank.ACE -> 3
        Rank.TWO, Rank.THREE, Rank.KING, Rank.KNIGHT, Rank.QUEEN, Rank.JACK -> 1
        else -> 0
    }

    fun strength(card: Card): Int = strength(card.rank!!)

    fun strength(rank: Rank): Int = when (rank) {
        Rank.THREE -> 10
        Rank.TWO -> 9
        Rank.ACE -> 8
        Rank.KING -> 7
        Rank.KNIGHT, Rank.QUEEN -> 6
        Rank.JACK -> 5
        Rank.SEVEN -> 4
        Rank.SIX -> 3
        Rank.FIVE -> 2
        Rank.FOUR -> 1
        else -> error("card not used in Tressette: $rank")
    }

    /** The highest card of the suit led wins. */
    fun winning(plays: List<TrickPlay>): TrickPlay {
        val led = plays.first().card.suit
        var best = plays.first()
        for (play in plays) {
            if (play.card.suit == led && strength(play.card) > strength(best.card)) best = play
        }
        return best
    }

    /** Low cards, allowed for the "striscio": king or lower. */
    fun isLow(card: Card): Boolean = strength(card) <= strength(Rank.KING)

    /** The declarations possible with [hand], for seat [seat]. */
    fun declarations(hand: List<Card>, seat: Int): List<Declaration> = buildList {
        Suit.entries.forEach { suit ->
            val napoletana = listOf(Rank.ACE, Rank.TWO, Rank.THREE)
                .mapNotNull { rank -> hand.firstOrNull { it.suit == suit && it.rank == rank } }
            if (napoletana.size == 3) add(Declaration(seat, DeclarationKind.NAPOLETANA, napoletana, 3))
        }
        listOf(Rank.THREE, Rank.TWO, Rank.ACE).forEach { rank ->
            val same = hand.filter { it.rank == rank }.sortedBy { it.suit!!.ordinal }
            when (same.size) {
                3 -> add(Declaration(seat, DeclarationKind.THREE_OF_A_KIND, same, 3))
                4 -> add(Declaration(seat, DeclarationKind.FOUR_OF_A_KIND, same, 4))
            }
        }
    }
}
