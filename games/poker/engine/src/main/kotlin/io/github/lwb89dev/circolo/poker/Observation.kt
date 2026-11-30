package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.CardId
import kotlinx.serialization.Serializable

/** Tutto e solo ciò che il posto [seat] può sapere. */
@Serializable
data class PokerObservation(
    val config: PokerConfig,
    val seat: Int,
    val phase: PokerPhase,
    val handIndex: Int,
    val button: Int,
    val turn: Int,
    val street: Street,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val board: List<Card>,
    /** Le proprie carte cambiate: nessun altro le ha. */
    val discarded: List<Card>,
    val stacks: List<Int>,
    val bets: List<Int>,
    val committed: List<Int>,
    val folded: List<Boolean>,
    val out: List<Boolean>,
    val acted: List<Boolean>,
    val currentBet: Int,
    val minRaise: Int,
    val lastAggressor: Int?,
    val stake: Int,
    val carried: Int,
    val passedOut: Int,
    val opener: Int?,
    val drawn: List<Int?>,
    val history: List<PokerMove>,
    val stats: List<SeatStats>,
    val stockSize: Int,
    val lastHand: PokerHandResult?,
    val winner: Int?,
) {
    val pot: Int get() = committed.sum() + carried

    val toCall: Int get() = if (turn == seat) minOf(stacks[seat], currentBet - bets[seat]) else 0

    /** La stessa situazione come stato delle regole, senza ciò che non si vede. */
    fun asState(): PokerState = PokerState(
        config = config,
        phase = phase,
        handIndex = handIndex,
        button = button,
        turn = turn,
        street = street,
        stacks = stacks,
        hands = List(config.players) { if (it == seat) hand else emptyList() },
        board = board,
        stock = List(stockSize) { Card(CardId(-1 - it), CardFace.Joker(0)) },
        bets = bets,
        committed = committed,
        folded = folded,
        out = out,
        acted = acted,
        currentBet = currentBet,
        minRaise = minRaise,
        lastAggressor = lastAggressor,
        stake = stake,
        carried = carried,
        passedOut = passedOut,
        opener = opener,
        drawn = drawn,
        discards = List(config.players) { if (it == seat) discarded else emptyList() },
        history = history,
        stats = stats,
        lastHand = lastHand,
        winner = winner,
    )

    companion object {
        fun of(state: PokerState, seat: Int): PokerObservation = PokerObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            handIndex = state.handIndex,
            button = state.button,
            turn = state.turn,
            street = state.street,
            hand = state.hands[seat],
            handSizes = state.hands.map { it.size },
            board = state.board,
            discarded = state.discards[seat],
            stacks = state.stacks,
            bets = state.bets,
            committed = state.committed,
            folded = state.folded,
            out = state.out,
            acted = state.acted,
            currentBet = state.currentBet,
            minRaise = state.minRaise,
            lastAggressor = state.lastAggressor,
            stake = state.stake,
            carried = state.carried,
            passedOut = state.passedOut,
            opener = state.opener,
            drawn = state.drawn,
            history = state.history,
            stats = state.stats,
            stockSize = state.stock.size,
            lastHand = state.lastHand,
            winner = state.winner,
        )
    }
}
