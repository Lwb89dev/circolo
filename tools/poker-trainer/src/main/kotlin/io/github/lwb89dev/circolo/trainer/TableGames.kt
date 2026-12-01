package io.github.lwb89dev.circolo.trainer

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.PokerState
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.PokerAgents
import io.github.lwb89dev.circolo.poker.ai.table.Net
import io.github.lwb89dev.circolo.poker.ai.table.Situation
import io.github.lwb89dev.circolo.poker.encode
import kotlin.math.ln

internal const val STAKE = 10

/** Values the critic is told that the player never is: they only serve to measure how good a spot really was. */
internal const val PRIVILEGED = 5

/** A decision of the learner, kept to learn from. */
internal class Step(
    val features: FloatArray,
    val critic: FloatArray,
    val legal: BooleanArray,
    val action: Int,
    val logProbability: Float,
    val value: Float,
) {
    var advantage = 0f
    var target = 0f
}

/** Who sits at a seat while training or measuring. */
internal sealed interface Seat {
    /** The network being trained: its decisions are collected. */
    data object Learner : Seat

    /** The network as it was some time ago, or as it is when measuring. */
    class Frozen(val net: Net) : Seat

    class Level(val level: Int) : Seat

    /** A predictable, extreme style: `maniac`, `bettor` or `caller`. */
    class Probe(val name: String) : Seat
}

internal fun rulesOf(variant: PokerVariant): PokerRules = if (variant == PokerVariant.TEXAS) TexasRules else ItalianPokerRules

