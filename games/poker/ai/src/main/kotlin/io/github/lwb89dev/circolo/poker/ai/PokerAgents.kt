package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ai.blueprint.BlueprintPlayer
import io.github.lwb89dev.circolo.poker.ai.table.TablePlayer
import kotlin.random.Random

/** The seven poker levels. The seventh is trained (see `docs/AI_DESIGN.md`). */
object PokerAgents {

    const val LEVELS = 7

    /** Simulations per decision, per level (from the third). */
    private val SAMPLES = intArrayOf(0, 0, 0, 300, 1_200, 2_000, 4_000, 6_000)

    /** Simulations behind the estimates the network of level 7 is shown. */
    private const val NETWORK_SAMPLES = 600

    fun of(level: Int): Agent<PokerObservation, PokerAction> {
        require(level in 1..LEVELS) { "Level must be between 1 and $LEVELS" }
        return Agent { observation, budget, random -> decide(observation, level, budget, random) }
    }

    /** A level with different weights, for the benchmark: `4/respect=0.15/bluff=0.1`. Not part of the app. */
    fun experimental(spec: String): Agent<PokerObservation, PokerAction> {
        val parts = spec.split('/')
        val level = parts[0].toInt()
        val values = parts.drop(1).associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }
        val draw = DrawStyle.of(level)
        val drawStyle = DrawStyle(
            value = values["value"] ?: draw.value,
            bluff = values["bluff"] ?: draw.bluff,
            patBluff = values["patBluff"] ?: draw.patBluff,
            margin = values["margin"] ?: draw.margin,
            open = values["open"] ?: draw.open,
            exploit = values["exploit"] ?: draw.exploit,
        )
        val base = TexasStyle.of(level)
        val style = TexasStyle(
            respect = values["respect"] ?: base.respect,
            bluff = values["bluff"] ?: base.bluff,
            value = values["value"] ?: base.value,
            slowplay = values["slowplay"] ?: base.slowplay,
            semiBluff = values["semiBluff"] ?: base.semiBluff,
        )
        return Agent { observation, budget, random ->
            val samples = budget.iterations(SAMPLES[level].coerceAtLeast(1))
            when (observation.config.variant) {
                PokerVariant.TEXAS -> TexasPlayer(observation, level, random, samples, style).decide()
                PokerVariant.ITALIAN -> DrawPlayer(observation, level, random, samples, drawStyle).decide()
            }
        }
    }

    private fun decide(observation: PokerObservation, level: Int, budget: ThinkingBudget, random: Random): PokerAction {
        require(
            observation.turn == observation.seat &&
                (observation.phase == PokerPhase.BETTING || observation.phase == PokerPhase.DRAWING),
        ) { "it is not this seat's turn" }
        val samples = budget.iterations(SAMPLES[level].coerceAtLeast(1))
        if (level == LEVELS) trained(observation, budget, random)?.let { return it }
        return heuristic(observation, minOf(level, 6), random, samples)
    }

    /**
     * The seventh: the strategy computed for two heads-up, the trained network at larger tables. `null` for what
     * neither covers (the card change of Italian poker, a heads-up line outside the computed game), which is then
     * played as the sixth, with more simulations.
     */
    private fun trained(observation: PokerObservation, budget: ThinkingBudget, random: Random): PokerAction? {
        // The Italian deck depends on how many started: two left of five is not the heads-up game.
        val headsUp = observation.out.count { !it } == 2 &&
            (observation.config.variant == PokerVariant.TEXAS || observation.config.players == 2)
        return if (headsUp) {
            blueprint.decide(observation, random)
        } else {
            table.decide(observation, random, budget.iterations(NETWORK_SAMPLES))
        }
    }

    private val blueprint = BlueprintPlayer()
    private val table = TablePlayer()

    internal fun heuristic(observation: PokerObservation, level: Int, random: Random, samples: Int): PokerAction =
        when (observation.config.variant) {
            PokerVariant.TEXAS -> TexasPlayer(observation, level, random, samples).decide()
            PokerVariant.ITALIAN -> DrawPlayer(observation, level, random, samples).decide()
        }
}
