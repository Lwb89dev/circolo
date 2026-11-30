package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ai.blueprint.BlueprintPlayer
import kotlin.random.Random

/** I sette livelli del poker. Il settimo è addestrato (vedi `docs/AI_DESIGN.md`). */
object PokerAgents {

    const val LEVELS = 7

    /** Simulazioni per decisione, per livello (dal terzo). */
    private val SAMPLES = intArrayOf(0, 0, 0, 300, 1_200, 2_000, 4_000, 6_000)

    fun of(level: Int): Agent<PokerObservation, PokerAction> {
        require(level in 1..LEVELS) { "Livello da 1 a $LEVELS" }
        return Agent { observation, budget, random -> decide(observation, level, budget, random) }
    }

    /**
     * Un livello con pesi diversi, per il benchmark: `4/respect=0.15/bluff=0.1`.
     * Non fa parte dell'app.
     */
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
        ) { "non è il turno di questo posto" }
        val samples = budget.iterations(SAMPLES[level].coerceAtLeast(1))
        // Il settimo: la strategia addestrata uno contro uno; in più di due,
        // il gioco del sesto con più simulazioni.
        if (level == LEVELS) blueprint.decide(observation, random)?.let { return it }
        return heuristic(observation, minOf(level, 6), random, samples)
    }

    private val blueprint = BlueprintPlayer()

    internal fun heuristic(observation: PokerObservation, level: Int, random: Random, samples: Int): PokerAction =
        when (observation.config.variant) {
            PokerVariant.TEXAS -> TexasPlayer(observation, level, random, samples).decide()
            PokerVariant.ITALIAN -> DrawPlayer(observation, level, random, samples).decide()
        }
}
