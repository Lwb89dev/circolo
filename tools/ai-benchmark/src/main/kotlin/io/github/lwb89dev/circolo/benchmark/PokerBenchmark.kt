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
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.PokerAgents
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

private const val STACK = 1_000
private const val STAKE = 10

private data class Session(val bigBlinds: Double, val hands: Int, val violations: Int, val nanosA: Long, val decisionsA: Int)

/** Il livello (da 1 a 7) o una variante per le prove. */
private fun agent(name: String): Agent<PokerObservation, PokerAction> =
    if ('/' in name) PokerAgents.experimental(name) else PokerAgents.of(name.toInt())

/**
 * [length] mani di fila con A al posto [seatA] e B altrove. Le fiches si
 * ricaricano a ogni mano; le abitudini si accumulano, così il modello
 * dell'avversario ha di che lavorare.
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
): Session {
    val config = PokerConfig(
        rules.variant, players = players, startingStack = STACK, stake = STAKE, handLimit = length,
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
        check(steps++ < 100_000) { "sessione senza fine, seme $seed" }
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
            // Dalle fiches: conta anche l'invito perso nelle mani in cui nessuno ha aperto.
            won += it.stacks[seatA] - STACK
            hands++
        }
    }
    return Session(won.toDouble() / STAKE, hands, violations, nanos, decisions)
}

/**
 * bb/100 di A contro B. Ogni sessione si rigioca con A in ciascun posto: stesse
 * carte, così la fortuna in gran parte si compensa.
 */
fun pokerBenchmark(game: String, options: Map<String, String>) {
    val rules: PokerRules = if (game == "texas") TexasRules else ItalianPokerRules
    val players = (options["players"] ?: "2").toInt()
    val sessions = (options["games"] ?: "40").toInt()
    val length = (options["hands"] ?: "100").toInt()
    val effort = (options["effort"] ?: "0.25").toDouble()
    val threads = options["threads"]?.toInt() ?: (Runtime.getRuntime().availableProcessors() - 2)
    val pairs = (options["pairs"] ?: "2:1,3:2,4:3,5:4,6:5,7:6").split(',').map { it.split(':').let { p -> p[0] to p[1] } }
    val pool = Executors.newFixedThreadPool(threads) { task -> Thread(task).apply { isDaemon = true } }
    println(
        "$game, $players giocatori, $sessions sessioni da $length mani per confronto, rigiocate da ogni posto; " +
            "sforzo $effort, 100 bb ricaricati a ogni mano.",
    )
    println()
    println("| A | B | bb/100 di A | IC 95% | ms medi A | Violazioni |")
    println("|---|---|---:|---|---:|---:|")
    for ((a, b) in pairs) {
        val results = (0 until sessions).map { index ->
            (0 until players).map { seatA ->
                pool.submit<Session> { session(rules, a, b, 1_000L + index, seatA, players, length, effort) }
            }
        }.map { seats -> seats.map { it.get() } }
        // La media di una sessione (da tutti i posti) è il campione indipendente.
        val perSession = results.map { seats -> seats.sumOf { it.bigBlinds } / seats.sumOf { it.hands } * 100 }
        val mean = perSession.average()
        val deviation = sqrt(perSession.sumOf { (it - mean) * (it - mean) } / (perSession.size - 1))
        val error = 1.96 * deviation / sqrt(perSession.size.toDouble())
        val flat = results.flatten()
        val millis = flat.sumOf { it.nanosA } / 1e6 / flat.sumOf { it.decisionsA }.coerceAtLeast(1)
        println(
            "| $a | $b | %+.1f | %+.1f … %+.1f | %.2f | %d |".format(
                mean, mean - error, mean + error, millis, flat.sumOf { it.violations },
            ),
        )
    }
    pool.shutdown()
    pool.awaitTermination(1, TimeUnit.MINUTES)
}
