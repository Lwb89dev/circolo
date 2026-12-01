package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaValues
import kotlin.random.Random

/** A play with the cards already resolved. */
internal data class Candidate(
    val action: ScopaAction.Play,
    val card: Card,
    val take: List<Card>,
) {
    fun sweeps(table: List<Card>, lastPlay: Boolean): Boolean =
        !lastPlay && take.isNotEmpty() && take.size == table.size
}

internal fun ScopaObservation.candidates(): List<Candidate> {
    val byId = (hand + table).associateBy { it.id }
    return legalPlays().map { play ->
        Candidate(play, byId.getValue(play.card), play.take.map { byId.getValue(it) })
    }
}

internal val ScopaObservation.isLastPlayOfRound: Boolean
    get() = stockSize == 0 && handSizes.sum() == 1

/** Level 1: captures when it happens, does not look at what it leaves. */
internal class BeginnerAgent : Agent<ScopaObservation, ScopaAction.Play> {
    override fun decide(observation: ScopaObservation, budget: ThinkingBudget, random: Random): ScopaAction.Play {
        val candidates = observation.candidates()
        val captures = candidates.filter { it.take.isNotEmpty() }
        val pool = if (captures.isNotEmpty() && random.nextDouble() < 0.7) captures else candidates
        return pool[random.nextInt(pool.size)].action
    }
}

/**
 * Level 2: picks the richest capture and holds on to coins and sevens. It does not count the cards gone; it fears the
 * scopa only "by eye".
 */
internal class CasualAgent : Agent<ScopaObservation, ScopaAction.Play> {
    override fun decide(observation: ScopaObservation, budget: ThinkingBudget, random: Random): ScopaAction.Play {
        val table = observation.table
        return observation.candidates().maxBy { candidate ->
            val sweep = candidate.sweeps(table, observation.isLastPlayOfRound)
            var score = Heuristics.captureValue(candidate.card, candidate.take, sweep, null)
            val after = Heuristics.tableAfter(table, candidate.card, candidate.take)
            if (candidate.take.isEmpty()) score -= Heuristics.naiveValue(listOf(candidate.card)) * 0.6
            if (after.isNotEmpty() && after.sumOf { ScopaValues.capture(it) } <= 10) score -= 0.25
            score + random.nextDouble() * 0.12
        }.action
    }
}

/**
 * Level 3: counts cards, knows which categories are still open and measures what the opponent can do with the table
 * it leaves.
 */
internal class ExpertAgent : Agent<ScopaObservation, ScopaAction.Play> {
    override fun decide(observation: ScopaObservation, budget: ThinkingBudget, random: Random): ScopaAction.Play {
        val knowledge = Knowledge(observation)
        return observation.candidates().maxBy { score(knowledge, it) }.action
    }

    fun score(knowledge: Knowledge, candidate: Candidate): Double {
        val observation = knowledge.observation
        val table = observation.table
        val mine = knowledge.position(observation.team)
        val theirs = knowledge.position(1 - observation.team)
        val sweep = candidate.sweeps(table, observation.isLastPlayOfRound)
        val gain = Heuristics.captureValue(candidate.card, candidate.take, sweep, mine)
        val after = Heuristics.tableAfter(table, candidate.card, candidate.take)
        val opponent = observation.config.nextSeat(observation.seat)
        val risk = Heuristics.exposure(after, { knowledge.chanceOfHolding(opponent, it) }, theirs)
        // Cards left on the table at the end of a hand go to whoever captured last.
        val lastCapture = if (observation.stockSize == 0 && candidate.take.isNotEmpty()) 0.15 else 0.0
        // All else being equal, better to play the less valuable card.
        val thrift = if (candidate.take.isEmpty()) Heuristics.naiveValue(listOf(candidate.card)) * 0.3 else 0.0
        return gain - 0.9 * risk + lastCapture - thrift
    }
}
