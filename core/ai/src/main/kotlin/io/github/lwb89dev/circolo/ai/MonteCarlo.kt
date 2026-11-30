package io.github.lwb89dev.circolo.ai

import kotlin.random.Random

/**
 * Un gioco a carte **note**: un mondo ipotizzato dalla ricerca a partire
 * dall'osservazione. Non è mai lo stato vero della partita.
 */
interface WorldModel<S, A> {
    /** Posto di turno, o -1 se la smazzata è finita. */
    fun player(state: S): Int

    fun actions(state: S): List<A>

    fun next(state: S, action: A): S

    /** Esito a smazzata conclusa, dal punto di vista di [seat]: più alto è meglio. */
    fun value(state: S, seat: Int): Double

    fun sameSide(a: Int, b: Int): Boolean

    /** La mossa della politica di simulazione, che guarda solo la mano di chi muove. */
    fun policy(state: S, random: Random): A
}

/**
 * Monte Carlo su mondi compatibili: ogni mossa candidata è provata negli stessi
 * mondi (numeri casuali comuni) e si sceglie quella con l'esito medio migliore.
 */
object MonteCarlo {

    /**
     * @param candidates mosse da confrontare, non vuote
     * @param worlds mondi simulati, se il tempo basta
     * @param sample costruisce un mondo compatibile con ciò che [seat] sa
     * @param exact `true` se in quel mondo conviene esplorare tutto l'albero
     * @param prior vantaggio assegnato a ciascuna candidata (stessa scala dei valori)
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
        require(candidates.isNotEmpty()) { "nessuna mossa tra cui scegliere" }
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

    /** Alfa-beta fino in fondo: esatto per il mondo dato. Chi è dalla parte di [seat] massimizza. */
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
