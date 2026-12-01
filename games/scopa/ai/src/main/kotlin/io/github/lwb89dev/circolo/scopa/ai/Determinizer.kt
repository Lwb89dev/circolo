package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaPhase
import io.github.lwb89dev.circolo.scopa.ScopaState
import io.github.lwb89dev.circolo.scopa.ScopaValues
import kotlin.random.Random

/**
 * Builds *plausible* worlds from the observation alone. The true state is never reachable from here.
 *
 * With inference on, it takes behaviour into account: if an opponent, in this round of the hand, could have made a
 * scopa or taken the settebello with a certain value and did not, they are unlikely to hold that value.
 */
internal class Determinizer(private val observation: ScopaObservation, inference: Boolean) {

    private val unseen: List<Card> = observation.unseen()

    private val unlikely: Array<BooleanArray> =
        Array(observation.config.players) { BooleanArray(11) }.also { if (inference) inferFromPlays(it) }

    fun sample(random: Random): ScopaState {
        var cards = shuffle(random)
        var attempts = 0
        while (attempts++ < MAX_ATTEMPTS && contradicts(cards, random)) cards = shuffle(random)
        var index = 0
        val hands = List(observation.config.players) { seat ->
            if (seat == observation.seat) {
                observation.hand
            } else {
                cards.subList(index, index + observation.handSizes[seat]).toList()
                    .also { index += observation.handSizes[seat] }
            }
        }
        return ScopaState(
            config = observation.config,
            phase = ScopaPhase.PLAYING,
            roundIndex = observation.roundIndex,
            dealer = observation.dealer,
            turn = observation.turn,
            deal = observation.deal,
            stock = cards.subList(index, cards.size).toList(),
            hands = hands,
            table = observation.table,
            captured = observation.captured,
            sweeps = observation.sweeps,
            lastCapturingTeam = observation.lastCapturingTeam,
            moves = emptyList(),
            openingTable = observation.openingTable,
            totals = observation.totals,
        )
    }

    private fun shuffle(random: Random): List<Card> {
        val result = unseen.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val swap = result[i]
            result[i] = result[j]
            result[j] = swap
        }
        return result
    }

    /** Discards (almost always) the worlds in which an opponent holds cards they would already have used. */
    private fun contradicts(cards: List<Card>, random: Random): Boolean {
        var index = 0
        for (seat in 0 until observation.config.players) {
            if (seat == observation.seat) continue
            repeat(observation.handSizes[seat]) {
                if (unlikely[seat][ScopaValues.capture(cards[index])] && random.nextDouble() < 0.85) return true
                index++
            }
        }
        return false
    }

    private fun inferFromPlays(result: Array<BooleanArray>) {
        var table = observation.openingTable
        observation.moves.forEach { move ->
            val before = table
            table = Heuristics.tableAfter(before, move.card, move.taken)
            val team = observation.config.teamOf(move.seat)
            if (move.deal != observation.deal || team == observation.team || move.sweep) return@forEach
            val tookSettebello = move.taken.any(ScopaValues::isSettebello)
            for (value in 1..10) {
                if (value == ScopaValues.capture(move.card)) continue
                val options = Captures.options(before, value)
                val missedSweep = before.isNotEmpty() && options.any { it.size == before.size }
                val missedSettebello = !tookSettebello && options.any { option -> option.any(ScopaValues::isSettebello) }
                if (missedSweep || missedSettebello) result[move.seat][value] = true
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 12
    }
}
