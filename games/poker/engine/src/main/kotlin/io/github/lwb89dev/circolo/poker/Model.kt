package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PokerVariant { TEXAS, ITALIAN }

@Serializable
data class PokerConfig(
    val variant: PokerVariant,
    /** From 2 to [MAX_PLAYERS]. */
    val players: Int = 2,
    val startingStack: Int = 1_000,
    /** Texas: the big blind. Italian: the ante. */
    val stake: Int = 10,
    /** The blinds (or the ante) go up every [handsPerLevel] hands. */
    val rising: Boolean = false,
    val handsPerLevel: Int = 8,
    /** After this many hands the game ends; 0 = until the last one standing. */
    val handLimit: Int = 0,
    val firstButton: Int = 0,
    /** The game ends if this seat runs out of chips. */
    val stopWhenOut: Int? = null,
    /** After each hand everyone goes back to the starting chips (free games, measurements). */
    val refill: Boolean = false,
) {
    init {
        require(players in 2..MAX_PLAYERS) { "Poker is for 2 to $MAX_PLAYERS players" }
        require(stake >= 2) { "Stake too low" }
        require(startingStack >= stake * 2) { "Not enough chips" }
        require(handsPerLevel >= 1) { "Levels without hands" }
        require(handLimit >= 0) { "Negative hand limit" }
        require(firstButton in 0 until players) { "No such dealer" }
    }

    /** The lowest card of the deck: in Italian poker 11 minus the number of players. */
    val lowestValue: Int get() = if (variant == PokerVariant.ITALIAN) 11 - players else 2

    val cardsEach: Int get() = if (variant == PokerVariant.TEXAS) 2 else 5

    /** The stake of hand [hand], raised a level if due. */
    fun stakeAt(hand: Int): Int {
        if (!rising) return stake
        val level = minOf(hand / handsPerLevel, LEVELS.lastIndex)
        return stake * LEVELS[level]
    }

    companion object {
        /** A full table. */
        const val MAX_PLAYERS = 7

        private val LEVELS = intArrayOf(1, 2, 3, 4, 6, 8, 10, 15, 20, 30)
    }
}

@Serializable
enum class Street {
    /** Texas: preflop. Italian: first round. */
    FIRST,
    FLOP,
    TURN,
    RIVER,

    /** Italian: the card draw. */
    DRAW,

    /** Italian: the round after the draw. */
    SECOND,
}

@Serializable
enum class PokerPhase {
    AWAITING_DEAL,
    BETTING,
    DRAWING,

    /** Italian: the deck is not enough for the draw, discards are reshuffled. */
    AWAITING_RESHUFFLE,
    MATCH_OVER,
}

/** A move already made in this hand, public. */
@Serializable
data class PokerMove(
    val seat: Int,
    val street: Street,
    val kind: MoveKind,
    /** The seat's chips in this round after the move. */
    val to: Int = 0,
    /** The pot before the move. */
    val pot: Int = 0,
    /** Draw: how many cards. */
    val cards: Int = 0,
)

@Serializable
enum class MoveKind { BLIND, FOLD, CHECK, CALL, BET, RAISE, DRAW }

/** A player's habits, derived from what everyone has seen. */
@Serializable
data class SeatStats(
    val hands: Int = 0,
    /** Hands in which they put chips in voluntarily in the first round. */
    val voluntary: Int = 0,
    /** Hands in which they raised (or opened) in the first round. */
    val raisedFirst: Int = 0,
    /** Bets and raises. */
    val aggressive: Int = 0,
    val calls: Int = 0,
    /** Times they folded to a bet after the first round. */
    val foldsLater: Int = 0,
    /** Times they faced a bet after the first round. */
    val facedLater: Int = 0,
    val showdowns: Int = 0,
)

/** An awarded pot. */
@Serializable
data class PotResult(val amount: Int, val winners: List<Int>, val eligible: List<Int>)

