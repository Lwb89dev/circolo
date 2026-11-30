package io.github.lwb89dev.circolo.benchmark

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ai.ScopaAgents
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

private typealias ScopaAgent = Agent<ScopaObservation, ScopaAction.Play>

/** Esito di una partita visto dalla squadra del contendente A. */
private data class Game(
    val outcome: Double,
    val pointsA: Int,
    val pointsB: Int,
    val violations: Int,
    val timesA: List<Long>,
    val timesB: List<Long>,
)

private fun agent(name: String): ScopaAgent =
    name.toIntOrNull()?.let { ScopaAgents.of(Difficulty.ofLevel(it)) } ?: ScopaAgents.experimental(name)

/**
 * Una partita. Il contendente A occupa i posti della squadra [teamA]: ogni seme
 * viene giocato due volte a posti scambiati (stesse smazzate), così la fortuna
 * della distribuzione si compensa in parte.
 */
private fun play(a: String, b: String, seed: Long, teamA: Int, players: Int): Game {
    val agents = List(players) { seat -> agent(if (seat % 2 == teamA) a else b) }
    val randoms = List(players) { SplitMix64(seed * 31 + it + 1000L * teamA) }
    val match = Match(ScopaRules, ScopaRules.newGame(ScopaConfig(players = players, firstDealer = (seed % players).toInt())))
    val authority = SeededDeckAuthority(seed)
    var violations = 0
    val timesA = ArrayList<Long>()
    val timesB = ArrayList<Long>()
    // Senza limite di tempo effettivo: i risultati dipendono solo dalle simulazioni.
    val budget = ThinkingBudget(maxTimeMillis = 60_000)
    while (match.actor != Actor.Nobody) {
        val actor = match.actor
        if (actor is Actor.Player) {
            val observation = ScopaRules.observe(match.state, actor.seat)
            val start = System.nanoTime()
            val action = agents[actor.seat].decide(observation, budget, randoms[actor.seat])
            val elapsed = System.nanoTime() - start
            (if (actor.seat % 2 == teamA) timesA else timesB).add(elapsed)
            if (match.submit(action) is Outcome.Rejected) {
                violations++
                match.submit(ScopaRules.legalActions(match.state).first())
            }
        } else {
            match.dealWith(authority)
        }
    }
    val state = match.state
    return Game(
        outcome = if (state.winner == teamA) 1.0 else 0.0,
        pointsA = state.totals[teamA],
        pointsB = state.totals[1 - teamA],
        violations = violations,
        timesA = timesA,
        timesB = timesB,
    )
}

private fun percentile(sorted: List<Long>, p: Double): Double =
    if (sorted.isEmpty()) 0.0 else sorted[((sorted.size - 1) * p).toInt()] / 1e6

/** Intervallo di Wilson al 95%. */
private fun wilson(wins: Double, n: Int): Pair<Double, Double> {
    val z = 1.96
    val p = wins / n
    val denominator = 1 + z * z / n
    val centre = p + z * z / (2 * n)
    val margin = z * sqrt(p * (1 - p) / n + z * z / (4.0 * n * n))
    return (centre - margin) / denominator to (centre + margin) / denominator
}

/**
 * Uso: `--pairs=2:1,3:2 --games=2000 --players=2 --seed=40`.
 * I contendenti sono un livello 1–5 o una variante sperimentale.
 */
fun main(args: Array<String>) {
    val options = args.associate { it.removePrefix("--").substringBefore('=') to it.substringAfter('=') }
    val pairs = (options["pairs"] ?: "2:1,3:2,4:3,5:4").split(',').map { it.split(':').let { p -> p[0] to p[1] } }
    val games = (options["games"] ?: "400").toInt()
    val players = (options["players"] ?: "2").toInt()
    val baseSeed = (options["seed"] ?: "40").toLong()
    val threads = options["threads"]?.toInt() ?: (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    val pool = Executors.newFixedThreadPool(threads)

    println("Scopa, $players giocatori, $games partite per confronto (coppie a posti scambiati), seme $baseSeed, $threads thread.")
    println()
    println("| A | B | Vittorie A | IC 95% | Punti medi A–B | Dev. std scarto | A ms media / p95 | B ms media / p95 | Violazioni |")
    println("|---|---|---:|---|---|---:|---|---|---:|")
    var peak = 0L
    for ((a, b) in pairs) {
        val results = (0 until games).map { index ->
            pool.submit<Game> { play(a, b, baseSeed + index / 2, teamA = index % 2, players = players) }
        }.map { it.get() }
        val runtime = Runtime.getRuntime()
        peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
        val wins = results.sumOf { it.outcome }
        val (low, high) = wilson(wins, results.size)
        val diffs = results.map { (it.pointsA - it.pointsB).toDouble() }
        val mean = diffs.average()
        val deviation = sqrt(diffs.sumOf { (it - mean) * (it - mean) } / (diffs.size - 1))
        val timesA = results.flatMap { it.timesA }.sorted()
        val timesB = results.flatMap { it.timesB }.sorted()
        println(
            "| $a | $b | %.1f%% | %.1f–%.1f%% | %.2f–%.2f | %.2f | %.2f / %.2f | %.2f / %.2f | %d |".format(
                100 * wins / results.size, 100 * low, 100 * high,
                results.map { it.pointsA }.average(), results.map { it.pointsB }.average(), deviation,
                timesA.average() / 1e6, percentile(timesA, 0.95),
                timesB.average() / 1e6, percentile(timesB, 0.95),
                results.sumOf { it.violations },
            ),
        )
    }
    println()
    println("Heap in uso (campionato a fine confronto, tutti i thread insieme): ${peak / (1024 * 1024)} MiB.")
    pool.shutdown()
    pool.awaitTermination(1, TimeUnit.MINUTES)
}
