package io.github.lwb89dev.circolo.chiamata

import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.briscola.Trick
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChiamataConfig(
    /** Hands in the game: five lets every seat deal once. The highest total wins. */
    val hands: Int = 5,
    val firstDealer: Int = 0,
    /** `latin-40` or `french-40`: only the identity of the court cards changes. */
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(hands in 1..20) { "Number of hands out of range" }
        require(firstDealer in 0 until PLAYERS) { "No such dealer" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Briscola chiamata uses a 40-card deck"
        }
    }

    val players: Int get() = PLAYERS

    fun nextSeat(seat: Int): Int = (seat + 1) % PLAYERS

    companion object {
        const val PLAYERS = 5
        const val HAND_SIZE = 8

        /** The caller and the partner need at least 61 of the 120 points. */
        const val MIN_BID = 61
        const val MAX_BID = 120
    }
}

@Serializable
enum class ChiamataPhase {
    AWAITING_DEAL,

    /** Each player in turn passes or raises the bid. */
    BIDDING,

    /** The winner of the auction names a card; its suit is trumps. */
    CALLING,
    PLAYING,
    MATCH_OVER,
}

/** How one hand went, public once it is over. */
@Serializable
data class ChiamataResult(
    val caller: Int,
    /** Whoever held the called card: the caller too when they called a card of their own. */
    val partner: Int,
    val bid: Int,
    val called: Card,
    /** Points taken by the caller's side. */
    val points: Int,
    val made: Boolean,
    /** 1 up to a bid of 70, then one more for every ten. */
    val multiplier: Int,
    /** One side took all the tricks: the scores are doubled. */
    val sweep: Boolean,
    /** Change of each seat's score. They add up to zero. */
    val deltas: List<Int>,
) {
    val alone: Boolean get() = partner == caller
}

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class ChiamataState(
    val config: ChiamataConfig,
    val phase: ChiamataPhase = ChiamataPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    val hands: List<List<Card>> = List(ChiamataConfig.PLAYERS) { emptyList() },
    /** Who has left the auction. */
    val passed: List<Boolean> = List(ChiamataConfig.PLAYERS) { false },
    val highBid: Int? = null,
    val highBidder: Int? = null,
    val caller: Int? = null,
    val called: Card? = null,
    /** Who holds the called card (the caller, if alone). Secret until the card is played. */
    val partner: Int? = null,
    val revealed: Boolean = false,
    val current: List<PlayedCard> = emptyList(),
    val tricks: List<Trick> = emptyList(),
    /** Total of each seat over the hands played. */
    val scores: List<Int> = List(ChiamataConfig.PLAYERS) { 0 },
    val lastHand: ChiamataResult? = null,
    /** Once the game is over, `null` means a tie at the top. */
    val winner: Int? = null,
)

@Serializable
sealed interface ChiamataAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : ChiamataAction

    @Serializable
    @SerialName("bid")
    data class Bid(val seat: Int, val points: Int) : ChiamataAction

    @Serializable
    @SerialName("pass")
    data class Pass(val seat: Int) : ChiamataAction

    /** Names the card whose holder will be the partner; any card of the deck, one's own too (to play alone). */
    @Serializable
    @SerialName("call")
    data class Call(val seat: Int, val card: CardId) : ChiamataAction

    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId) : ChiamataAction
}

@Serializable
sealed interface ChiamataEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int) : ChiamataEvent

    @Serializable
    @SerialName("bade")
    data class Bade(val seat: Int, val points: Int) : ChiamataEvent

    @Serializable
    @SerialName("passed")
    data class Passed(val seat: Int) : ChiamataEvent

    @Serializable
    @SerialName("auction-won")
    data class AuctionWon(val caller: Int, val bid: Int) : ChiamataEvent

    @Serializable
    @SerialName("called")
    data class Called(val caller: Int, val card: Card) : ChiamataEvent

    /** The called card has been played: everyone sees who the partner is (the caller, if alone). */
    @Serializable
    @SerialName("partner-revealed")
    data class PartnerRevealed(val seat: Int) : ChiamataEvent

    @Serializable
    @SerialName("played")
    data class Played(val play: PlayedCard) : ChiamataEvent

    @Serializable
    @SerialName("trick-taken")
    data class TrickTaken(val trick: Trick) : ChiamataEvent

    @Serializable
    @SerialName("hand-scored")
    data class HandScored(val result: ChiamataResult, val scores: List<Int>) : ChiamataEvent

    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int?, val scores: List<Int>) : ChiamataEvent
}

object ChiamataViolations {
    const val WRONG_PHASE = "chiamata.wrong-phase"
    const val INVALID_DECK = "chiamata.invalid-deck"
    const val NOT_YOUR_TURN = "chiamata.not-your-turn"
    const val CARD_NOT_IN_HAND = "chiamata.card-not-in-hand"
    const val BID_TOO_LOW = "chiamata.bid-too-low"
    const val BID_TOO_HIGH = "chiamata.bid-too-high"

    /** The last one left, with nobody having bid, must bid. */
    const val CANNOT_PASS = "chiamata.cannot-pass"
    const val INVALID_CALL = "chiamata.invalid-call"
}
