package io.github.lwb89dev.circolo.cards

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Seme *logico*, indipendente dal disegno. I nomi seguono la tradizione italiana
 * perché è quella che dà significato ai regolamenti (il "seme di denari" della
 * Scopa). La resa grafica dipende dalla famiglia del mazzo: vedi [SuitFamily].
 */
@Serializable
enum class Suit(val code: String) {
    @SerialName("coins") COINS("coins"),
    @SerialName("cups") CUPS("cups"),
    @SerialName("swords") SWORDS("swords"),
    @SerialName("clubs") CLUBS("clubs"),
}

/**
 * Identità della carta all'interno del seme. È *identità*, non valore di gioco:
 * quanto vale un re lo decide ogni regolamento.
 *
 * I mazzi italiani e spagnoli hanno fante, cavallo e re; quelli francesi fante,
 * donna e re. Cavallo e donna restano identità distinte perché sono disegni
 * diversi, anche quando un regolamento dà loro lo stesso valore.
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

/** Ciò che è stampato sulla carta. */
@Serializable
sealed interface CardFace {
    /** Chiave stabile, usata anche per i nomi dei file grafici. */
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
 * Identificatore univoco di una carta *fisica* in una partita: con due mazzi,
 * le due carte "7 di cuori" hanno facce uguali e id diversi.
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
