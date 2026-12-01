package io.github.lwb89dev.circolo.poker.ai.table

import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.ai.Combos
import io.github.lwb89dev.circolo.poker.ai.DrawPlayer
import io.github.lwb89dev.circolo.poker.ai.DrawStrength
import io.github.lwb89dev.circolo.poker.ai.Equity
import io.github.lwb89dev.circolo.poker.ai.Preflop
import io.github.lwb89dev.circolo.poker.ai.Profile
import io.github.lwb89dev.circolo.poker.ai.RangeModel
import io.github.lwb89dev.circolo.poker.ai.Table
import io.github.lwb89dev.circolo.poker.ai.boardPercentiles
import io.github.lwb89dev.circolo.poker.ai.maskOf
import io.github.lwb89dev.circolo.poker.encode
import io.github.lwb89dev.circolo.poker.suitOf
import io.github.lwb89dev.circolo.poker.valueOf
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/** What the network is shown, and which of its answers can be made here. */
class Look(val features: FloatArray, val legal: BooleanArray)

/** The moves a network chooses among. */
private const val FOLD = 0
private const val CALL = 1
private const val FIRST_RAISE = 2

/**
 * Turns an observation into the network's inputs and its choice back into a move. Everything here comes from the
 * observation of the deciding seat: the estimates of the others' cards are guesses from what they did.
 *
 * Training and play go through this same code, so the two cannot drift apart. Changing it means training again.
 */
object Situation {

    const val TEXAS_INPUTS = 53
    const val ITALIAN_INPUTS = 49

    /** Raise sizes, as fractions of the pot after calling; Texas adds the all-in. */
    private val TEXAS_SIZES = doubleArrayOf(0.5, 0.85, 1.3)
    private val ITALIAN_SIZES = doubleArrayOf(0.35, 0.65, 1.0)

    fun inputs(variant: PokerVariant): Int = if (variant == PokerVariant.TEXAS) TEXAS_INPUTS else ITALIAN_INPUTS

    /** Fold, check or call, three sizes of raise and, in Texas, the all-in. */
    fun actions(variant: PokerVariant): Int = if (variant == PokerVariant.TEXAS) 6 else 5

    /** @param samples simulations behind each estimate of the chance of winning */
    fun look(observation: PokerObservation, random: Random, samples: Int): Look {
        require(observation.phase == PokerPhase.BETTING && observation.turn == observation.seat) { "not this seat's bet" }
        val table = Table(observation)
        val features = Features(inputs(observation.config.variant))
        if (observation.config.variant == PokerVariant.TEXAS) {
            texas(observation, table, random, samples, features)
        } else {
            italian(observation, table, random, samples, features)
        }
        return Look(features.done(), legal(observation, table))
    }

    /** The move that [choice] stands for. */
    fun action(observation: PokerObservation, choice: Int): PokerAction {
        val table = Table(observation)
        return when (choice) {
            FOLD -> table.fold()
            CALL -> table.call()
            else -> {
                val total = target(observation, table, choice) ?: return table.call()
                PokerAction.Raise(observation.seat, total)
            }
        }
    }

    /** The total a raising [choice] reaches, or `null` if one cannot raise. */
    private fun target(view: PokerObservation, table: Table, choice: Int): Int? {
        val range = table.range ?: return null
        val sizes = if (view.config.variant == PokerVariant.TEXAS) TEXAS_SIZES else ITALIAN_SIZES
        val index = choice - FIRST_RAISE
        if (index == sizes.size) return range.last
        val full = view.pot + (view.currentBet - view.bets[view.seat])
        return (view.currentBet + (full * sizes[index]).toInt()).coerceIn(range.first, range.last)
    }

    private fun legal(view: PokerObservation, table: Table): BooleanArray {
        val result = BooleanArray(actions(view.config.variant))
        result[FOLD] = view.bets[view.seat] < view.currentBet
        result[CALL] = true
        if (table.range != null) {
            // Sizes that come to the same amount are offered once, as the larger choice.
            val seen = HashSet<Int>()
            for (choice in result.lastIndex downTo FIRST_RAISE) result[choice] = seen.add(target(view, table, choice)!!)
        }
        return result
    }

