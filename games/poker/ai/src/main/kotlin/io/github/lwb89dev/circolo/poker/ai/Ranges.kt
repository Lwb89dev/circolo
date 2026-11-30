package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerMove
import io.github.lwb89dev.circolo.poker.SeatStats
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import kotlin.math.exp
import kotlin.random.Random

/** Come gioca un avversario, stimato dalle sue abitudini con un po' di prudenza iniziale. */
internal data class Profile(
    /** Quanto spesso entra in gioco al primo giro. */
    val voluntary: Double,
    /** Quanto spesso rilancia al primo giro. */
    val raising: Double,
    /** Puntate e rilanci per ogni «vedo». */
    val aggression: Double,
    /** Quanto spesso lascia davanti a una puntata dopo il primo giro. */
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

/** Le forze iniziali delle 1326 coppie, come percentile (1 = la migliore). */
internal object Preflop {
    val percentile: FloatArray by lazy {
        // Equità contro una mano a caso, stimata una volta per ogni classe di coppia.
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

/** La forza di ogni coppia sul tavolo di [board]: percentile, con un premio ai progetti. */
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

/** Un progetto di colore o di scala vale quanto un pezzo di categoria. */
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
 * La stima delle carte di un avversario: si parte da tutte e si pesa ogni coppia
 * secondo quanto è probabile che con quella avrebbe fatto le sue mosse.
 */
internal object RangeModel {

    /**
     * @param moves le mosse dell'avversario in questa mano
     * @param boards il tavolo com'era in ogni giro
     * @param known carte che si vedono e lui non può avere
     */
    fun weights(
        moves: List<PokerMove>,
        boards: (Street) -> IntArray,
        percentiles: (Street) -> FloatArray,
        known: Long,
        profile: Profile,
    ): FloatArray {
        val weights = FloatArray(Combos.size) { if (Combos.mask(it) and known != 0L) 0f else 1f }
        // Chi gioca poche mani, quando gioca, ha di meglio.
        val loose = profile.voluntary
        for (move in moves) {
            if (move.kind == MoveKind.BLIND || move.kind == MoveKind.FOLD || move.kind == MoveKind.DRAW) continue
            val strength = if (move.street == Street.FIRST) Preflop.percentile else percentiles(move.street)
            val first = move.street == Street.FIRST
            // La grandezza della puntata rispetto al piatto stringe il range.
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
                        // Le mani fortissime di solito rilanciano.
                        sigmoid((p - (1.0 - share.coerceIn(0.1, 0.9))) * 9) * (1.0 - 0.45 * sigmoid((p - 0.93) * 25)) + 0.03
                    }
                    MoveKind.CHECK -> 1.0 - 0.55 * sigmoid((p - 0.8) * 10)
                    else -> 1.0
                }
                weights[combo] *= likelihood.toFloat()
            }
        }
        // Somme cumulate, pronte per il campionamento.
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
