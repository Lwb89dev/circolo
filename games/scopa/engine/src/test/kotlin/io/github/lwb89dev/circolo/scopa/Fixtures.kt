package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Le 40 carte, richiamabili con una notazione breve: `c("7D")`, `c("RS")`. */
val DECK: List<Card> = DeckCompositions.LATIN_40.instantiate()

/** Prima lettera: A,2..7,F(ante),C(avallo),R(e). Seconda: D(enari),K(coppe),S(pade),B(astoni). */
fun c(code: String): Card {
    val rank = when (code.dropLast(1)) {
        "A" -> Rank.ACE
        "F" -> Rank.JACK
        "C" -> Rank.KNIGHT
        "R" -> Rank.KING
        "2" -> Rank.TWO
        "3" -> Rank.THREE
        "4" -> Rank.FOUR
        "5" -> Rank.FIVE
        "6" -> Rank.SIX
        "7" -> Rank.SEVEN
        else -> error("valore sconosciuto in $code")
    }
    val suit = when (code.last()) {
        'D' -> Suit.COINS
        'K' -> Suit.CUPS
        'S' -> Suit.SWORDS
        'B' -> Suit.CLUBS
        else -> error("seme sconosciuto in $code")
    }
    return DECK.single { it.rank == rank && it.suit == suit }
}

fun cards(vararg codes: String): List<Card> = codes.map(::c)

/** Uno stato a metà partita costruito a mano, con le carte restanti nel mazzo. */
fun playing(
    hands: List<List<Card>>,
    table: List<Card>,
    turn: Int = 0,
    stock: List<Card>? = null,
    captured: List<List<Card>>? = null,
    config: ScopaConfig = ScopaConfig(players = hands.size, firstDealer = hands.size - 1),
): ScopaState {
    val used = (hands.flatten() + table + (captured?.flatten() ?: emptyList()) + (stock ?: emptyList())).toSet()
    val rest = DECK.filterNot { it in used }
    return ScopaState(
        config = config,
        phase = ScopaPhase.PLAYING,
        shuffleCount = 1,
        turn = turn,
        hands = hands,
        table = table,
        // Se il mazzo coperto non è specificato, il resto finisce fra le prese della squadra 1.
        stock = stock ?: if (captured == null) rest else emptyList(),
        captured = captured?.let { listOf(it[0], it[1] + if (stock == null) rest else emptyList()) }
            ?: listOf(emptyList(), emptyList()),
    )
}
