package io.github.lwb89dev.circolo.benchmark

import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.burraco.ai.BurracoAgents
import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.briscola.ai.BriscolaAgents
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ai.ScalaAgents
import io.github.lwb89dev.circolo.setteemezzo.BankRule
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import io.github.lwb89dev.circolo.setteemezzo.ai.SetteAgents
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ai.ScopaAgents
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.ai.TressetteAgents
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** Esito di una partita visto dal contendente A: vittoria 1, pareggio 0,5. */
private data class Game(
    val outcome: Double,
    val pointsA: Int,
    val pointsB: Int,
    val violations: Int,
    val timesA: List<Long>,
    val timesB: List<Long>,
)

private data class Result(val outcome: Double, val pointsA: Int, val pointsB: Int)

/** Come far giocare un gioco senza interfaccia. */
private class Bench<S : Any, A : Any, E : Any, O : Any>(
    val rules: GameRules<S, A, E, O>,
    val newState: (players: Int, seed: Long) -> S,
    val agent: (String) -> Agent<O, A>,
    /** Il posto fa parte del contendente A quando A occupa la squadra [teamA]. */
    val isA: (seat: Int, teamA: Int) -> Boolean = { seat, teamA -> seat % 2 == teamA },
    val result: (state: S, log: List<A>, teamA: Int) -> Result,
) {
    /**
     * Una partita. Ogni seme viene giocato due volte a posti scambiati (stesse
     * smazzate), così la fortuna della distribuzione si compensa in parte.
     */
    fun play(a: String, b: String, seed: Long, teamA: Int, players: Int): Game {
        val agents = List(players) { seat -> agent(if (isA(seat, teamA)) a else b) }
        val randoms = List(players) { SplitMix64(seed * 31 + it + 1000L * teamA) }
        val match = Match(rules, newState(players, seed))
        val authority = SeededDeckAuthority(seed)
        var violations = 0
        val timesA = ArrayList<Long>()
        val timesB = ArrayList<Long>()
        // Senza limite di tempo effettivo: i risultati dipendono solo dalle simulazioni.
        val budget = ThinkingBudget(maxTimeMillis = 60_000)
        var steps = 0
        while (match.actor != Actor.Nobody) {
            check(steps++ < MAX_STEPS) { "partita senza fine, seme $seed" }
            val actor = match.actor
            if (actor is Actor.Player) {
                val observation = rules.observe(match.state, actor.seat)
                val start = System.nanoTime()
                val action = agents[actor.seat].decide(observation, budget, randoms[actor.seat])
                val elapsed = System.nanoTime() - start
                (if (isA(actor.seat, teamA)) timesA else timesB).add(elapsed)
                if (match.submit(action) is Outcome.Rejected) {
                    violations++
                    match.submit(rules.legalActions(match.state).first())
                }
            } else {
                match.dealWith(authority)
            }
        }
        val result = result(match.state, match.log, teamA)
        return Game(result.outcome, result.pointsA, result.pointsB, violations, timesA, timesB)
    }

    private companion object {
        const val MAX_STEPS = 20_000
    }
}

private fun level(name: String): Difficulty? = name.toIntOrNull()?.let(Difficulty::ofLevel)

private fun teamOutcome(winner: Int?, teamA: Int): Double = when (winner) {
    null -> 0.5
    teamA -> 1.0
    else -> 0.0
}

