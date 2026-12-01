package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerState
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasRules

/** The situation seen by the deciding seat, with the moves in a handy form. */
internal class Table(val observation: PokerObservation) {
    val rules = if (observation.config.variant == PokerVariant.TEXAS) TexasRules else ItalianPokerRules
    val state: PokerState = observation.asState()
    val seat = observation.seat
    val players = observation.config.players
    val pot = observation.pot
    val toCall = observation.toCall
    val stack = observation.stacks[seat]
    val blind = observation.stake
    val range: IntRange? = rules.raiseRange(state)

    /** The others still in this hand. */
    val opponents: List<Int> =
        observation.handSizes.indices.filter { it != seat && !observation.folded[it] && !observation.out[it] }

    /** How low the cost of calling is compared with what could be won. */
    val potOdds: Double get() = if (toCall == 0) 0.0 else toCall.toDouble() / (pot + toCall)

    /** Position: 0 = acting first, 1 = last, among those in the hand. */
    val position: Double
        get() {
            val order = (1..players).map { (observation.button + it) % players }
                .filter { !observation.folded[it] && !observation.out[it] }
            val shift = if (observation.street == Street.FIRST && observation.config.variant == PokerVariant.TEXAS) {
                // Before the flop the blinds act last: the big blind is the last.
                order.drop(minOf(2, order.size - 1)) + order.take(minOf(2, order.size - 1))
            } else {
                order
            }
            return if (shift.size <= 1) 1.0 else shift.indexOf(seat).toDouble() / (shift.size - 1)
        }

    /** How many raises have been seen this round (bet included). */
    val raisesThisStreet: Int
        get() = observation.history.count {
            it.street == observation.street &&
                (it.kind == io.github.lwb89dev.circolo.poker.MoveKind.RAISE || it.kind == io.github.lwb89dev.circolo.poker.MoveKind.BET)
        }

    fun fold(): PokerAction = if (observation.bets[seat] >= observation.currentBet) PokerAction.Check(seat) else PokerAction.Fold(seat)

    fun call(): PokerAction = if (observation.bets[seat] >= observation.currentBet) PokerAction.Check(seat) else PokerAction.Call(seat)

    /** Bets or raises about [fraction] of the pot (after calling); if not possible, calls. */
    fun raise(fraction: Double): PokerAction {
        val allowed = range ?: return call()
        val full = pot + (observation.currentBet - observation.bets[seat])
        val to = observation.currentBet + (full * fraction).toInt()
        return PokerAction.Raise(seat, to.coerceIn(allowed.first, allowed.last))
    }

    /** Raises up to [bigBlinds] big blinds in total. */
    fun raiseTo(total: Int): PokerAction {
        val allowed = range ?: return call()
        return PokerAction.Raise(seat, total.coerceIn(allowed.first, allowed.last))
    }

    fun allIn(): PokerAction = range?.let { PokerAction.Raise(seat, it.last) } ?: call()
}
