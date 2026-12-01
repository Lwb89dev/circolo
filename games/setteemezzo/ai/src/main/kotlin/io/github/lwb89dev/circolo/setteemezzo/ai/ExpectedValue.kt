package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.setteemezzo.SeatStatus
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteValues

/**
 * Expected value, in game points, of standing or drawing.
 *
 * @param depth how many draws ahead are considered
 * @param standAt threshold used to model the banker
 */
internal class ExpectedValue(
    private val observation: SetteObservation,
    private val depth: Int,
    standAt: Int,
    private val clock: BudgetClock,
) {
    private val matta = observation.config.matta
    private val unseen = Composition.of(observation.unseen(), matta)
    private val own = Total.of(observation.own, matta)
    private val banker = BankerModel(standAt)
    private val memo = HashMap<Pair<Total, Long>, Double>()

    /** `(stand, draw)` for whoever must decide now. */
    fun evaluate(): Pair<Double, Double> =
        if (observation.isBanker) {
            val punters = punterStrengths()
            bankerStand(own, punters) to bankerHit(own, unseen, punters, depth)
        } else {
            punterStand(own, unseen) to punterHit(own, unseen, depth)
        }

    // --- Player against the banker -------------------------------------------

    private fun punterStand(hand: Total, remaining: Composition): Double {
        clock.expired()
        // The banker's face-down card is one of the unknown ones: start from an empty hand.
        val outcomes = banker.outcomes(Total(), remaining)
        val stake = if (hand.reale) 2.0 else 1.0
        var value = 0.0
        outcomes.forEachIndexed { strength, p ->
            val wins = strength == 0 || hand.strength > strength
            value += p * if (wins) stake else -1.0
        }
        return value
    }

    private fun punterHit(hand: Total, remaining: Composition, left: Int): Double {
        var value = 0.0
        remaining.forEach { kind, p ->
            val next = hand.plus(kind)
            val rest = remaining.without(kind)
            value += p * when {
                next.busted -> -1.0
                next.value == SetteValues.TARGET || left <= 1 -> punterStand(next, rest)
                else -> memo.getOrPut(next to rest.key()) { maxOf(punterStand(next, rest), punterHit(next, rest, left - 1)) }
            }
        }
        return value
    }

    // --- Banker against the players ------------------------------------------

    /** Distribution of the strength of each player who has not gone bust (index = strength). */
    private fun punterStrengths(): List<DoubleArray> = observation.seats.indices
        .filter { it != observation.banker && observation.seats[it].status != SeatStatus.BUSTED }
        .map { seat ->
            val hand = observation.seats[seat]
            val distribution = DoubleArray(SetteValues.TARGET + 2)
            val hidden = hand.hidden
            if (hidden != null) {
                distribution[Total.of(hand.visible, matta).strength] = 1.0
            } else {
                val open = Total.of(hand.open, matta)
                var weight = 0.0
                unseen.forEach { kind, p ->
                    val total = open.plus(kind)
                    // Whoever is still in has not gone bust; whoever stands is usually not low.
                    if (!total.busted && total.value != SetteValues.TARGET) {
                        val w = p * plausibleStand(total.value)
                        distribution[total.strength] += w
                        weight += w
                    }
                }
                if (weight > 0) for (i in distribution.indices) distribution[i] /= weight
            }
            distribution
        }

    // Weights tuned with the benchmark: whoever stands rarely has less than four or five points.
    private fun plausibleStand(value: Int): Double = when {
        value >= 10 -> 1.0
        value >= 8 -> 0.3
        value >= 6 -> 0.05
        else -> 0.01
    }

    private fun bankerStand(hand: Total, punters: List<DoubleArray>): Double {
        var value = 0.0
        for (distribution in punters) {
            distribution.forEachIndexed { strength, p ->
                if (p > 0) {
                    val stake = if (strength == SetteValues.TARGET + 1) 2.0 else 1.0
                    value += p * if (hand.strength >= strength) 1.0 else -stake
                }
            }
        }
        return value
    }

    private fun bankerHit(hand: Total, remaining: Composition, punters: List<DoubleArray>, left: Int): Double {
        clock.expired()
        // If the banker goes bust, everyone still in wins.
        val bust = -punters.sumOf { d -> d.indices.sumOf { s -> d[s] * if (s == SetteValues.TARGET + 1) 2.0 else 1.0 } }
        var value = 0.0
        remaining.forEach { kind, p ->
            val next = hand.plus(kind)
            val rest = remaining.without(kind)
            value += p * when {
                next.busted -> bust
                next.value == SetteValues.TARGET || left <= 1 -> bankerStand(next, punters)
                else -> memo.getOrPut(next to rest.key()) {
                    maxOf(bankerStand(next, punters), bankerHit(next, rest, punters, left - 1))
                }
            }
        }
        return value
    }
}