    private class Features(private val size: Int) {
        private val values = FloatArray(size)
        private var at = 0

        fun add(value: Double) {
            values[at++] = value.toFloat()
        }

        fun add(value: Boolean) = add(if (value) 1.0 else 0.0)

        fun done(): FloatArray {
            check(at == size) { "$at values instead of $size" }
            return values
        }
    }

    private fun scaled(value: Double, divisor: Double): Double = ln(1.0 + value.coerceAtLeast(0.0)) / divisor

    /** The habits of the others and of whoever is betting. */
    private fun habits(view: PokerObservation, table: Table, features: Features) {
        val profiles = table.opponents.map { Profile.of(view.stats[it]) }.ifEmpty { listOf(Profile.AVERAGE) }
        features.add(profiles.sumOf { it.voluntary } / profiles.size)
        features.add(profiles.sumOf { it.raising } / profiles.size)
        features.add(profiles.sumOf { it.aggression } / profiles.size / 3.0)
        features.add(profiles.sumOf { it.folding } / profiles.size)
        val aggressor = view.lastAggressor?.takeIf { it != view.seat }?.let { Profile.of(view.stats[it]) } ?: Profile.AVERAGE
        features.add(aggressor.raising)
        features.add(aggressor.aggression / 3.0)
        features.add(scaled(view.stats[view.seat].hands.toDouble(), 6.0))
        features.add(1.0)
    }

    /** Chips, position and betting: what both games have. */
    private fun money(view: PokerObservation, table: Table, features: Features) {
        val seat = view.seat
        val blind = view.stake.toDouble()
        val pot = view.pot.toDouble()
        val toCall = view.toCall.toDouble()
        val stack = view.stacks[seat].toDouble()
        features.add(view.out.count { !it } / 7.0)
        features.add(table.opponents.size / 6.0)
        features.add(table.opponents.count { !view.acted[it] && view.stacks[it] > 0 } / 6.0)
        features.add(table.position)
        features.add(view.bets[seat] < view.currentBet)
        features.add(scaled(toCall / blind, 5.0))
        features.add(scaled(pot / blind, 6.0))
        features.add(table.potOdds)
        features.add((toCall / stack.coerceAtLeast(1.0)).coerceIn(0.0, 1.0))
        features.add(scaled(stack / blind, 6.0))
        features.add(scaled(stack / pot.coerceAtLeast(blind), 4.0))
        val street = view.history.filter { it.street == view.street }
        features.add(street.count { it.kind == MoveKind.BET || it.kind == MoveKind.RAISE } / 3.0)
        features.add(view.history.count { it.kind == MoveKind.BET || it.kind == MoveKind.RAISE } / 6.0)
        features.add(view.lastAggressor == seat)
        features.add(view.lastAggressor != null && view.lastAggressor != seat)
        features.add(scaled(view.committed[seat] / blind, 6.0))
    }

    // ------------------------------------------------------------------ Texas

    /** Chance against random hands before the flop, once per kind of starting hand and number of opponents. */
    private val preflop = ConcurrentHashMap<Int, Double>()

    private fun preflopEquity(hole: IntArray, opponents: Int): Double {
        val high = maxOf(valueOf(hole[0]), valueOf(hole[1]))
        val low = minOf(valueOf(hole[0]), valueOf(hole[1]))
        val suited = suitOf(hole[0]) == suitOf(hole[1])
        val key = ((high * 100 + low) * 2 + if (suited) 1 else 0) * 10 + opponents
        return preflop.getOrPut(key) {
            // Its own generator: the cached value must not depend on who asked first.
            Equity.texas(hole, IntArray(0), List(opponents) { null }, 2_000, Random(key))
        }
    }

    private fun percentileOf(hole: IntArray): Double {
        for (combo in 0 until Combos.size) {
            if (maskOf(hole) == Combos.mask(combo)) return Preflop.percentile[combo].toDouble()
        }
        return 0.5
    }

