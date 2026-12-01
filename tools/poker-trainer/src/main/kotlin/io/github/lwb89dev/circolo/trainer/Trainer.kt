package io.github.lwb89dev.circolo.trainer

import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.ItalianHand
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.ai.blueprint.AbstractGame
import io.github.lwb89dev.circolo.poker.ai.blueprint.Blueprint
import io.github.lwb89dev.circolo.poker.ai.blueprint.Buckets
import io.github.lwb89dev.circolo.poker.ai.blueprint.End
import io.github.lwb89dev.circolo.poker.ai.blueprint.Move
import io.github.lwb89dev.circolo.poker.suitOf
import io.github.lwb89dev.circolo.poker.valueOf
import java.util.Locale
import java.io.File
import kotlin.concurrent.thread

/** A training deal, with the groups computed only when needed. */
private class Deal(private val variant: PokerVariant, private val random: SplitMix64) {
    private val deck: IntArray = if (variant == PokerVariant.TEXAS) {
        IntArray(52) { 8 + it }
    } else {
        (Buckets.HEADS_UP_LOWEST..14).flatMap { v -> (0..3).map { v * 4 + it } }.toIntArray()
    }
    private val evaluator = ItalianEvaluator(Buckets.HEADS_UP_LOWEST)

    // Texas: seats 0 and 1 two cards, then five community cards.
    private val streetBuckets = IntArray(8)
    private var showdown = 2

    // Italian.
    private val hands = Array(2) { IntArray(5) }
    private val after = HashMap<Int, ItalianHand>(16)
    private val afterBuckets = IntArray(2 * 25)

    fun shuffle() {
        val needed = if (variant == PokerVariant.TEXAS) 9 else deck.size
        for (i in 0 until needed) {
            val j = i + random.below(deck.size - i)
            val t = deck[i]
            deck[i] = deck[j]
            deck[j] = t
        }
        streetBuckets.fill(-1)
        showdown = 2
        if (variant == PokerVariant.ITALIAN) {
            deck.copyInto(hands[0], 0, 0, 5)
            deck.copyInto(hands[1], 0, 5, 10)
            after.clear()
            afterBuckets.fill(-1)
        }
    }

    // ------------------------------------------------------------- Texas

    private fun hole(player: Int, index: Int) = deck[player * 2 + index]

    private val board = IntArray(5)

    fun texasBucket(player: Int, street: Int): Int {
        val slot = street * 2 + player
        var bucket = streetBuckets[slot]
        if (bucket >= 0) return bucket
        deck.copyInto(board, 0, 4, 9)
        bucket = when (street) {
            0 -> Buckets.preflop(hole(player, 0), hole(player, 1))
            1 -> Buckets.draws(hole(player, 0), hole(player, 1), board, 3)
            2 -> Buckets.draws(hole(player, 0), hole(player, 1), board, 4)
            else -> Buckets.river(hole(player, 0), hole(player, 1), board)
        }
        streetBuckets[slot] = bucket
        return bucket
    }

    /** 1 if seat 0 wins, -1 if seat 1 wins, 0 tie. */
    fun texasWinner(): Int {
        if (showdown != 2) return showdown
        val seven = IntArray(7)
        deck.copyInto(seven, 2, 4, 9)
        seven[0] = hole(0, 0)
        seven[1] = hole(0, 1)
        val first = TexasEvaluator.evaluate(seven)
        seven[0] = hole(1, 0)
        seven[1] = hole(1, 1)
        val second = TexasEvaluator.evaluate(seven)
        showdown = first.compareTo(second).coerceIn(-1, 1)
        return showdown
    }

    // ------------------------------------------------------------- Italian

    fun drawBucket(player: Int): Int {
        var bucket = streetBuckets[player]
        if (bucket < 0) {
            bucket = Buckets.beforeDraw(hands[player], evaluator)
            streetBuckets[player] = bucket
        }
        return bucket
    }

    fun canOpen(player: Int): Boolean {
        val hand = hands[player]
        val counts = IntArray(15)
        hand.forEach { counts[valueOf(it)]++ }
        if ((11..14).any { counts[it] >= 2 }) return true
        if (evaluator.evaluate(hand).category >= HandCategory.TWO_PAIR) return true
        return hand.groupBy(::suitOf).values.any { suited ->
            suited.map(::valueOf).filter { it != 14 }.sorted().windowed(4).any { it.last() - it.first() == 3 }
        }
    }

    /** The hand after the draw: seat 1 draws first, then the dealer. */
    private fun finalHand(player: Int, first: Int, dealer: Int): ItalianHand {
        val key = player + 2 * (first * 5 + dealer)
        return after.getOrPut(key) {
            val count = if (player == 1) first else dealer
            val offset = if (player == 1) 10 else 10 + first
            val discarded = Buckets.discards(hands[player], count)
            val result = IntArray(5)
            var at = 0
            for (code in hands[player]) if (code !in discarded) result[at++] = code
            for (i in 0 until count) result[at++] = deck[offset + i]
            val bucket = Buckets.afterDraw(result, evaluator)
            afterBuckets[key] = bucket
            evaluator.evaluate(result)
        }
    }

