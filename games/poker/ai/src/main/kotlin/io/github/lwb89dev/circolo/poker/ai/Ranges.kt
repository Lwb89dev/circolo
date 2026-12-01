package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerMove
import io.github.lwb89dev.circolo.poker.SeatStats
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import kotlin.math.exp
import kotlin.random.Random

/** How an opponent plays, estimated from their habits with some initial caution. */
internal data class Profile(
    /** How often they enter the pot in the first round. */
    val voluntary: Double,
    /** How often they raise in the first round. */
    val raising: Double,
    /** Bets and raises per call. */
    val aggression: Double,
    /** How often they fold to a bet after the first round. */
    val folding: Double,
) {
    companion object {
        val AVERAGE = Profile(voluntary = 0.45, raising = 0.2, aggression = 1.0, folding = 0.4)

        fun of(stats: SeatStats): Profile = Profile(
            voluntary = (stats.voluntary + 0.45 * 8) / (stats.hands + 8),
            raising = (stats.raisedFirst + 0.2 * 8) / (stats.hands + 8),
            aggression = (stats.aggressive + 4.0) / (stats.calls + 4.0),
            folding = (stats.foldsLater + 0.4 * 6) / (stats.facedLater + 6),
        )
    }
}

private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x))

/** Starting strengths of the 1326 pairs, as percentiles (1 = the best). */
internal object Preflop {
    val percentile: FloatArray by lazy {
        // Equity against a random hand, estimated once per class of pair.
        val cache = HashMap<Int, Double>()
        val random = Random(40)
        val strength = DoubleArray(Combos.size) { combo ->
            val a = Combos.first[combo]
            val b = Combos.second[combo]
            val high = maxOf(a shr 2, b shr 2)
            val low = minOf(a shr 2, b shr 2)
            val suited = (a and 3) == (b and 3)
            cache.getOrPut(high * 100 + low * 2 + if (suited) 1 else 0) {
                Equity.texas(intArrayOf(a, b), IntArray(0), listOf(null), 1_200, random)
            }
        }
        percentiles(strength)
    }

    private fun percentiles(values: DoubleArray): FloatArray {
        val order = values.indices.sortedBy { values[it] }
        val result = FloatArray(values.size)
        order.forEachIndexed { rank, index -> result[index] = (rank + 0.5f) / values.size }
        return result
    }
}

/** Strength of each pair on the board [board]: percentile, with a bonus for draws. */
internal fun boardPercentiles(board: IntArray): FloatArray {
    val used = maskOf(board)
    val strength = FloatArray(Combos.size) { -1f }
    val seven = IntArray(2 + board.size)
    board.copyInto(seven, 2)
    for (combo in 0 until Combos.size) {
        if (Combos.mask(combo) and used != 0L) continue
        seven[0] = Combos.first[combo]
        seven[1] = Combos.second[combo]
        var value = TexasEvaluator.evaluate(seven).toFloat()
        if (board.size < 5) value += draws(seven) * (1 shl 20)
        strength[combo] = value
    }
    val order = (0 until Combos.size).filter { strength[it] >= 0 }.sortedBy { strength[it] }
    val result = FloatArray(Combos.size)
    order.forEachIndexed { rank, combo -> result[combo] = (rank + 0.5f) / order.size }
    return result
}

/** A flush or straight draw is worth part of a category. */
private fun draws(codes: IntArray): Float {
    val suits = IntArray(4)
    var values = 0
    codes.forEach {
        suits[it and 3]++
        values = values or (1 shl (it shr 2))
    }
    var bonus = 0f
    if (suits.any { it == 4 }) bonus += 0.9f
    if (values and (1 shl 14) != 0) values = values or 2
    for (low in 1..10) {
        val window = Integer.bitCount(values and (0x1F shl low))
        if (window == 4) {
            bonus += 0.6f
            break
        }
    }
    return bonus
}

/**
 * The estimate of an opponent's cards: start from all of them and weigh each pair by how likely they would have made
 * those moves with it.
 */
internal object RangeModel {

    /**
     * @param moves the opponent's moves in this hand
     * @param boards the board as it was in each round
     * @param known cards that are visible and they cannot have
     */
    fun weights(
        moves: List<PokerMove>,
        boards: (Street) -> IntArray,
        percentiles: (Street) -> FloatArray,
        known: Long,
        profile: Profile,
    ): FloatArray {
        val weights = FloatArray(Combos.size) { if (Combos.mask(it) and known != 0L) 0f else 1f }
        // Whoever plays few hands has better ones when they do.
        val loose = profile.voluntary
        for (move in moves) {
            if (move.kind == MoveKind.BLIND || move.kind == MoveKind.FOLD || move.kind == MoveKind.DRAW) continue
            val strength = if (move.street == Street.FIRST) Preflop.percentile else percentiles(move.street)
            val first = move.street == Street.FIRST
            // The size of the bet relative to the pot narrows the range.
            val size = if (move.pot > 0) (move.to.toDouble() / move.pot).coerceAtMost(2.0) else 0.5
            for (combo in 0 until Combos.size) {
                if (weights[combo] == 0f) continue
                val p = strength[combo].toDouble()
                val likelihood = when (move.kind) {
                    MoveKind.BET, MoveKind.RAISE -> {
                        val share = if (first) profile.raising else 0.22 + 0.1 * profile.aggression - 0.08 * size
                        0.06 + sigmoid((p - (1.0 - share.coerceIn(0.05, 0.7))) * 12)
                    }
                    MoveKind.CALL -> {
                        val share = if (first) loose else (1.0 - profile.folding) - 0.12 * size
                        // Very strong hands usually raise.
                        sigmoid((p - (1.0 - share.coerceIn(0.1, 0.9))) * 9) * (1.0 - 0.45 * sigmoid((p - 0.93) * 25)) + 0.03
                    }
                    MoveKind.CHECK -> 1.0 - 0.55 * sigmoid((p - 0.8) * 10)
                    else -> 1.0
                }
                weights[combo] *= likelihood.toFloat()
            }
        }
        // Cumulative sums, ready for sampling.
        var total = 0f
        for (combo in 0 until Combos.size) {
            total += weights[combo]
            weights[combo] = total
        }
        if (total <= 0f) {
            var uniform = 0f
            for (combo in 0 until Combos.size) {
                if (Combos.mask(combo) and known == 0L) uniform += 1f
                weights[combo] = uniform
            }
        }
        return weights
    }
}
