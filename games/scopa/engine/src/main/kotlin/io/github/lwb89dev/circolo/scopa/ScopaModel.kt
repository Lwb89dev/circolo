package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ScopaConfig(
    /** 2 players, or 4 in pairs (seats 0+2 against 1+3). */
    val players: Int = 2,
    val targetScore: Int = 11,
    val firstDealer: Int = 0,
    /** `latin-40` or `french-40`: only the identity of the court cards changes. */
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "Scopa is played by 2 or by 4" }
        require(targetScore in 1..101) { "Target score out of range" }
        require(firstDealer in 0 until players) { "No such dealer" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Scopa uses a 40-card deck"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 3
        const val TABLE_SIZE = 4
    }
}

@Serializable
enum class ScopaPhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

/** A play, public information for every seat. */
@Serializable
data class PlayedMove(
    val seat: Int,
    val card: Card,
    val taken: List<Card>,
    val sweep: Boolean,
    /** Which deal of three cards (0 = the first). */
    val deal: Int,
)

@Serializable
data class TeamRoundScore(
    val cards: Int,
    val coins: Int,
    val settebello: Boolean,
    /** Primiera total, `null` if at least one suit is missing. */
    val primiera: Int?,
    val primieraCards: List<Card>,
    val sweeps: Int,
    val points: Int,
)

@Serializable
data class RoundScore(
    val teams: List<TeamRoundScore>,
    val cardsWinner: Int?,
    val coinsWinner: Int?,
    val settebelloWinner: Int?,
    val primieraWinner: Int?,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class ScopaState(
    val config: ScopaConfig,
    val phase: ScopaPhase = ScopaPhase.AWAITING_DEAL,
    val roundIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    val deal: Int = 0,
    /** Face-down deck; the first card is on top. */
    val stock: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val table: List<Card> = emptyList(),
    /** Captured cards, per team. */
    val captured: List<List<Card>> = List(ScopaConfig.TEAMS) { emptyList() },
    val sweeps: List<Int> = List(ScopaConfig.TEAMS) { 0 },
    val lastCapturingTeam: Int? = null,
    val moves: List<PlayedMove> = emptyList(),
    val openingTable: List<Card> = emptyList(),
    val totals: List<Int> = List(ScopaConfig.TEAMS) { 0 },
    val lastRound: RoundScore? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface ScopaAction {
    /** The dealer deals: the order comes from a `DeckAuthority`. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : ScopaAction

    /**
     * A player plays [card] capturing [take] (empty if the card stays on the table). [take] is always sorted by id,
     * so that two equal actions are `equals`.
     */
    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId, val take: List<CardId> = emptyList()) : ScopaAction {
        companion object {
            fun of(seat: Int, card: Card, take: Collection<Card> = emptyList()): Play =
                Play(seat, card.id, take.map(Card::id).sortedBy(CardId::value))
        }
    }
}

@Serializable
sealed interface ScopaEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int, val table: List<Card>) : ScopaEvent

    /** Too many kings on the table: the same dealer reshuffles and deals again. */
    @Serializable
    @SerialName("misdeal")
    data class Misdeal(val table: List<Card>) : ScopaEvent

    @Serializable
    @SerialName("played")
    data class Played(val move: PlayedMove) : ScopaEvent

    @Serializable
    @SerialName("hands-refilled")
    data class HandsRefilled(val deal: Int) : ScopaEvent

    /** At the end of a hand the remaining cards go to whoever captured last. */
    @Serializable
    @SerialName("table-awarded")
    data class TableAwarded(val team: Int, val cards: List<Card>) : ScopaEvent

    @Serializable
    @SerialName("round-scored")
    data class RoundScored(val score: RoundScore, val totals: List<Int>) : ScopaEvent

    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int, val totals: List<Int>) : ScopaEvent
}

/** Rejection codes: the UI and the tutorial turn them into explanations. */
object ScopaViolations {
    const val WRONG_PHASE = "scopa.wrong-phase"
    const val INVALID_DECK = "scopa.invalid-deck"
    const val NOT_YOUR_TURN = "scopa.not-your-turn"
    const val CARD_NOT_IN_HAND = "scopa.card-not-in-hand"
    const val CARD_NOT_ON_TABLE = "scopa.card-not-on-table"
    const val MUST_CAPTURE = "scopa.must-capture"
    const val MUST_TAKE_SINGLE = "scopa.must-take-single"
    const val TAKE_ONLY_ONE = "scopa.take-only-one"
    const val SUM_MISMATCH = "scopa.sum-mismatch"
}
