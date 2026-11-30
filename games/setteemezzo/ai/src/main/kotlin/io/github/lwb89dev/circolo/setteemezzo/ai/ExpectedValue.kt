package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.setteemezzo.SeatStatus
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteValues

/**
 * Valore atteso, in punti di partita, di fermarsi o di pescare.
 *
 * @param depth quante pescate in avanti si considerano
 * @param standAt soglia con cui si modella il banco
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

    /** `(fermarsi, pescare)` per chi deve decidere adesso. */
    fun evaluate(): Pair<Double, Double> =
        if (observation.isBanker) {
            val punters = punterStrengths()
            bankerStand(own, punters) to bankerHit(own, unseen, punters, depth)
        } else {
            punterStand(own, unseen) to punterHit(own, unseen, depth)
        }

    // --- Giocatore contro il banco ------------------------------------------

    private fun punterStand(hand: Total, remaining: Composition): Double {
        clock.expired()
        // La carta coperta del banco è una delle ignote: si parte da una mano vuota.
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

    // --- Banco contro i giocatori --------------------------------------------

    /** Distribuzione della forza di ogni giocatore non sballato (indice = forza). */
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
                    // Chi è rimasto in gioco non ha sballato; chi si ferma di solito non è basso.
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

    // Pesi tarati con il benchmark: chi si ferma di rado ha meno di quattro o cinque punti.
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
        // Se il banco sballa, tutti quelli ancora in gioco vincono.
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