    fun secondBucket(player: Int, first: Int, dealer: Int): Int {
        finalHand(player, first, dealer)
        return afterBuckets[player + 2 * (first * 5 + dealer)]
    }

    fun italianWinner(first: Int, dealer: Int): Int {
        val a = finalHand(0, first, dealer)
        val b = finalHand(1, first, dealer)
        val classA = a.straightFlush
        val classB = b.straightFlush
        if (classA != null && classB != null && classA != classB) {
            return if (evaluator.winners(mapOf(0 to a, 1 to b)).single() == 0) 1 else -1
        }
        return a.strength.compareTo(b.strength).coerceIn(-1, 1)
    }
}

/** External-sampling CFR, with linear discounting, on all threads together. */
private class Trainer(val game: AbstractGame) {
    val buckets = IntArray(game.nodes.size) { i ->
        val node = game.nodes[i]
        if (node.player < 0) 0 else Buckets.count(game.variant, node.street)
    }
    val regrets = Array(game.nodes.size) { FloatArray(buckets[it] * game.nodes[it].moves.size) }
    val sums = Array(game.nodes.size) { FloatArray(buckets[it] * game.nodes[it].moves.size) }
    private val italian = game.variant == PokerVariant.ITALIAN

    fun infosets(): Long = game.nodes.indices.sumOf { buckets[it].toLong() }

    fun worker(seed: Long): Worker = Worker(seed)

    inner class Worker(seed: Long) {
        private val random = SplitMix64(seed)
        private val deal = Deal(game.variant, random)
        private val scratch = Array(64) { FloatArray(8) }
        private val utilities = Array(64) { FloatArray(8) }

        fun run(iterations: Long) {
            for (i in 0 until iterations) {
                deal.shuffle()
                walk(game.root, 0, 0, -1, -1)
                walk(game.root, 1, 0, -1, -1)
            }
        }

        private fun bucketOf(index: Int, player: Int, first: Int, dealer: Int): Int {
            val node = game.nodes[index]
            return when {
                !italian -> deal.texasBucket(player, node.street)
                node.street == 2 -> deal.secondBucket(player, first, dealer)
                else -> deal.drawBucket(player)
            }
        }

        /** Strategy from the positive regrets, only over the allowed moves. */
        private fun strategy(index: Int, offset: Int, moves: IntArray, mask: Int, out: FloatArray) {
            val regret = regrets[index]
            var total = 0f
            var allowed = 0
            for (m in moves.indices) {
                if (mask and (1 shl m) == 0) {
                    out[m] = 0f
                    continue
                }
                allowed++
                val value = maxOf(0f, regret[offset + m])
                out[m] = value
                total += value
            }
            for (m in moves.indices) {
                if (mask and (1 shl m) == 0) continue
                out[m] = if (total > 0f) out[m] / total else 1f / allowed
            }
        }

        private fun walk(index: Int, traverser: Int, depth: Int, first: Int, dealer: Int): Float {
            val node = game.nodes[index]
            if (node.player < 0) return payoff(index, traverser, first, dealer)
            val player = node.player
            val moves = node.moves
            val bucket = bucketOf(index, player, first, dealer)
            val offset = bucket * moves.size
            var mask = (1 shl moves.size) - 1
            // In Italian poker one opens only with the requirement.
            if (italian && node.street == 0 && node.paid0 == node.paid1 && !deal.canOpen(player)) {
                for (m in moves.indices) if (moves[m] >= Move.HALF) mask = mask and (1 shl m).inv()
            }
            val current = scratch[depth]
            strategy(index, offset, moves, mask, current)

            if (player == traverser) {
                val values = utilities[depth]
                var value = 0f
                for (m in moves.indices) {
                    if (mask and (1 shl m) == 0) continue
                    values[m] = child(index, m, traverser, depth, first, dealer)
                    value += current[m] * values[m]
                }
                val regret = regrets[index]
                for (m in moves.indices) {
                    if (mask and (1 shl m) == 0) continue
                    regret[offset + m] = maxOf(REGRET_FLOOR, regret[offset + m] + values[m] - value)
                }
                return value
            }
            val sum = sums[index]
            for (m in moves.indices) sum[offset + m] += current[m]
            var target = random.nextFloat()
            var chosen = -1
            for (m in moves.indices) {
                if (current[m] <= 0f) continue
                chosen = m
                target -= current[m]
                if (target <= 0f) break
            }
            return child(index, chosen, traverser, depth, first, dealer)
        }

        private fun child(index: Int, m: Int, traverser: Int, depth: Int, first: Int, dealer: Int): Float {
            val node = game.nodes[index]
            val move = node.moves[m]
            var nextFirst = first
            var nextDealer = dealer
            if (move >= Move.DRAW) {
                if (node.player == 1) nextFirst = move - Move.DRAW else nextDealer = move - Move.DRAW
            }
            return walk(node.children[m], traverser, depth + 1, nextFirst, nextDealer)
        }

        private fun payoff(index: Int, traverser: Int, first: Int, dealer: Int): Float {
            val node = game.nodes[index]
            val mine = if (traverser == 0) node.paid0 else node.paid1
            val theirs = if (traverser == 0) node.paid1 else node.paid0
            return when (node.end) {
                End.FOLD -> if (node.folder == traverser) -mine else theirs
                // The pot stays for later: on average half comes back to each.
                End.PASSED -> 0f
                else -> {
                    // With all-ins the amounts are equal: one wins what the other put in.
                    val winner = if (!italian) {
                        deal.texasWinner()
                    } else {
                        deal.italianWinner(if (first < 0) 0 else first, if (dealer < 0) 0 else dealer)
                    }
                    val sign = if (traverser == 0) winner else -winner
                    when {
                        sign > 0 -> theirs
                        sign < 0 -> -mine
                        else -> 0f
                    }
                }
            }
        }
    }

