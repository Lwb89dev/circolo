package io.github.lwb89dev.circolo.ai

import kotlin.random.Random

/**
 * A game with **known** cards: a world hypothesised by the search from the observation. It is never the true state of
 * the game.
 */
interface WorldModel<S, A> {
    /** Seat to move, or -1 if the deal is over. */
    fun player(state: S): Int

    fun actions(state: S): List<A>

    fun next(state: S, action: A): S

    /** Result of a finished deal from the point of view of [seat]: higher is better. */
    fun value(state: S, seat: Int): Double

    fun sameSide(a: Int, b: Int): Boolean

    /** The move of the playout policy, which only looks at the mover's hand. */
    fun policy(state: S, random: Random): A
}

/**
 * Monte Carlo over compatible worlds: every candidate move is tried in the same worlds (common random numbers) and
 * the one with the best average result is chosen.
 */
object MonteCarlo {

    /**
     * @param candidates moves to compare, not empty
     * @param worlds simulated worlds, if time allows
     * @param sample builds a world compatible with what [seat] knows
     * @param exact `true` if in that world it is worth exploring the whole tree
     * @param prior bonus given to each candidate (same scale as the values)
     */
    fun <S, A> choose(
        model: WorldModel<S, A>,
        seat: Int,
        candidates: List<A>,
        worlds: Int,
        sample: (Random) -> S,
        clock: BudgetClock,
        random: Random,
        exact: (S) -> Boolean = { false },
        prior: (A) -> Double = { 0.0 },
    ): A {
        require(candidates.isNotEmpty()) { "no move to choose from" }
        if (candidates.size == 1) return candidates[0]
        val priors = DoubleArray(candidates.size) { prior(candidates[it]) }
        val sums = DoubleArray(candidates.size)
        var done = 0
        while (done < worlds && !(done > 0 && clock.expired())) {
            val world = sample(random)
            val seed = random.nextLong()
            val solve = exact(world)
            candidates.forEachIndexed { index, candidate ->
                val next = model.next(world, candidate)
                sums[index] += if (solve) {
                    solve(model, next, seat)
                } else {
                    playOut(model, next, seat, Random(seed))
                }
            }
            done++
        }
        return candidates[candidates.indices.maxBy { sums[it] / done + priors[it] }]
    }

    fun <S, A> playOut(model: WorldModel<S, A>, start: S, seat: Int, random: Random): Double {
        var state = start
        while (model.player(state) >= 0) state = model.next(state, model.policy(state, random))
        return model.value(state, seat)
    }

    /** Alpha-beta to the end: exact for the given world. Whoever is on [seat]'s side maximises. */
    fun <S, A> solve(
        model: WorldModel<S, A>,
        state: S,
        seat: Int,
        alpha: Double = Double.NEGATIVE_INFINITY,
        beta: Double = Double.POSITIVE_INFINITY,
    ): Double {
        val player = model.player(state)
        if (player < 0) return model.value(state, seat)
        val maximizing = model.sameSide(player, seat)
        var low = alpha
        var high = beta
        var best = if (maximizing) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
        for (action in model.actions(state)) {
            val child = solve(model, model.next(state, action), seat, low, high)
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
}
