package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/**
 * Gerarchia 3 > 2 > asso > re > cavallo > fante > 7 > 6 > 5 > 4 e punti in
 * **terzi interi**: nessun numero con la virgola.
 */
object TressetteValues {

    const val THIRDS_PER_POINT = 3

    /** Il punto dell'ultima presa. */
    const val LAST_TRICK_THIRDS = 3

    /** Terzi totali in una mano: 11 punti e due terzi. */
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
        else -> error("carta non prevista nel Tressette: $rank")
    }

    /** Vince la carta più alta del seme di uscita. */
    fun winning(plays: List<TrickPlay>): TrickPlay {
        val led = plays.first().card.suit
        var best = plays.first()
        for (play in plays) {
            if (play.card.suit == led && strength(play.card) > strength(best.card)) best = play
        }
        return best
    }

    /** Carte basse, ammesse per lo «striscio»: dal re in giù. */
    fun isLow(card: Card): Boolean = strength(card) <= strength(Rank.KING)

    /** Le accuse possibili con [hand], per il posto [seat]. */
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
