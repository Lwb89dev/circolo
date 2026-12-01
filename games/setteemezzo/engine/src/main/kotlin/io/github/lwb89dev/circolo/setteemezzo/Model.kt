package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How the bank changes hands. */
@Serializable
enum class BankRule {
    /** It passes to whoever makes a royal sette e mezzo (two cards) beating the banker. */
    TRADITIONAL,

    /** It passes to the next player every hand: everyone is banker. */
    ROTATING,
}

@Serializable
data class SetteConfig(
    /** Players at the table, banker included. */
    val players: Int = 2,
    /** How many hands are played. */
    val hands: Int = 10,
    val bankRule: BankRule = BankRule.TRADITIONAL,
    /** The king of coins is the matta. */
    val matta: Boolean = true,
    val firstBanker: Int = 1,
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players in 2..6) { "Sette e mezzo is for 2 to 6 players" }
        require(hands in 1..200) { "Number of hands out of range" }
        require(firstBanker in 0 until players) { "No such banker" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Sette e mezzo uses a 40-card deck"
        }
    }

    fun nextSeat(seat: Int): Int = (seat + 1) % players
}

@Serializable
enum class SettePhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

@Serializable
enum class SeatStatus {
    /** Still has to decide (or is drawing). */
    PLAYING,
    STOOD,
    BUSTED,
}

/** A seat's cards: the first is face down, the others face up. */
@Serializable
data class SetteHand(
    val hidden: Card? = null,
    val open: List<Card> = emptyList(),
    val status: SeatStatus = SeatStatus.PLAYING,
    /** The face-down card has been shown to everyone. */
    val revealed: Boolean = false,
) {
    val cards: List<Card> get() = listOfNotNull(hidden) + open
}

/** Result of a player against the banker in one hand. */
@Serializable
data class PunterResult(
    val seat: Int,
    /** Points won (positive) or lost (negative) by the player. */
    val points: Int,
    /** Royal sette e mezzo: with two cards. */
    val reale: Boolean,
)

@Serializable
data class SetteHandResult(
    val banker: Int,
    val bankerPoints: Int,
    val punters: List<PunterResult>,
    val nextBanker: Int,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class SetteState(
    val config: SetteConfig,
    val phase: SettePhase = SettePhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val banker: Int = config.firstBanker,
    val turn: Int = config.nextSeat(config.firstBanker),
    /** The face-down deck; the first card is on top. */
    val stock: List<Card> = emptyList(),
    val seats: List<SetteHand> = List(config.players) { SetteHand() },
    val scores: List<Int> = List(config.players) { 0 },
    val lastHand: SetteHandResult? = null,
    /** Once the game is over, `null` means a tie for first place. */
    val winner: Int? = null,
)

@Serializable
sealed interface SetteAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : SetteAction

    /** "Card!": draw a face-up card. */
    @Serializable
    @SerialName("hit")
    data class Hit(val seat: Int) : SetteAction

    /** "I stand". */
    @Serializable
    @SerialName("stand")
    data class Stand(val seat: Int) : SetteAction
}

@Serializable
sealed interface SetteEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val banker: Int) : SetteEvent

    @Serializable
    @SerialName("drew")
    data class Drew(val seat: Int, val card: Card) : SetteEvent

    @Serializable
    @SerialName("stood")
    data class Stood(val seat: Int) : SetteEvent

    @Serializable
    @SerialName("busted")
    data class Busted(val seat: Int, val hidden: Card) : SetteEvent

    @Serializable
    @SerialName("seven-and-half")
    data class SevenAndHalf(val seat: Int, val reale: Boolean) : SetteEvent

    @Serializable
    @SerialName("hand-scored")
    data class HandScored(val result: SetteHandResult, val scores: List<Int>) : SetteEvent

    @Serializable
    @SerialName("bank-passed")
    data class BankPassed(val from: Int, val to: Int) : SetteEvent

    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int?, val scores: List<Int>) : SetteEvent
}

object SetteViolations {
    const val WRONG_PHASE = "sette.wrong-phase"
    const val INVALID_DECK = "sette.invalid-deck"
    const val NOT_YOUR_TURN = "sette.not-your-turn"
}