    /** Linear discounting: the past weighs less and less. */
    fun discount(factor: Float) {
        for (array in regrets) for (i in array.indices) array[i] *= factor
        for (array in sums) for (i in array.indices) array[i] *= factor
    }

    fun blueprint(): Blueprint {
        val strategy = Array<ByteArray?>(game.nodes.size) { index ->
            val node = game.nodes[index]
            if (node.player < 0) return@Array null
            val moves = node.moves.size
            val bytes = ByteArray(buckets[index] * moves)
            val sum = sums[index]
            for (bucket in 0 until buckets[index]) {
                var total = 0f
                for (m in 0 until moves) total += sum[bucket * moves + m]
                if (total <= 0f) continue
                for (m in 0 until moves) {
                    bytes[bucket * moves + m] = Math.round(sum[bucket * moves + m] / total * 255f).toByte()
                }
            }
            bytes
        }
        return Blueprint(game, strategy)
    }

    private companion object {
        const val REGRET_FLOOR = -3.0e7f
    }
}

fun main(args: Array<String>) {
    val options = args.associate { it.removePrefix("--").substringBefore('=') to it.substringAfter('=') }
    // Two trainers in one: the heads-up strategy below, or the network for larger tables.
    if (options["mode"] == "table") return trainTable(options)
    val variant = if (options["game"] == "italiano") PokerVariant.ITALIAN else PokerVariant.TEXAS
    val stack = (options["stack"] ?: "100").toInt()
    val minutes = (options["minutes"] ?: "1").toDouble()
    val threads = options["threads"]?.toInt() ?: Runtime.getRuntime().availableProcessors()
    val trainer = Trainer(AbstractGame(variant, stack))
    println("$variant, $stack bb: ${trainer.game.nodes.size} nodes, ${trainer.infosets()} information sets")
    val output = options["out"]?.let(::File)

    val start = System.nanoTime()
    val deadline = start + (minutes * 60e9).toLong()
    val epochs = 120
    var total = 0L
    var epoch = 0
    var batch = 2_000L
    val workers = List(threads) { trainer.worker(1_000L * stack + it + variant.ordinal * 77L) }
    while (System.nanoTime() < deadline) {
        val epochStart = System.nanoTime()
        workers.map { worker -> thread { worker.run(batch) } }.forEach { it.join() }
        total += batch * threads
        epoch++
        trainer.discount(epoch / (epoch + 1f))
        // The batch adapts so that epochs last about one hundred and twentieth of the time.
        val seconds = (System.nanoTime() - epochStart) / 1e9
        val wanted = minutes * 60 / epochs
        batch = (batch * (wanted / seconds).coerceIn(0.5, 2.0)).toLong().coerceAtLeast(500)
        if (epoch % 10 == 0) {
            val elapsed = (System.nanoTime() - start) / 1e9
            println("%5.0fs  epoch %d  %,d iterations  %,.0f/s".format(Locale.ROOT, elapsed, epoch, total, total / elapsed))
            // Intermediate save: an interruption does not throw away hours.
            if (output != null) save(trainer, output)
        }
    }
    println("done: %,d iterations in %.0f s".format(Locale.ROOT, total, (System.nanoTime() - start) / 1e9))
    if (output != null) {
        save(trainer, output)
        println("written $output (${output.length() / 1024} KiB)")
    }
}

private fun save(trainer: Trainer, output: File) {
    output.parentFile?.mkdirs()
    val temporary = File(output.path + ".parziale")
    temporary.outputStream().use { trainer.blueprint().write(it) }
    check(temporary.renameTo(output)) { "cannot write $output" }
}
