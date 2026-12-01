package io.github.lwb89dev.circolo.benchmark

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.PokerAgents
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

private const val STAKE = 10

private data class Session(val bigBlinds: Double, val hands: Int, val violations: Int, val nanosA: Long, val decisionsA: Int)

/** The level (1 to 7), a variant for experiments or a probe. */
private fun agent(name: String): Agent<PokerObservation, PokerAction> = when {
    name in PROBES -> probe(name)
    '/' in name -> PokerAgents.experimental(name)
    else -> PokerAgents.of(name.toInt())
}

private val PROBES = setOf("maniac", "bettor", "caller")

/**
 * Extreme, predictable styles, to measure how exploitable a level is: the maniac raises the pot six times out of ten
 * and never folds; the bettor always attacks when able to act first and folds to a counter-attack without a pair; the
 * caller never raises and never folds. They draw cards like level 3.
 */
private fun probe(name: String): Agent<PokerObservation, PokerAction> = Agent { view, budget, random ->
    val draws = PokerAgents.of(3)
    if (view.phase == PokerPhase.DRAWING) return@Agent draws.decide(view, budget, random)
    val rules: PokerRules = if (view.config.variant == PokerVariant.TEXAS) TexasRules else ItalianPokerRules
    val range = rules.raiseRange(view.asState())
    val seat = view.seat
    val call = if (view.toCall == 0) PokerAction.Check(seat) else PokerAction.Call(seat)
    val potRaise = range?.let {
        PokerAction.Raise(seat, (view.currentBet + view.pot + view.toCall).coerceIn(it.first, it.last))
    }
    when (name) {
        "caller" -> call
        "maniac" -> if (potRaise != null && random.nextDouble() < 0.6) potRaise else call
        else -> when {
            view.toCall == 0 -> potRaise ?: call
            (view.hand + view.board).groupBy { it.rank }.any { it.value.size >= 2 } -> call
            view.toCall <= view.stake -> call
            else -> PokerAction.Fold(seat)
        }
    }
}

/**
 * [length] hands in a row with A at seat [seatA] and B elsewhere. Chips are refilled every hand; habits accumulate,
 * so that the opponent model has something to work with.
 */
private fun session(
    rules: PokerRules,
    a: String,
    b: String,
    seed: Long,
    seatA: Int,
    players: Int,
    length: Int,
    effort: Double,
    stack: Int,
): Session {
    val config = PokerConfig(
        rules.variant, players = players, startingStack = stack, stake = STAKE, handLimit = length,
        firstButton = (seed % players).toInt(), refill = true,
    )
    val match = Match(rules, rules.newGame(config))
    val authority = SeededDeckAuthority(seed)
    val agents = List(players) { agent(if (it == seatA) a else b) }
    val randoms = List(players) { SplitMix64(seed * 131 + it) }
    val budget = ThinkingBudget(effort = effort, maxTimeMillis = 60_000)
    var violations = 0
    var nanos = 0L
    var decisions = 0
    var steps = 0
    var won = 0L
    var hands = 0
    while (match.actor != Actor.Nobody) {
        check(steps++ < 100_000) { "endless session, seed $seed" }
        val actor = match.actor
        val outcome = if (actor is Actor.Player) {
            val observation = rules.observe(match.state, actor.seat)
            val start = System.nanoTime()
            val action = agents[actor.seat].decide(observation, budget, randoms[actor.seat])
            if (actor.seat == seatA) {
                nanos += System.nanoTime() - start
                decisions++
            }
            val outcome = match.submit(action)
            if (outcome is Outcome.Rejected) {
                violations++
                match.submit(rules.legalActions(match.state).first())
            } else {
                outcome
            }
        } else {
            match.dealWith(authority)
        }
        (outcome as? Outcome.Accepted)?.events?.filterIsInstance<PokerEvent.HandEnded>()?.forEach {
            // From the chips: this also counts the ante lost in hands nobody opened.
            won += it.stacks[seatA] - stack
            hands++
        }
    }
    return Session(won.toDouble() / STAKE, hands, violations, nanos, decisions)
}

/** bb/100 of A against B. Every session is replayed with A in each seat: same cards, so luck largely cancels out. */
fun pokerBenchmark(game: String, options: Map<String, String>) {
    val rules: PokerRules = if (game == "texas") TexasRules else ItalianPokerRules
    val players = (options["players"] ?: "2").toInt()
    val sessions = (options["games"] ?: "40").toInt()
    val length = (options["hands"] ?: "100").toInt()
    val effort = (options["effort"] ?: "0.25").toDouble()
    // Starting chips in big blinds (or antes).
    val depth = (options["stack"] ?: "100").toInt()
    val threads = options["threads"]?.toInt() ?: (Runtime.getRuntime().availableProcessors() - 2)
    val pairs = (options["pairs"] ?: "2:1,3:2,4:3,5:4,6:5,7:6").split(',').map { it.split(':').let { p -> p[0] to p[1] } }
    val pool = Executors.newFixedThreadPool(threads) { task -> Thread(task).apply { isDaemon = true } }
    println(
        "$game, $players players, $sessions sessions of $length hands per comparison, replayed from every seat; " +
            "effort $effort, $depth bb refilled every hand.",
    )
    println()
    println("| A | B | A's bb/100 | 95% CI | A mean ms | Violations |")
    println("|---|---|---:|---|---:|---:|")
    for ((a, b) in pairs) {
        val results = (0 until sessions).map { index ->
            (0 until players).map { seatA ->
                pool.submit<Session> { session(rules, a, b, 1_000L + index, seatA, players, length, effort, depth * STAKE) }
            }
        }.map { seats -> seats.map { it.get() } }
        // The average of a session (from all seats) is the independent sample.
        val perSession = results.map { seats -> seats.sumOf { it.bigBlinds } / seats.sumOf { it.hands } * 100 }
        val mean = perSession.average()
        val deviation = sqrt(perSession.sumOf { (it - mean) * (it - mean) } / (perSession.size - 1))
        val error = 1.96 * deviation / sqrt(perSession.size.toDouble())
        val flat = results.flatten()
        val millis = flat.sumOf { it.nanosA } / 1e6 / flat.sumOf { it.decisionsA }.coerceAtLeast(1)
        println(
            "| $a | $b | %+.1f | %+.1f … %+.1f | %.2f | %d |".format(
                Locale.ROOT, mean, mean - error, mean + error, millis, flat.sumOf { it.violations },
            ),
        )
    }
    pool.shutdown()
    pool.awaitTermination(1, TimeUnit.MINUTES)
}
