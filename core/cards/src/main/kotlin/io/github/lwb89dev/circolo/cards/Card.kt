package io.github.lwb89dev.circolo.cards

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * *Logical* suit, independent of the artwork. Names follow the Italian tradition because it is the one that gives the
 * rules their meaning (the "coins suit" of Scopa). The graphics depend on the deck family: see [SuitFamily].
 */
@Serializable
enum class Suit(val code: String) {
    @SerialName("coins") COINS("coins"),
    @SerialName("cups") CUPS("cups"),
    @SerialName("swords") SWORDS("swords"),
    @SerialName("clubs") CLUBS("clubs"),
}

/**
 * Identity of the card within its suit. It is *identity*, not game value: how much a king is worth is decided by each
 * rule set.
 *
 * Italian and Spanish decks have jack, knight and king; French ones jack, queen and king. Knight and queen remain
 * distinct identities because they are different drawings, even when a rule set gives them the same value.
 */
@Serializable
enum class Rank(val code: String) {
    @SerialName("ace") ACE("ace"),
    @SerialName("2") TWO("2"),
    @SerialName("3") THREE("3"),
    @SerialName("4") FOUR("4"),
    @SerialName("5") FIVE("5"),
    @SerialName("6") SIX("6"),
    @SerialName("7") SEVEN("7"),
    @SerialName("8") EIGHT("8"),
    @SerialName("9") NINE("9"),
    @SerialName("10") TEN("10"),
    @SerialName("jack") JACK("jack"),
    @SerialName("knight") KNIGHT("knight"),
    @SerialName("queen") QUEEN("queen"),
    @SerialName("king") KING("king"),
    ;

    val isCourt: Boolean get() = this == JACK || this == KNIGHT || this == QUEEN || this == KING
}

/** What is printed on the card. */
@Serializable
sealed interface CardFace {
    /** Stable key, also used for artwork file names. */
    val key: String

    @Serializable
    @SerialName("suited")
    data class Suited(val suit: Suit, val rank: Rank) : CardFace {
        override val key: String get() = "${suit.code}_${rank.code}"
    }

    @Serializable
    @SerialName("joker")
    data class Joker(val variant: Int) : CardFace {
        override val key: String get() = "joker_$variant"
    }
}

/**
 * Unique identifier of a *physical* card in a game: with two decks, the two "7 of hearts" have equal faces and
 * different ids.
 */
@Serializable
@JvmInline
value class CardId(val value: Int)

@Serializable
data class Card(val id: CardId, val face: CardFace) {
    val suit: Suit? get() = (face as? CardFace.Suited)?.suit
    val rank: Rank? get() = (face as? CardFace.Suited)?.rank
    val isJoker: Boolean get() = face is CardFace.Joker

    override fun toString(): String = "${face.key}#${id.value}"
}