/** Plays hands at one table. Not thread-safe: one per task. */
internal class TableGame(
    variant: PokerVariant,
    players: Int,
    bigBlinds: Int,
    seatsOut: Int,
    private val seats: List<Seat>,
    seed: Long,
    private val learner: Mlp?,
    private val critic: Mlp?,
    private val samples: Int,
    private val effort: Double,
) {
    private val rules = rulesOf(variant)
    private val texas = variant == PokerVariant.TEXAS
    private val cards = SplitMix64(seed)
    private val choices = SplitMix64(seed * 7919 + 1)
    private val budget = ThinkingBudget(effort = effort, maxTimeMillis = 600_000)
    private val learnerScratch = learner?.scratch()
    private val criticScratch = critic?.scratch()
    private val levels = HashMap<Int, Agent<PokerObservation, PokerAction>>()
    private var state: PokerState = run {
        val config = PokerConfig(
            variant,
            players = players,
            startingStack = bigBlinds * STAKE,
            stake = STAKE,
            firstButton = cards.below(players),
            refill = true,
        )
        val fresh = rules.newGame(config)
        // Some tables have lost players: the deck stays that of the table that started.
        if (seatsOut == 0) {
            fresh
        } else {
            val out = List(players) { it >= players - seatsOut }
            fresh.copy(out = out, button = fresh.button % (players - seatsOut))
        }
    }

    private fun accept(action: PokerAction, events: MutableList<PokerEvent>) {
        val outcome = rules.apply(state, action)
        check(outcome is Outcome.Accepted) { "refused: $action $outcome" }
        state = outcome.state
        events += outcome.events
    }

    private fun shuffle(): PokerAction {
        val ids = rules.deck(state.config).map { it.id }.toMutableList()
        for (i in ids.size - 1 downTo 1) {
            val j = cards.below(i + 1)
            val t = ids[i]
            ids[i] = ids[j]
            ids[j] = t
        }
        return rules.dealAction(ids)
    }

    /**
     * One hand.
     *
     * @param collect receives the learner's decisions, already scored
     * @return what each seat won or lost, in big blinds or antes
     */
    fun hand(collect: MutableList<Step>?): DoubleArray {
        val before = state.stacks
        val events = ArrayList<PokerEvent>()
        val mine = Array(state.config.players) { ArrayList<Step>() }
        accept(shuffle(), events)
        var guard = 0
        while (state.phase != PokerPhase.AWAITING_DEAL && state.phase != PokerPhase.MATCH_OVER) {
            check(guard++ < 2_000) { "endless hand" }
            if (state.phase == PokerPhase.AWAITING_RESHUFFLE) {
                accept(shuffle(), events)
                continue
            }
            val seat = state.turn
            val view = rules.observe(state, seat)
            accept(decide(seat, view, mine[seat], collect != null), events)
        }
        val after = events.filterIsInstance<PokerEvent.HandEnded>().lastOrNull()?.stacks ?: state.stacks
        val won = DoubleArray(before.size) { (after[it] - before[it]).toDouble() / STAKE }
        if (collect != null) {
            mine.forEachIndexed { seat, steps ->
                score(steps, (won[seat] / REWARD_SCALE).toFloat())
                collect += steps
            }
        }
        return won
    }

    /** Generalised advantage estimation, with the whole reward at the end of the hand. */
    private fun score(steps: List<Step>, reward: Float) {
        var advantage = 0f
        for (i in steps.indices.reversed()) {
            val next = if (i == steps.lastIndex) reward else steps[i + 1].value
            advantage = next - steps[i].value + LAMBDA * advantage
            steps[i].advantage = advantage
            steps[i].target = advantage + steps[i].value
        }
    }

    private fun decide(seat: Int, view: PokerObservation, mine: MutableList<Step>, collecting: Boolean): PokerAction {
        // The card change is not learned: it is computed, as at level six.
        if (view.phase == PokerPhase.DRAWING) return level(6).decide(view, budget, choices)
        return when (val who = seats[seat]) {
            Seat.Learner -> learn(view, mine, collecting)
            is Seat.Frozen -> {
                val look = Situation.look(view, choices, samples)
                Situation.action(view, pick(Net.softmax(who.net.forward(look.features), look.legal), 0.03f))
            }
            is Seat.Level -> level(who.level).decide(view, budget, choices)
            is Seat.Probe -> probe(who.name, view)
        }
    }

    private fun level(level: Int) = levels.getOrPut(level) { PokerAgents.of(level) }

    private fun learn(view: PokerObservation, mine: MutableList<Step>, collecting: Boolean): PokerAction {
        val look = Situation.look(view, choices, samples)
        val logits = requireNotNull(learner).forward(look.features, requireNotNull(learnerScratch))
        val probabilities = Net.softmax(logits.copyOf(), look.legal)
        val choice = pick(probabilities, 0f)
        if (collecting) {
            val input = FloatArray(look.features.size + PRIVILEGED)
            look.features.copyInto(input)
            privileged(view, input, look.features.size)
            val value = requireNotNull(critic).forward(input, requireNotNull(criticScratch))[0]
            mine += Step(look.features, input, look.legal, choice, ln(probabilities[choice].coerceAtLeast(1e-8f)), value)
        }
        return Situation.action(view, choice)
    }

    private fun pick(probabilities: FloatArray, rare: Float): Int {
        var total = 0f
        for (p in probabilities) if (p >= rare) total += p
        var target = choices.nextFloat() * total
        var last = -1
        for (i in probabilities.indices) {
            if (probabilities[i] < rare || probabilities[i] <= 0f) continue
            last = i
            target -= probabilities[i]
            if (target <= 0f) return i
        }
        return last
    }

    /** The truth about the spot, from the whole state. */
    private fun privileged(view: PokerObservation, into: FloatArray, at: Int) {
        val seat = view.seat
        val others = state.hands.indices.filter { it != seat && !state.folded[it] && !state.out[it] }
        val equity = if (texas) trueEquity(seat, others) else showdownNow(seat, others)
        into[at] = equity
        into[at + 1] = Math.pow(equity.toDouble(), 1.0 / others.size.coerceAtLeast(1)).toFloat()
        into[at + 2] = equity - (view.toCall.toFloat() / (view.pot + view.toCall).coerceAtLeast(1))
        into[at + 3] = others.size / 6f
        into[at + 4] = if (texas) showdownNow(seat, others) else others.count { state.drawn[it] == 0 } / 6f
    }

    /** 1 if this seat would win a showdown of the cards as they are, a share if tied, else 0. */
    private fun showdownNow(seat: Int, others: List<Int>): Float {
        val contenders = others + seat
        if (texas) {
            if (state.board.isEmpty()) return trueEquity(seat, others)
            val values = contenders.associateWith { TexasEvaluator.evaluate((state.hands[it] + state.board).map(::encode).toIntArray()) }
            val best = values.values.max()
            return if (values.getValue(seat) == best) 1f / values.values.count { it == best } else 0f
        }
        val evaluator = ItalianEvaluator(state.config.lowestValue)
        val winners = evaluator.winners(contenders.associateWith { evaluator.evaluate(state.hands[it].map(::encode).toIntArray()) })
        return if (seat in winners) 1f / winners.size else 0f
    }

    private fun trueEquity(seat: Int, others: List<Int>): Float {
        val board = state.board.map(::encode).toIntArray()
        val stock = state.stock.map(::encode).toIntArray()
        val hands = (listOf(seat) + others).map { state.hands[it].map(::encode).toIntArray() }
        val missing = 5 - board.size
        val seven = IntArray(7)
        var share = 0.0
        val rounds = if (missing == 0) 1 else ROLLOUTS
        repeat(rounds) {
            for (i in 0 until missing) {
                val j = i + choices.below(stock.size - i)
                val t = stock[i]
                stock[i] = stock[j]
                stock[j] = t
            }
            var best = -1
            var winners = 0
            var mine = -1
            hands.forEachIndexed { index, hand ->
                seven[0] = hand[0]
                seven[1] = hand[1]
                board.copyInto(seven, 2)
                for (i in 0 until missing) seven[2 + board.size + i] = stock[i]
                val value = TexasEvaluator.evaluate(seven)
                if (index == 0) mine = value
                if (value > best) {
                    best = value
                    winners = 1
                } else if (value == best) {
                    winners++
                }
            }
            if (mine == best) share += 1.0 / winners
        }
        return (share / rounds).toFloat()
    }

    private fun probe(name: String, view: PokerObservation): PokerAction {
        val range = rules.raiseRange(view.asState())
        val seat = view.seat
        val call = if (view.toCall == 0) PokerAction.Check(seat) else PokerAction.Call(seat)
        val potRaise = range?.let { PokerAction.Raise(seat, (view.currentBet + view.pot + view.toCall).coerceIn(it.first, it.last)) }
        return when (name) {
            "caller" -> call
            "maniac" -> if (potRaise != null && choices.nextDouble() < 0.6) potRaise else call
            else -> when {
                view.toCall == 0 -> potRaise ?: call
                (view.hand + view.board).groupBy { it.rank }.any { it.value.size >= 2 } -> call
                view.toCall <= view.stake -> call
                else -> PokerAction.Fold(seat)
            }
        }
    }

    companion object {
        /** Rewards are chips in big blinds divided by this: the critic's numbers stay small. */
        const val REWARD_SCALE = 20.0
        private const val LAMBDA = 0.9f
        private const val ROLLOUTS = 60
    }
}
