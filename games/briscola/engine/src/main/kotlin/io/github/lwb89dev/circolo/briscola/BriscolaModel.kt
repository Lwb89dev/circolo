package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BriscolaConfig(
    /** 2 players, or 4 in pairs (seats 0+2 against 1+3). */
    val players: Int = 2,
    /** Hands to win: 1 = single game, 2 = best of three, 3 = best of five. */
    val handsToWin: Int = 1,
    val firstDealer: Int = 0,
    /** `latin-40` or `french-40`: only the identity of the court cards changes. */
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "Briscola is played by 2 or by 4" }
        require(handsToWin in 1..9) { "Number of hands out of range" }
        require(firstDealer in 0 until players) { "No such dealer" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Briscola uses a 40-card deck"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 3
    }
}

@Serializable
enum class BriscolaPhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

@Serializable
data class PlayedCard(val seat: Int, val card: Card)

/** A completed trick: public information. */
@Serializable
data class Trick(val plays: List<PlayedCard>, val winner: Int, val points: Int) {
    val leader: Int get() = plays.first().seat
}

@Serializable
data class HandResult(
    /** Points of the two teams: they always add up to 120. */
    val points: List<Int>,
    /** `null` with 60 each. */
    val winner: Int?,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class BriscolaState(
    val config: BriscolaConfig,
    val phase: BriscolaPhase = BriscolaPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    /** Face-down deck; the first card is on top, the last one is the face-up trump. */
    val stock: List<Card> = emptyList(),
    /** The card turned to show the trump suit. */
    val trump: Card? = null,
    /** Who drew the face-up card, which everyone saw being taken. */
    val trumpDrawnBy: Int? = null,
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    /** The current trick. */
    val current: List<PlayedCard> = emptyList(),
    /** The tricks of this hand. */
    val tricks: List<Trick> = emptyList(),
    /** Hands won, per team. */
    val handsWon: List<Int> = List(BriscolaConfig.TEAMS) { 0 },
    val lastHand: HandResult? = null,
    /** Once the game is over, `null` means a draw. */
    val winner: Int? = null,
)

@Serializable
sealed interface BriscolaAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : BriscolaAction

    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId) : BriscolaAction
}

@Serializable
sealed interface BriscolaEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int, val trump: Card) : BriscolaEvent

    @Serializable
    @SerialName("played")
    data class Played(val play: PlayedCard) : BriscolaEvent

    @Serializable
    @SerialName("trick-taken")
    data class TrickTaken(val trick: Trick) : BriscolaEvent

    /** After the trick players draw, starting with the winner. */
    @Serializable
    @SerialName("drawn")
    data class Drawn(val seats: List<Int>, val trumpTakenBy: Int?) : BriscolaEvent

    @Serializable
    @SerialName("hand-scored")
    data class HandScored(val result: HandResult, val handsWon: List<Int>) : BriscolaEvent

    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int?, val handsWon: List<Int>) : BriscolaEvent
}

object BriscolaViolations {
    const val WRONG_PHASE = "briscola.wrong-phase"
    const val INVALID_DECK = "briscola.invalid-deck"
    const val NOT_YOUR_TURN = "briscola.not-your-turn"
    const val CARD_NOT_IN_HAND = "briscola.card-not-in-hand"
}