    private fun texas(view: PokerObservation, table: Table, random: Random, samples: Int, features: Features) {
        val seat = view.seat
        val blind = view.stake.toDouble()
        val hole = view.hand.map(::encode).toIntArray()
        val board = view.board.map(::encode).toIntArray()
        val count = table.opponents.size.coerceAtLeast(1)
        val street = when (view.street) {
            Street.FLOP -> 1
            Street.TURN -> 2
            Street.RIVER -> 3
            else -> 0
        }
        repeat(4) { features.add(street == it) }
        money(view, table, features)
        features.add(view.button == seat)
        features.add(street == 0 && view.history.any { it.seat == seat && it.kind == MoveKind.BLIND })
        val deepest = table.opponents.maxOfOrNull { view.stacks[it] + view.bets[it] } ?: view.stacks[seat]
        features.add(scaled(minOf(view.stacks[seat] + view.bets[seat], deepest) / blind, 6.0))
        val bet = view.history.lastOrNull { it.street == view.street && (it.kind == MoveKind.BET || it.kind == MoveKind.RAISE) }
        features.add(bet?.let { (it.to.toDouble() / it.pot.coerceAtLeast(1)).coerceAtMost(2.0) / 2 } ?: 0.0)
        features.add(view.history.count { it.street == view.street && it.kind == MoveKind.CALL } / 6.0)

        val equity = if (street == 0) {
            preflopEquity(hole, count)
        } else {
            Equity.texas(hole, board, List(count) { null }, samples, random)
        }
        val ranged = rangedEquity(view, table, hole, board, random, samples)
        features.add(equity)
        features.add(equity.pow(1.0 / count))
        features.add(ranged)
        features.add(ranged.pow(1.0 / count))
        features.add(ranged - table.potOdds)
        features.add(equity - table.potOdds)

        features.add(percentileOf(hole))
        val first = valueOf(hole[0])
        val second = valueOf(hole[1])
        features.add(first == second)
        features.add(suitOf(hole[0]) == suitOf(hole[1]))
        features.add((maxOf(first, second) - 2) / 12.0)
        features.add((minOf(first, second) - 2) / 12.0)
        features.add(minOf(maxOf(first, second) - minOf(first, second), 5) / 5.0)
        shape(hole, board, features)
        habits(view, table, features)
    }

