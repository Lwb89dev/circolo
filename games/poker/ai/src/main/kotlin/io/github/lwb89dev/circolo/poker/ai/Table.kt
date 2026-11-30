package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerState
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasRules

/** La situazione vista dal posto che decide, con le mosse in forma comoda. */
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

    /** Gli altri ancora in gioco in questa mano. */
    val opponents: List<Int> =
        observation.handSizes.indices.filter { it != seat && !observation.folded[it] && !observation.out[it] }

    /** Quanto è in basso il costo del vedere rispetto a ciò che si vincerebbe. */
    val potOdds: Double get() = if (toCall == 0) 0.0 else toCall.toDouble() / (pot + toCall)

    /** La posizione: 0 = si parla per primi, 1 = per ultimi, tra chi è in gioco. */
    val position: Double
        get() {
            val order = (1..players).map { (observation.button + it) % players }
                .filter { !observation.folded[it] && !observation.out[it] }
            val shift = if (observation.street == Street.FIRST && observation.config.variant == PokerVariant.TEXAS) {
                // Prima del flop si parla dopo i bui: il grande buio è l'ultimo.
                order.drop(minOf(2, order.size - 1)) + order.take(minOf(2, order.size - 1))
            } else {
                order
            }
            return if (shift.size <= 1) 1.0 else shift.indexOf(seat).toDouble() / (shift.size - 1)
        }

    /** Quanti rilanci si sono visti in questo giro (puntata compresa). */
    val raisesThisStreet: Int
        get() = observation.history.count {
            it.street == observation.street &&
                (it.kind == io.github.lwb89dev.circolo.poker.MoveKind.RAISE || it.kind == io.github.lwb89dev.circolo.poker.MoveKind.BET)
        }

    fun fold(): PokerAction = if (observation.bets[seat] >= observation.currentBet) PokerAction.Check(seat) else PokerAction.Fold(seat)

    fun call(): PokerAction = if (observation.bets[seat] >= observation.currentBet) PokerAction.Check(seat) else PokerAction.Call(seat)

    /** Punta o rilancia a circa [fraction] del piatto (dopo aver visto); se non si può, vede. */
    fun raise(fraction: Double): PokerAction {
        val allowed = range ?: return call()
        val full = pot + (observation.currentBet - observation.bets[seat])
        val to = observation.currentBet + (full * fraction).toInt()
        return PokerAction.Raise(seat, to.coerceIn(allowed.first, allowed.last))
    }

    /** Rilancia fino a [bigBlinds] grandi bui in totale. */
    fun raiseTo(total: Int): PokerAction {
        val allowed = range ?: return call()
        return PokerAction.Raise(seat, total.coerceIn(allowed.first, allowed.last))
    }

    fun allIn(): PokerAction = range?.let { PokerAction.Raise(seat, it.last) } ?: call()
}
