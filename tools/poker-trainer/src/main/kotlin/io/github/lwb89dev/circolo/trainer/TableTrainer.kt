// Trains the network level 7 plays with at tables of more than two, by playing against itself, its past selves,
// the other levels and extreme styles (proximal policy optimisation).
//
//   ./gradlew :tools:poker-trainer:run --args="--mode=table --game=texas --minutes=60 --out=…/poker/texas-table.bin"
package io.github.lwb89dev.circolo.trainer

import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ai.table.Net
import io.github.lwb89dev.circolo.poker.ai.table.Situation
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

private const val HIDDEN = 128
private const val BATCH_PER_ITERATION = 120_000
private const val MINIBATCH = 4_096
private const val PASSES = 3
private const val CLIP = 0.2f
private const val HANDS_PER_TABLE = 40
private const val SAMPLES = 100
private const val OPPONENT_EFFORT = 0.15

private class Options(options: Map<String, String>) {
    val variant = if (options["game"] == "italiano") PokerVariant.ITALIAN else PokerVariant.TEXAS
    val minutes = (options["minutes"] ?: "5").toDouble()
    val threads = options["threads"]?.toInt() ?: (Runtime.getRuntime().availableProcessors() - 2)
    val out = File(requireNotNull(options["out"]) { "--out is required" })

    /** Where the networks of the run are kept, to go back to one or to resume. */
    val work = File(requireNotNull(options["work"]) { "--work is required" })
    val seed = (options["seed"] ?: "1").toLong()
    val resume = options["resume"] == "true"

    /** The first learning rate; it falls to a seventh by the end. Smaller when resuming. */
    val rate = (options["rate"] ?: "0.0015").toFloat()
}

/** The tables of one task: how many seats, how deep, who sits there. */
private class Setting(val players: Int, val bigBlinds: Int, val seatsOut: Int, val seats: List<Seat>)

private fun setting(variant: PokerVariant, random: SplitMix64, past: List<Net>): Setting {
    val texas = variant == PokerVariant.TEXAS
    // Seven is what the app proposes.
    val players = intArrayOf(3, 3, 4, 4, 4, 5, 5, 6, 6, 7, 7, 7)[random.below(12)]
    // The Italian game can come down to two from a larger table; Texas then uses the heads-up strategy instead.
    val seatsOut = if (!texas && random.below(5) == 0) random.below(players - 1) else 0
    val seated = players - seatsOut
    val bigBlinds = intArrayOf(15, 25, 40, 75, 100, 100, 200)[random.below(7)]
    fun mix(learners: Int, other: () -> Seat): List<Seat> {
        val order = (0 until players).map { it < learners }.toMutableList()
        for (i in seated - 1 downTo 1) {
            val j = random.below(i + 1)
            val t = order[i]
            order[i] = order[j]
            order[j] = t
        }
        return order.map { if (it) Seat.Learner else other() }
    }
    val probes = listOf("maniac", "bettor", "caller")
    val few = 1 + random.below(2)
    val seats = when (random.below(100)) {
        in 0 until 34 -> mix(seated) { Seat.Learner }
        in 34 until 48 -> if (past.isEmpty()) mix(seated) { Seat.Learner } else mix(few) { Seat.Frozen(past[random.below(past.size)]) }
        in 48 until 68 -> mix(few) { Seat.Level(6) }
        // The tight levels punish loose habits that the sixth forgives.
        in 68 until 90 -> mix(few) { Seat.Level(4 + random.below(2)) }
        in 90 until 93 -> mix(few) { Seat.Level(2 + random.below(2)) }
        else -> mix(few) { Seat.Probe(probes[random.below(probes.size)]) }
    }
    return Setting(players, bigBlinds, seatsOut, seats)
}

private class Learning(private val options: Options) {
    private val variant = options.variant
    private val inputs = Situation.inputs(variant)
    private val actions = Situation.actions(variant)
    private val policyFile = File(options.work, "policy.bin")
    private val criticFile = File(options.work, "critic.bin")

    private fun load(file: File): Mlp = file.inputStream().use { Mlp.of(Net.read(it)) }