private fun bench(game: String): Bench<*, *, *, *> = when (game) {
    "scopa" -> Bench(
        rules = ScopaRules,
        newState = { players, seed -> ScopaRules.newGame(ScopaConfig(players = players, firstDealer = (seed % players).toInt())) },
        agent = { name ->
            val scopa = level(name)?.let(ScopaAgents::of) ?: ScopaAgents.experimental(name)
            Agent<ScopaObservation, ScopaAction> { observation, budget, random -> scopa.decide(observation, budget, random) }
        },
        result = { state, _, teamA -> Result(teamOutcome(state.winner, teamA), state.totals[teamA], state.totals[1 - teamA]) },
    )
    // Partita a mano singola; i punti sono quelli della mano (su 120).
    "briscola" -> Bench(
        rules = BriscolaRules,
        newState = { players, seed -> BriscolaRules.newGame(BriscolaConfig(players = players, firstDealer = (seed % players).toInt())) },
        agent = { name -> level(name)?.let(BriscolaAgents::of) ?: BriscolaAgents.experimental(name) },
        result = { state, _, teamA ->
            val points = state.lastHand!!.points
            Result(teamOutcome(state.winner, teamA), points[teamA], points[1 - teamA])
        },
    )
    // Una sola mano (in caso di parità si prosegue); i punti comprendono le accuse.
    "tressette" -> Bench(
        rules = TressetteRules,
        newState = { players, seed ->
            TressetteRules.newGame(TressetteConfig(players = players, targetScore = 1, firstDealer = (seed % players).toInt()))
        },
        agent = { name -> level(name)?.let(TressetteAgents::of) ?: TressetteAgents.experimental(name) },
        result = { state, _, teamA -> Result(teamOutcome(state.winner, teamA), state.totals[teamA], state.totals[1 - teamA]) },
    )
    // Venti mani con il banco a rotazione, così tutti lo fanno lo stesso numero di volte.
    "setteemezzo" -> Bench(
        rules = SetteRules,
        newState = { players, seed ->
            SetteRules.newGame(
                SetteConfig(players = players, hands = 20, bankRule = BankRule.ROTATING, firstBanker = (seed % players).toInt()),
            )
        },
        agent = { name -> SetteAgents.of(requireNotNull(level(name))) },
        result = { state, _, teamA ->
            val a = state.scores.filterIndexed { seat, _ -> seat % 2 == teamA }.sum()
            val b = state.scores.sum() - a
            Result(if (a > b) 1.0 else if (a < b) 0.0 else 0.5, a, b)
        },
    )
    // Partite a eliminazione a 101; i punti sono quelli accumulati (meno è meglio).
    "scala40" -> Bench(
        rules = ScalaRules,
        newState = { players, seed -> ScalaRules.newGame(ScalaConfig(players = players, firstDealer = (seed % players).toInt())) },
        agent = { name -> ScalaAgents.of(requireNotNull(level(name))) },
        result = { state, _, teamA ->
            val a = state.scores.filterIndexed { seat, _ -> seat % 2 == teamA }.sum()
            val b = state.scores.sum() - a
            val winner = state.winner?.let { if (it % 2 == teamA) 1.0 else 0.0 } ?: 0.5
            Result(winner, a, b)
        },
    )
    // Partite a 1005; i punti sono quelli di coppia.
    "burraco" -> Bench(
        rules = BurracoRules,
        newState = { players, seed ->
            BurracoRules.newGame(BurracoConfig(players = players, targetScore = 1005, firstDealer = (seed % players).toInt()))
        },
        agent = { name -> level(name)?.let(BurracoAgents::of) ?: BurracoAgents.experimental(name) },
        result = { state, _, teamA -> Result(teamOutcome(state.winner, teamA), state.scores[teamA], state.scores[1 - teamA]) },
    )
    else -> error("gioco sconosciuto: $game")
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
 * Uso: `--game=scopa --pairs=2:1,3:2 --games=2000 --players=2 --seed=40`.
 * I contendenti sono un livello 1–5 o una variante sperimentale. I pareggi
 * contano mezza vittoria.
 */
fun main(args: Array<String>) {
    val options = args.associate { it.removePrefix("--").substringBefore('=') to it.substringAfter('=') }
    val name = options["game"] ?: "scopa"
    // Il poker si misura in grandi bui, non in partite vinte.
    if (name == "texas" || name == "poker-italiano") return pokerBenchmark(name, options)
    val pairs = (options["pairs"] ?: "2:1,3:2,4:3,5:4").split(',').map { it.split(':').let { p -> p[0] to p[1] } }
    val games = (options["games"] ?: "400").toInt()
    val players = (options["players"] ?: "2").toInt()
    val baseSeed = (options["seed"] ?: "40").toLong()
    val threads = options["threads"]?.toInt() ?: (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    val bench = bench(name)
    // Thread "daemon": un errore in una partita fa terminare il processo invece di lasciarlo appeso.
    val pool = Executors.newFixedThreadPool(threads) { task -> Thread(task).apply { isDaemon = true } }

    println("$name, $players giocatori, $games partite per confronto (coppie a posti scambiati), seme $baseSeed, $threads thread.")
    println()
    println("| A | B | Punteggio A | IC 95% | Pareggi | Punti medi A–B | Dev. std scarto | A ms media / p95 | B ms media / p95 | Violazioni |")
    println("|---|---|---:|---|---:|---|---:|---|---|---:|")
    var peak = 0L
    for ((a, b) in pairs) {
        val results = (0 until games).map { index ->
            pool.submit<Game> { bench.play(a, b, baseSeed + index / 2, teamA = index % 2, players = players) }
        }.map { it.get() }
        val runtime = Runtime.getRuntime()
        peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
        val wins = results.sumOf { it.outcome }
        val draws = results.count { it.outcome == 0.5 }
        val (low, high) = wilson(wins, results.size)
        val diffs = results.map { (it.pointsA - it.pointsB).toDouble() }
        val mean = diffs.average()
        val deviation = sqrt(diffs.sumOf { (it - mean) * (it - mean) } / (diffs.size - 1))
        val timesA = results.flatMap { it.timesA }.sorted()
        val timesB = results.flatMap { it.timesB }.sorted()
        println(
            "| $a | $b | %.1f%% | %.1f–%.1f%% | %d | %.2f–%.2f | %.2f | %.2f / %.2f | %.2f / %.2f | %d |".format(
                100 * wins / results.size, 100 * low, 100 * high, draws,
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
