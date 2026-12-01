package io.github.lwb89dev.circolo.ai

import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

enum class Difficulty(val level: Int) {
    BEGINNER(1),
    CASUAL(2),
    EXPERT(3),
    MASTER(4),
    CHAMPION(5),
    ;

    companion object {
        fun ofLevel(level: Int): Difficulty = entries.first { it.level == level }
    }
}

/**
 * Compute limits for one decision. Simulations are counted (so tests and benchmarks are reproducible); the time limit
 * is only a safety net for slow devices.
 */
class ThinkingBudget(
    /** Multiplies the number of simulations set by the level. */
    val effort: Double = 1.0,
    val maxTimeMillis: Long = 4_000,
    private val cancelled: () -> Boolean = { false },
) {
    fun clock(): BudgetClock = BudgetClock(System.nanoTime() + maxTimeMillis * 1_000_000, cancelled)

    fun iterations(base: Int): Int = (base * effort).toInt().coerceAtLeast(1)
}

/** It is a [CancellationException]: inside coroutines it counts as an ordinary cancellation. */
class SearchCancelled : CancellationException("Search cancelled")

class BudgetClock internal constructor(private val deadline: Long, private val cancelled: () -> Boolean) {
    /** `true` when time is up; throws [SearchCancelled] if the search was cancelled. */
    fun expired(): Boolean {
        if (cancelled()) throw SearchCancelled()
        return System.nanoTime() >= deadline
    }
}

/**
 * An artificial player. It receives **only** the observation of its own seat: the type itself prevents reading other
 * hands or the order of the deck.
 */
fun interface Agent<O : Any, A : Any> {
    fun decide(observation: O, budget: ThinkingBudget, random: Random): A
}