    /** The last few boards seen by each thread: every seat of a hand reads the same ones. */
    private val boards = ThreadLocal.withInitial {
        object : LinkedHashMap<Long, FloatArray>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, FloatArray>?): Boolean = size > 6
        }
    }

    private fun percentilesOf(board: IntArray): FloatArray = boards.get().getOrPut(maskOf(board)) { boardPercentiles(board) }

    private fun rangedEquity(
        view: PokerObservation,
        table: Table,
        hole: IntArray,
        board: IntArray,
        random: Random,
        samples: Int,
    ): Double {
        if (table.opponents.isEmpty()) return 1.0
        val known = maskOf(hole) or maskOf(board)
        fun boardAt(street: Street): IntArray = board.copyOf(
            when (street) {
                Street.FLOP -> 3
                Street.TURN -> 4
                Street.RIVER -> 5
                else -> 0
            }.coerceAtMost(board.size),
        )
        val ranges = table.opponents.map { opponent ->
            val moves = view.history.filter { it.seat == opponent }
            // Whoever has done nothing yet may hold anything.
            if (moves.none { it.kind == MoveKind.CALL || it.kind == MoveKind.BET || it.kind == MoveKind.RAISE }) {
                null
            } else {
                RangeModel.weights(
                    moves,
                    boards = ::boardAt,
                    percentiles = { street -> percentilesOf(boardAt(street)) },
                    known = known,
                    profile = Profile.of(view.stats[opponent]),
                )
            }
        }
        return Equity.texas(hole, board, ranges, samples, random)
    }

    /** What the hand and the board make together. Zeros before the flop. */
    private fun shape(hole: IntArray, board: IntArray, features: Features) {
        if (board.isEmpty()) {
            repeat(8) { features.add(0.0) }
            return
        }
        val all = hole + board
        val category = TexasEvaluator.category(TexasEvaluator.evaluate(all))
        features.add(category.ordinal / 8.0)
        val boardValues = board.map(::valueOf)
        val paired = boardValues.size != boardValues.toSet().size
        // A category the board does not already give to everybody.
        val shared = if (board.size >= 5) TexasEvaluator.category(TexasEvaluator.evaluate(board)) else null
        features.add(category > HandCategory.HIGH_CARD && category != shared && !(category == HandCategory.PAIR && paired))
        val top = boardValues.max()
        val values = hole.map(::valueOf)
        features.add(values.any { it == top } || (values[0] == values[1] && values[0] > top))
        val suits = IntArray(4)
        all.forEach { suits[suitOf(it)]++ }
        val live = board.size < 5
        features.add(live && hole.any { suits[suitOf(it)] == 4 })
        features.add(live && category < HandCategory.STRAIGHT && inWindow(all.map(::valueOf)) == 4)
        features.add(paired)
        val boardSuits = IntArray(4)
        board.forEach { boardSuits[suitOf(it)]++ }
        features.add(boardSuits.max() / 5.0)
        features.add(inWindow(boardValues) / 5.0)
    }

    /** The most different values that fall within five consecutive ones; the ace counts low too. */
    private fun inWindow(values: List<Int>): Int {
        var mask = 0
        values.forEach { mask = mask or (1 shl it) }
        if (mask and (1 shl 14) != 0) mask = mask or (1 shl 1)
        return (1..10).maxOf { Integer.bitCount(mask and (0x1F shl it)) }
    }

    // ------------------------------------------------------------------ Italian

    private fun italian(view: PokerObservation, table: Table, random: Random, samples: Int, features: Features) {
        val seat = view.seat
        val lowest = view.config.lowestValue
        val hand = view.hand.map(::encode).toIntArray()
        val strength = DrawStrength.of(lowest)
        val evaluated = strength.evaluator.evaluate(hand)
        val count = table.opponents.size.coerceAtLeast(1)
        val after = view.street == Street.SECOND
        features.add(!after)
        features.add(after)
        money(view, table, features)
        features.add(view.opener == seat)
        features.add(view.opener != null)
        features.add(view.carried.toDouble() / view.pot.coerceAtLeast(1))
        features.add(minOf(view.passedOut, 3) / 3.0)
        features.add(table.range != null)

        val category = evaluated.category
        features.add(category.ordinal / 8.0)
        features.add(category == HandCategory.HIGH_CARD)
        features.add(category == HandCategory.PAIR)
        features.add(category == HandCategory.TWO_PAIR)
        features.add(category == HandCategory.TRIPS)
        features.add(category > HandCategory.TRIPS)
        features.add(strength.percentile(evaluated))
        val counts = IntArray(15)
        hand.forEach { counts[valueOf(it)]++ }
        val primary = (lowest..14).maxBy { counts[it] * 100 + it }
        features.add((primary - lowest) / (14.0 - lowest))
        val suits = IntArray(4)
        hand.forEach { suits[suitOf(it)]++ }
        features.add(!after && suits.max() == 4)
        val ordered = hand.map(::valueOf).distinct().sorted()
        features.add(!after && ordered.windowed(4).any { it.last() - it.first() == 3 })
        val mine = view.drawn[seat]
        features.add(if (after) (mine ?: 0) / 4.0 else 0.0)
        features.add(after && mine == 0)
        val theirs = table.opponents.mapNotNull { view.drawn[it] }
        features.add(if (theirs.isEmpty()) 0.0 else theirs.average() / 4.0)
        features.add(if (theirs.isEmpty()) 0.0 else theirs.min() / 4.0)
        features.add(view.lastAggressor?.takeIf { it != seat }?.let { view.drawn[it] }?.let { it / 4.0 } ?: 0.5)

        val equity = DrawPlayer(view, 6, random, samples * 2).equity()
        features.add(equity)
        features.add(equity.pow(1.0 / count))
        features.add(equity - table.potOdds)
        habits(view, table, features)
    }
}