@Serializable
data class PokerHandResult(
    val pots: List<PotResult>,
    /** The cards shown (empty if everyone folded). */
    val shown: Map<Int, List<Card>>,
    /** How much each seat won or lost. */
    val delta: List<Int>,
    /** The categories shown, per seat. */
    val categories: Map<Int, HandCategory> = emptyMap(),
    /** The dealer of this hand (the state has already moved to the next one). */
    val button: Int = 0,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class PokerState(
    val config: PokerConfig,
    val phase: PokerPhase = PokerPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val button: Int = config.firstButton,
    val turn: Int = 0,
    val street: Street = Street.FIRST,
    val stacks: List<Int> = List(config.players) { config.startingStack },
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val board: List<Card> = emptyList(),
    val stock: List<Card> = emptyList(),
    /** Folded or changed cards. */
    val muck: List<Card> = emptyList(),
    /** Chips put in during this round. */
    val bets: List<Int> = List(config.players) { 0 },
    /** Chips put in during the whole hand. */
    val committed: List<Int> = List(config.players) { 0 },
    val folded: List<Boolean> = List(config.players) { false },
    val out: List<Boolean> = List(config.players) { false },
    /** Has already acted since the last full raise. */
    val acted: List<Boolean> = List(config.players) { false },
    val currentBet: Int = 0,
    /** Size of the last full bet or raise. */
    val minRaise: Int = config.stake,
    val lastAggressor: Int? = null,
    /** The stake of this hand (big blind or ante). */
    val stake: Int = config.stake,
    /** Italian: chips left over from hands nobody opened. */
    val carried: Int = 0,
    /** Italian: how many times in a row nobody opened. */
    val passedOut: Int = 0,
    val opener: Int? = null,
    /** Italian: how many cards each changed (`null` if not yet). */
    val drawn: List<Int?> = List(config.players) { null },
    /** Italian: the cards each discarded (only they remember them). */
    val discards: List<List<Card>> = List(config.players) { emptyList() },
    /** Italian: the draw waiting for the reshuffle. */
    val pendingDraw: List<CardId> = emptyList(),
    val history: List<PokerMove> = emptyList(),
    val stats: List<SeatStats> = List(config.players) { SeatStats() },
    val lastHand: PokerHandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface PokerAction {
    /** Deal, or reshuffle of the discards during the draw. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : PokerAction

    @Serializable
    @SerialName("fold")
    data class Fold(val seat: Int) : PokerAction

    /** Check, or "pass" before the opening. */
    @Serializable
    @SerialName("check")
    data class Check(val seat: Int) : PokerAction

    @Serializable
    @SerialName("call")
    data class Call(val seat: Int) : PokerAction

    /** Bet, opening or raise: [to] is the seat's total in this round. */
    @Serializable
    @SerialName("raise")
    data class Raise(val seat: Int, val to: Int) : PokerAction

    @Serializable
    @SerialName("draw")
    data class Draw(val seat: Int, val discards: List<CardId>) : PokerAction
}

@Serializable
sealed interface PokerEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val button: Int, val stake: Int) : PokerEvent
    @Serializable
    @SerialName("posted")
    data class Posted(val seat: Int, val amount: Int, val big: Boolean?) : PokerEvent
    @Serializable
    @SerialName("folded")
    data class Folded(val seat: Int) : PokerEvent
    @Serializable
    @SerialName("checked")
    data class Checked(val seat: Int) : PokerEvent
    @Serializable
    @SerialName("called")
    data class Called(val seat: Int, val amount: Int, val allIn: Boolean) : PokerEvent
    @Serializable
    @SerialName("raised")
    data class Raised(val seat: Int, val to: Int, val bet: Boolean, val allIn: Boolean) : PokerEvent
    @Serializable
    @SerialName("board")
    data class Board(val street: Street, val cards: List<Card>) : PokerEvent
    @Serializable
    @SerialName("drew")
    data class Drew(val seat: Int, val count: Int) : PokerEvent
    @Serializable
    @SerialName("reshuffled")
    data object Reshuffled : PokerEvent

    /** Nobody opened: the pot stays for the next hand. */
    @Serializable
    @SerialName("passed-out")
    data class PassedOut(val carried: Int, val requirement: Int) : PokerEvent

    @Serializable
    @SerialName("hand-ended")
    data class HandEnded(val result: PokerHandResult, val stacks: List<Int>) : PokerEvent
    @Serializable
    @SerialName("player-out")
    data class PlayerOut(val seat: Int) : PokerEvent
    @Serializable
    @SerialName("match-ended")
    data class MatchEnded(val winner: Int?, val stacks: List<Int>) : PokerEvent
}

object PokerViolations {
    const val WRONG_PHASE = "poker.wrong-phase"
    const val INVALID_DECK = "poker.invalid-deck"
    const val NOT_YOUR_TURN = "poker.not-your-turn"
    const val CANNOT_CHECK = "poker.cannot-check"
    const val NOTHING_TO_CALL = "poker.nothing-to-call"
    const val BET_TOO_SMALL = "poker.bet-too-small"
    const val BET_TOO_BIG = "poker.bet-too-big"
    const val CANNOT_RAISE = "poker.cannot-raise"
    const val CANNOT_OPEN = "poker.cannot-open"
    const val INVALID_DRAW = "poker.invalid-draw"
}
