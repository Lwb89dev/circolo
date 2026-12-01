package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TressetteConfig(
    /** 4 in pairs (seats 0+2 against 1+3), or 2 with a deck to draw from. */
    val players: Int = 4,
    val targetScore: Int = 21,
    /** Declarations (buon gioco): napoletana and three or four of a kind of threes, twos and aces. */
    val declarations: Boolean = true,
    val firstDealer: Int = 0,
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "Tressette is played by 2 or by 4" }
        require(targetScore in 1..101) { "Target score out of range" }
        require(firstDealer in 0 until players) { "No such dealer" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Tressette uses a 40-card deck"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 10
    }
}

@Serializable
enum class TressettePhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

/** The signals allowed to the leader, with four players. They may only be given if true. */
@Serializable
enum class Signal {
    /** "Busso" (I knock): I hold the highest card left of this suit; play me your highest. */
    BUSSO,

    /** "Striscio" (I slide): I still have other low cards (king or lower) of this suit. */
    STRISCIO,

    /** "Volo" (I fly): I have none of this suit left. */
    VOLO,
}

@Serializable
data class TrickPlay(val seat: Int, val card: Card, val signal: Signal? = null)

/** A completed trick; [thirds] are the thirds of a point of the captured cards. */
@Serializable
data class Trick(val plays: List<TrickPlay>, val winner: Int, val thirds: Int) {
    val leader: Int get() = plays.first().seat
    val suit: Suit get() = plays.first().card.suit!!
}

@Serializable
enum class DeclarationKind {
    NAPOLETANA,
    THREE_OF_A_KIND,
    FOUR_OF_A_KIND,
}

/** A declaration: it makes public the cards that form it. */
@Serializable
data class Declaration(
    val seat: Int,
    val kind: DeclarationKind,
    val cards: List<Card>,
    val points: Int,
) {
    /** For the napoletana the suit, for three and four of a kind the rank. */
    val suit: Suit? get() = if (kind == DeclarationKind.NAPOLETANA) cards.first().suit else null
    val rank: Rank? get() = if (kind == DeclarationKind.NAPOLETANA) null else cards.first().rank
}

/** A card drawn and shown, in the two-player variant. */
@Serializable
data class DrawnCard(val seat: Int, val card: Card)

@Serializable
data class HandResult(
    /** Thirds of a point captured in tricks, including the point for the last one. */
    val thirds: List<Int>,
    /** Points from declarations. */
    val declared: List<Int>,
    /** Points of the hand: tricks (fractions dropped) plus declarations. */
    val points: List<Int>,
    val lastTrickTeam: Int,
)

@Serializable
data class TressetteState(
    val config: TressetteConfig,
    val phase: TressettePhase = TressettePhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    /** Two players only: the first card is on top. */
    val stock: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val current: List<TrickPlay> = emptyList(),
    val tricks: List<Trick> = emptyList(),
    val declarations: List<Declaration> = emptyList(),
    val draws: List<DrawnCard> = emptyList(),
    val totals: List<Int> = List(TressetteConfig.TEAMS) { 0 },
    val lastHand: HandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface TressetteAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : TressetteAction

    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId, val signal: Signal? = null) : TressetteAction
}

@Serializable
sealed interface TressetteEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int) : TressetteEvent

    @Serializable
    @SerialName("played")
    data class Played(val play: TrickPlay) : TressetteEvent

    @Serializable
    @SerialName("trick-taken")
    data class TrickTaken(val trick: Trick) : TressetteEvent

    @Serializable
    @SerialName("declared")
    data class Declared(val declarations: List<Declaration>) : TressetteEvent

    @Serializable
    @SerialName("drawn")
    data class Drawn(val cards: List<DrawnCard>) : TressetteEvent

    @Serializable
    @SerialName("hand-scored")
    data class HandScored(val result: HandResult, val totals: List<Int>) : TressetteEvent

    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int, val totals: List<Int>) : TressetteEvent
}

object TressetteViolations {
    const val WRONG_PHASE = "tressette.wrong-phase"
    const val INVALID_DECK = "tressette.invalid-deck"
    const val NOT_YOUR_TURN = "tressette.not-your-turn"
    const val CARD_NOT_IN_HAND = "tressette.card-not-in-hand"
    const val MUST_FOLLOW = "tressette.must-follow-suit"
    const val SIGNAL_NOT_ALLOWED = "tressette.signal-not-allowed"
}