    val policy: Mlp = if (options.resume && policyFile.exists()) {
        load(policyFile)
    } else {
        Mlp.random(intArrayOf(inputs, HIDDEN, HIDDEN, actions), options.seed.toInt(), outputScale = 0.02f).also { net ->
            // It starts by mostly calling and folding: raising everything teaches nothing.
            val biases = net.params.size - actions
            for (action in 2 until actions) net.params[biases + action] = -1.2f
        }
    }
    private val critic: Mlp = if (options.resume && criticFile.exists()) {
        load(criticFile)
    } else {
        Mlp.random(intArrayOf(inputs + PRIVILEGED, HIDDEN, HIDDEN, 1), options.seed.toInt() + 1, outputScale = 0.1f)
    }
    private val policyAdam = Adam(policy.params.size)
    private val criticAdam = Adam(critic.params.size)
    private val pool = Executors.newFixedThreadPool(options.threads) { task -> Thread(task).apply { isDaemon = true } }
    private val past = ArrayList<Net>()
    private val tables = AtomicLong(options.seed * 1_000_003)
    private var entropy = 0.0

    private fun <T> parallel(task: (Int) -> T): List<T> =
        pool.invokeAll((0 until options.threads).map { index -> Callable { task(index) } }).map { it.get() }

    /** Plays tables until there are enough decisions to learn from. */
    private fun collect(): List<Step> {
        val count = AtomicInteger()
        val frozen = past.toList()
        return parallel {
            val steps = ArrayList<Step>()
            while (count.get() < BATCH_PER_ITERATION) {
                val seed = tables.incrementAndGet()
                val random = SplitMix64(seed * 31 + 7)
                val setting = setting(variant, random, frozen)
                val game = TableGame(
                    variant, setting.players, setting.bigBlinds, setting.seatsOut, setting.seats, seed,
                    policy, critic, SAMPLES, OPPONENT_EFFORT,
                )
                var hand = 0
                while (hand++ < HANDS_PER_TABLE && count.get() < BATCH_PER_ITERATION) {
                    val before = steps.size
                    game.hand(steps)
                    count.addAndGet(steps.size - before)
                }
            }
            steps
        }.flatten()
    }

    private fun update(steps: List<Step>, rate: Float, bonus: Float) {
        val mean = steps.sumOf { it.advantage.toDouble() } / steps.size
        val deviation = sqrt(steps.sumOf { (it.advantage - mean) * (it.advantage - mean) } / steps.size) + 1e-6
        steps.forEach { it.advantage = ((it.advantage - mean) / deviation).toFloat() }
        val random = kotlin.random.Random(tables.get())
        val entropies = DoubleArray(options.threads)
        var counted = 0
        repeat(PASSES) {
            val order = shuffledIndices(steps.size, random)
            var start = 0
            while (start + MINIBATCH <= order.size) {
                val from = start
                val gradients = parallel { worker ->
                    val policyGradient = FloatArray(policy.params.size)
                    val criticGradient = FloatArray(critic.params.size)
                    val policyScratch = policy.scratch()
                    val criticScratch = critic.scratch()
                    val slope = FloatArray(actions)
                    val valueSlope = FloatArray(1)
                    var at = from + worker
                    while (at < from + MINIBATCH) {
                        val step = steps[order[at]]
                        val probabilities = Net.softmax(policy.forward(step.features, policyScratch).copyOf(), step.legal)
                        val chosen = probabilities[step.action].coerceAtLeast(1e-8f)
                        val ratio = exp(ln(chosen) - step.logProbability)
                        // Clipped: past the limit the move gets no further push.
                        val live = if (step.advantage >= 0f) ratio < 1f + CLIP else ratio > 1f - CLIP
                        var spread = 0f
                        for (i in 0 until actions) {
                            if (probabilities[i] > 0f) spread -= probabilities[i] * ln(probabilities[i])
                        }
                        for (i in 0 until actions) {
                            if (!step.legal[i]) {
                                slope[i] = 0f
                                continue
                            }
                            val p = probabilities[i]
                            var value = 0f
                            if (live) value -= ratio * step.advantage * ((if (i == step.action) 1f else 0f) - p)
                            // Keeps the strategy mixed: a predictable player is an easy one.
                            value += bonus * p * (ln(p.coerceAtLeast(1e-8f)) + spread)
                            slope[i] = value / MINIBATCH
                        }
                        entropies[worker] += spread.toDouble()
                        policy.backward(policyScratch, slope, policyGradient)
                        val value = critic.forward(step.critic, criticScratch)[0]
                        valueSlope[0] = (value - step.target).coerceIn(-3f, 3f) / MINIBATCH
                        critic.backward(criticScratch, valueSlope, criticGradient)
                        at += options.threads
                    }
                    policyGradient to criticGradient
                }
                val policyTotal = gradients.first().first
                val criticTotal = gradients.first().second
                for (worker in 1 until gradients.size) {
                    val (p, c) = gradients[worker]
                    for (i in policyTotal.indices) policyTotal[i] += p[i]
                    for (i in criticTotal.indices) criticTotal[i] += c[i]
                }
                policyAdam.step(policy.params, policyTotal, rate)
                criticAdam.step(critic.params, criticTotal, rate * 3)
                start += MINIBATCH
                counted += MINIBATCH
            }
        }
        entropy = entropies.sum() / counted.coerceAtLeast(1)
    }

