package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.ai.SearchModel
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaPhase
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ScopaState
import io.github.lwb89dev.circolo.scopa.ScopaValues
import kotlin.random.Random

/** Le simulazioni passano dalle stesse regole della partita vera. */
internal fun ScopaState.play(action: ScopaAction.Play): ScopaState =
    when (val outcome = ScopaRules.apply(this, action)) {
        is Outcome.Accepted -> outcome.state
        is Outcome.Rejected -> error("mossa illegale in simulazione: ${outcome.violation.code}")
    }

internal fun ScopaState.plays(): List<ScopaAction.Play> =
    ScopaRules.legalPlays(turn, hands[turn], table)

/**
 * Utilità di una smazzata conclusa: differenza di punti, con un premio forte se
 * quella smazzata chiude la partita (così il rischio dipende dal punteggio).
 */
internal fun ScopaState.utility(team: Int): Double {
    val score = requireNotNull(lastRound)
    var value = (score.teams[team].points - score.teams[1 - team].points).toDouble()
    winner?.let { value += if (it == team) MATCH_BONUS else -MATCH_BONUS }
    return value
}

private const val MATCH_BONUS = 4.0

/** Politica di simulazione: guarda solo la mano di chi muove e il tavolo. */
internal object Playout {

    fun run(start: ScopaState, random: Random, careful: Boolean): ScopaState {
        var state = start
        while (state.phase == ScopaPhase.PLAYING) {
            state = state.play(choose(state, state.plays(), random, careful))
        }
        return state
    }

    fun choose(state: ScopaState, plays: List<ScopaAction.Play>, random: Random, careful: Boolean): ScopaAction.Play {
        if (plays.size == 1) return plays[0]
        val hand = state.hands[state.turn]
        val table = state.table
        val lastPlay = state.stock.isEmpty() && state.hands.sumOf { it.size } == 1
        val position = if (careful) TeamPosition.of(state.captured[state.config.teamOf(state.turn)]) else null
        var best = plays[0]
        var bestScore = Double.NEGATIVE_INFINITY
        for (play in plays) {
            val card = hand.first { it.id == play.card }
            val take: List<Card> = if (play.take.isEmpty()) emptyList() else table.filter { it.id in play.take }
            val sweep = !lastPlay && take.isNotEmpty() && take.size == table.size
            var score = Heuristics.captureValue(card, take, sweep, position)
            val after = Heuristics.tableAfter(table, card, take)
            if (after.isNotEmpty()) {
                val sum = after.sumOf { ScopaValues.capture(it) }
                if (sum <= 10) score -= if (careful) 0.35 else 0.2
                if (careful && after.any(ScopaValues::isSettebello)) score -= 0.5
            }
            if (take.isEmpty()) score -= Heuristics.naiveValue(listOf(card)) * 0.4
            score += random.nextDouble() * 0.15
            if (score > bestScore) {
                bestScore = score
                best = play
            }
        }
        return best
    }
}

/**
 * Finale a carte note: quando il mazzo è finito e il mondo è fissato, si esplora
 * tutto l'albero (alfa-beta) invece di stimare.
 */
internal object EndgameSolver {

    fun value(state: ScopaState, team: Int, alpha: Double = -INFINITY, beta: Double = INFINITY): Double {
        if (state.phase != ScopaPhase.PLAYING) return state.utility(team)
        val maximizing = state.config.teamOf(state.turn) == team
        var low = alpha
        var high = beta
        var best = if (maximizing) -INFINITY else INFINITY
        for (play in state.plays()) {
            val child = value(state.play(play), team, low, high)
            if (maximizing) {
                best = maxOf(best, child)
                low = maxOf(low, best)
            } else {
                best = minOf(best, child)
                high = minOf(high, best)
            }
            if (low >= high) break
        }
        return best
    }

    private const val INFINITY = 1_000.0
}

/** Adattatore per la ricerca IS-MCTS generica. */
internal class ScopaSearchModel : SearchModel<ScopaState, ScopaAction.Play> {
    override fun player(state: ScopaState): Int = if (state.phase == ScopaPhase.PLAYING) state.turn else -1

    override fun actions(state: ScopaState): List<ScopaAction.Play> = state.plays()

    override fun next(state: ScopaState, action: ScopaAction.Play): ScopaState = state.play(action)

    override fun reward(state: ScopaState, seat: Int): Double =
        ((state.utility(state.config.teamOf(seat)) + 10.0) / 20.0).coerceIn(0.0, 1.0)

    override fun rollout(state: ScopaState, actions: List<ScopaAction.Play>, random: Random): ScopaAction.Play =
        Playout.choose(state, actions, random, careful = true)
}
