package io.github.lwb89dev.circolo.poker.ai.blueprint

import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ai.Table
import io.github.lwb89dev.circolo.poker.encode
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

/**
 * Plays according to the trained strategy when the situation is the one it was trained for: heads-up. Otherwise
 * returns `null`.
 */
class BlueprintPlayer(private val choose: (PokerVariant, Int) -> Blueprint? = Blueprint::bundled) {

    fun decide(observation: PokerObservation, random: Random): PokerAction? {
        val seats = observation.out.indices.filter { !observation.out[it] }
        if (seats.size != 2 || observation.seat !in seats) return null
        // The Italian poker deck changes with the number of players: the two-player strategy only applies to games
        // that started with two.
        if (observation.config.variant == PokerVariant.ITALIAN && observation.config.players != 2) return null
        val other = seats.first { it != observation.seat }
        val effective = seats.minOf { observation.stacks[it] + observation.committed[it] } / observation.stake
        // The closest trained depth; if missing, the other one.
        val blueprint = Blueprint.STACKS.sortedBy { abs(ln(it.toDouble()) - ln(effective.coerceAtLeast(1).toDouble())) }
            .firstNotNullOfOrNull { choose(observation.config.variant, it) } ?: return null
        val game = blueprint.game
        val me = if (observation.seat == observation.button) 0 else 1
        val node = walk(game, observation, mapOf(observation.seat to me, other to 1 - me)) ?: return null
        val spot = game.nodes[node]
        if (spot.player != me) return null
        return act(blueprint, node, observation, random)
    }

    /** The abstract node matching the moves seen so far. */
    private fun walk(game: AbstractGame, observation: PokerObservation, abstract: Map<Int, Int>): Int? {
        var node = game.root
        // How much each has put in during the current round, to measure the bets.
        val bets = HashMap<Int, Int>()
        var street = observation.history.firstOrNull()?.street
        for (move in observation.history) {
            if (move.street != street) {
                bets.clear()
                street = move.street
            }
            if (move.kind == MoveKind.BLIND) {
                bets[move.seat] = move.to
                continue
            }
            val spot = game.nodes[node]
            if (spot.player < 0 || spot.player != abstract[move.seat]) return null
            val chosen = when (move.kind) {
                MoveKind.FOLD -> Move.FOLD
                MoveKind.CHECK, MoveKind.CALL -> Move.CALL
                MoveKind.DRAW -> Move.DRAW + move.cards
                MoveKind.BET, MoveKind.RAISE -> {
                    val current = bets.values.maxOrNull() ?: 0
                    val toCall = current - (bets[move.seat] ?: 0)
                    val fraction = (move.to - current).toDouble() / (move.pot + toCall).coerceAtLeast(1)
                    closestRaise(game, node, fraction) ?: return null
                }
                MoveKind.BLIND -> continue
            }
            if (move.kind != MoveKind.DRAW && move.kind != MoveKind.FOLD) bets[move.seat] = move.to
            val index = spot.moves.indexOf(chosen)
            if (index < 0) return null
            node = spot.children[index]
        }
        return node
    }

    /** The abstract bet closest (in proportion) to the one seen. */
    private fun closestRaise(game: AbstractGame, node: Int, fraction: Double): Int? {
        val spot = game.nodes[node]
        val mine = if (spot.player == 0) spot.paid0 else spot.paid1
        val toCall = abs(spot.paid0 - spot.paid1)
        val pot = spot.paid0 + spot.paid1 + toCall
        return spot.moves.indices
            .filter { spot.moves[it] >= Move.HALF && spot.moves[it] < Move.DRAW }
            .minByOrNull { index ->
                val child = game.nodes[spot.children[index]]
                val after = if (spot.player == 0) child.paid0 else child.paid1
                val offered = ((after - mine - toCall) / pot).coerceAtLeast(0.01f)
                abs(ln(offered.toDouble()) - ln(fraction.coerceAtLeast(0.01)))
            }
            ?.let { spot.moves[it] }
    }

    private fun bucket(blueprint: Blueprint, node: Int, observation: PokerObservation): Int {
        val hand = observation.hand.map(::encode).toIntArray()
        val street = blueprint.game.nodes[node].street
        if (observation.config.variant == PokerVariant.ITALIAN) {
            val evaluator = ItalianEvaluator(observation.config.lowestValue)
            return if (street == 2) Buckets.afterDraw(hand, evaluator) else Buckets.beforeDraw(hand, evaluator)
        }
        val board = observation.board.map(::encode).toIntArray()
        return when (street) {
            0 -> Buckets.preflop(hand[0], hand[1])
            1 -> Buckets.draws(hand[0], hand[1], board, 3)
            2 -> Buckets.draws(hand[0], hand[1], board, 4)
            else -> Buckets.river(hand[0], hand[1], board)
        }
    }

    private fun act(blueprint: Blueprint, node: Int, observation: PokerObservation, random: Random): PokerAction? {
        val probabilities = blueprint.probabilities(node, bucket(blueprint, node, observation)) ?: return null
        val moves = blueprint.game.nodes[node].moves
        val table = Table(observation)
        if (observation.phase == PokerPhase.DRAWING) {
            val move = sample(moves, probabilities, random) { it >= Move.DRAW } ?: return null
            val discards = Buckets.discards(observation.hand.map(::encode).toIntArray(), move - Move.DRAW).toSet()
            return PokerAction.Draw(observation.seat, observation.hand.filter { encode(it) in discards }.map { it.id })
        }
        // Moves that cannot be made here (for example opening without the requirement) drop out of the draw.
        val canRaise = table.range != null
        val move = sample(moves, probabilities, random) { move ->
            when (move) {
                Move.FOLD -> table.toCall > 0
                Move.CALL -> true
                else -> canRaise
            }
            // If the strategy only wanted forbidden moves (the requirement went up), call or pass.
        } ?: Move.CALL
        return when (move) {
            Move.FOLD -> table.fold()
            Move.CALL -> table.call()
            Move.HALF -> table.raise(0.5)
            Move.POT -> table.raise(1.0)
            else -> table.allIn()
        }
    }

    private fun sample(
        moves: IntArray,
        probabilities: FloatArray,
        random: Random,
        allowed: (Int) -> Boolean,
    ): Int? {
        // Very rare moves are training noise: they are cut, in proportion to those that can be made here.
        val mass = moves.indices.sumOf { if (allowed(moves[it])) probabilities[it].toDouble() else 0.0 }.toFloat()
        if (mass <= 0f) return null
        val weights = FloatArray(moves.size) {
            if (allowed(moves[it]) && probabilities[it] >= 0.03f * mass) probabilities[it] else 0f
        }
        val total = weights.sum()
        var target = random.nextFloat() * total
        for (i in moves.indices) {
            target -= weights[i]
            if (target <= 0f && weights[i] > 0f) return moves[i]
        }
        return moves[weights.indices.last { weights[it] > 0f }]
    }
}