    private fun save(file: File, net: Net) {
        file.absoluteFile.parentFile?.mkdirs()
        val temporary = File(file.path + ".parziale")
        temporary.outputStream().use(net::write)
        check(temporary.renameTo(file)) { "cannot write $file" }
    }

    /**
     * bb/100 of the network, as it plays in the app, against a table of [others]; the same deals every time it is
     * asked, with the network in each seat in turn.
     */
    private fun measure(players: Int, sessions: Int, others: (Int) -> Seat): Double {
        val net = policy.net()
        val jobs = (0 until sessions).flatMap { session -> (0 until players).map { session to it } }
        val next = AtomicInteger()
        val results = parallel {
            var won = 0.0
            var hands = 0
            while (true) {
                val index = next.getAndIncrement()
                if (index >= jobs.size) break
                val (session, seat) = jobs[index]
                val seats = List(players) { if (it == seat) Seat.Frozen(net) else others(it) }
                val game = TableGame(variant, players, 100, 0, seats, 5_000_000L + session, null, null, 300, OPPONENT_EFFORT)
                repeat(50) {
                    won += game.hand(null)[seat]
                    hands++
                }
            }
            won to hands
        }
        return results.sumOf { it.first } / results.sumOf { it.second } * 100
    }

    fun run() {
        val start = System.nanoTime()
        val total = options.minutes * 60
        var iteration = 0
        var decisions = 0L
        println("$variant: policy ${policy.params.size} weights, ${options.threads} threads, ${options.minutes} minutes")
        while ((System.nanoTime() - start) / 1e9 < total) {
            val done = ((System.nanoTime() - start) / 1e9 / total).coerceIn(0.0, 1.0).toFloat()
            val steps = collect()
            decisions += steps.size
            val bonus = if (options.resume) 0.012f * (1f - done) + 0.004f else 0.03f * (1f - done) + 0.006f
            update(steps, rate = options.rate * (1f - 0.85f * done), bonus = bonus)
            iteration++
            if (iteration % 20 == 0) {
                val snapshot = policy.net()
                past.add(snapshot)
                if (past.size > 12) past.removeAt(0)
                save(policyFile, snapshot)
                save(criticFile, critic.net())
                save(options.out, snapshot)
            }
            if (iteration % 100 == 0 || iteration == 20) {
                val probes = listOf("maniac", "bettor", "caller")
                println(
                    "%6.0f s  iteration %d  %,d decisions  entropy %.2f  | bb/100: 7 vs L6 %+.0f, 4 vs L6 %+.0f, 7 vs L4 %+.0f, 7 vs probes %+.0f"
                        .format(
                            Locale.ROOT, (System.nanoTime() - start) / 1e9, iteration, decisions, entropy,
                            measure(7, 24) { Seat.Level(6) },
                            measure(4, 30) { Seat.Level(6) },
                            measure(7, 12) { Seat.Level(4) },
                            measure(7, 12) { Seat.Probe(probes[it % 3]) },
                        ),
                )
                // A copy of each measured network, to go back to the best one.
                save(File(options.work, "policy-$iteration.bin"), policy.net())
            }
        }
        val last = policy.net()
        save(options.out, last)
        save(policyFile, last)
        save(criticFile, critic.net())
        println("done: %,d decisions in %d iterations; written ${options.out}".format(Locale.ROOT, decisions, iteration))
    }
}

internal fun trainTable(options: Map<String, String>) = Learning(Options(options)).run()
