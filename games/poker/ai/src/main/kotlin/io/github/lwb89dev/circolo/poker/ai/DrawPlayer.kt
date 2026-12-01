package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.ItalianHand
import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.encode
import io.github.lwb89dev.circolo.poker.suitOf
import io.github.lwb89dev.circolo.poker.valueOf
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.random.Random

/** The short deck, as codes. */
internal fun italianDeck(lowest: Int): IntArray = (lowest..14).flatMap { v -> (0..3).map { v * 4 + it } }.toIntArray()

/** Cards to change according to the common strategy: pairs, draws, high cards. */
internal fun standardDiscards(hand: IntArray, lowest: Int): IntArray {
    val evaluator = ItalianEvaluator(lowest)
    val category = evaluator.evaluate(hand).category
    val counts = IntArray(15)
    hand.forEach { counts[valueOf(it)]++ }
    fun keep(kept: (Int) -> Boolean) = hand.filterNot(kept).toIntArray()
    return when (category) {
        HandCategory.STRAIGHT_FLUSH, HandCategory.FLUSH, HandCategory.FULL_HOUSE, HandCategory.STRAIGHT -> IntArray(0)
        HandCategory.QUADS, HandCategory.TRIPS, HandCategory.TWO_PAIR -> keep { counts[valueOf(it)] >= 2 }
        else -> {
            // Without pairs, four of the same suit or in a row are worth a try. With a pair they are not: in the
            // short deck a flush rarely comes in.
            val suit = hand.groupBy(::suitOf).values.firstOrNull { it.size == 4 }
            val run = hand.map(::valueOf).distinct().sorted().windowed(4).firstOrNull { it.last() - it.first() == 3 }
            when {
                category == HandCategory.PAIR -> keep { counts[valueOf(it)] == 2 }
                suit != null -> keep { it in suit }
                run != null -> {
                    val kept = HashSet<Int>()
                    keep { run.contains(valueOf(it)) && kept.add(valueOf(it)) }
                }
                else -> {
                    val best = hand.sortedByDescending(::valueOf).take(1)
                    keep { it in best }.let { if (it.size > 4) it.copyOf(4) else it }
                }
            }
        }
    }
}

/** Strength of a five-card hand as a percentile among all those of the deck. */
internal class DrawStrength private constructor(private val lowest: Int) {
    val evaluator = ItalianEvaluator(lowest)
    private val sample: IntArray = run {
        val deck = italianDeck(lowest)
        val random = Random(lowest * 31L)
        IntArray(20_000) {
            for (i in 0 until 5) {
                val j = i + random.nextInt(deck.size - i)
                val t = deck[i]
                deck[i] = deck[j]
                deck[j] = t
            }
            evaluator.evaluate(deck.copyOf(5)).strength
        }.also { it.sort() }
    }

    fun percentile(hand: ItalianHand): Double {
        var index = sample.binarySearch(hand.strength)
        if (index < 0) index = -index - 1
        return index.toDouble() / sample.size
    }

    companion object {
        private val cache = ConcurrentHashMap<Int, DrawStrength>()
        fun of(lowest: Int): DrawStrength = cache.getOrPut(lowest) { DrawStrength(lowest) }
    }
}

/** Weights of the second betting round; variants are tried in the benchmark. */
internal data class DrawStyle(
    /** Equity needed to value bet. */
    val value: Double,
    /** How often to bluff, and more if one stood pat. */
    val bluff: Double,
    val patBluff: Double,
    /** Margin above the odds needed to call. */
    val margin: Double,
    /** Minimum percentile to call an opening. */
    val open: Double,
    /** How much to trust the studied habits (level 6 only). */
    val exploit: Double = 1.0,
) {
    companion object {
        fun of(level: Int): DrawStyle = when (level) {
            3 -> DrawStyle(value = 0.66, bluff = 0.0, patBluff = 0.0, margin = 0.03, open = 0.62)
            4 -> DrawStyle(value = 0.66, bluff = 0.1, patBluff = 0.1, margin = 0.03, open = 0.72)
            5 -> DrawStyle(value = 0.66, bluff = 0.1, patBluff = 0.35, margin = 0.03, open = 0.72)
            // Studied habits did worse here in the benchmark: they are not used.
            else -> DrawStyle(value = 0.75, bluff = 0.05, patBluff = 0.3, margin = 0.2, open = 0.72, exploit = 0.0)
        }
    }
}

/**
 * Levels one to six of Italian poker: from a random draw to a computed one, up to reading how many cards the others
 * took and exploiting their habits.
 */
internal class DrawPlayer(
    observation: PokerObservation,
    private val level: Int,
    private val random: Random,
    private val samples: Int,
    private val style: DrawStyle = DrawStyle.of(level),
) {
    private val table = Table(observation)
    private val view = observation
    private val lowest = observation.config.lowestValue
    private val hand = view.hand.map(::encode).toIntArray()
    private val table5 = DrawStrength.of(lowest)
    private val evaluator = table5.evaluator
    private val deck = italianDeck(lowest)

    private fun chance(probability: Double): Boolean = random.nextDouble() < probability

    /** How much the studied habits weigh (level 6): 0 = not at all. */
    private val exploit = style.exploit

    private fun profile(seat: Int): Profile {
        if (level < 6) return Profile.AVERAGE
        val seen = Profile.of(view.stats[seat])
        val base = Profile.AVERAGE
        fun mix(a: Double, b: Double) = a + (b - a) * exploit
        return Profile(
            mix(base.voluntary, seen.voluntary), mix(base.raising, seen.raising),
            mix(base.aggression, seen.aggression), mix(base.folding, seen.folding),
        )
    }

    private val strength: Double by lazy { table5.percentile(evaluator.evaluate(hand)) }

    fun decide(): PokerAction = when {
        view.phase == PokerPhase.DRAWING -> draw()
        view.street == Street.FIRST -> first()
        else -> second()
    }

    // --- the draw -------------------------------------------------------------

    private fun draw(): PokerAction {
        val discards = when (level) {
            1 -> if (chance(0.5)) {
                standardDiscards(hand, lowest)
            } else {
                hand.filter { chance(0.35) }.take(4).toIntArray()
            }
            2 -> if (evaluator.evaluate(hand).category >= HandCategory.PAIR) {
                val counts = IntArray(15)
                hand.forEach { counts[valueOf(it)]++ }
                hand.filter { counts[valueOf(it)] < 2 && evaluator.evaluate(hand).category < HandCategory.STRAIGHT }
                    .take(4).toIntArray()
            } else {
                hand.sortedBy(::valueOf).take(3).toIntArray()
            }
            3 -> standardDiscards(hand, lowest)
            else -> bestDiscards()
        }
        val ids = view.hand.filter { card -> encode(card) in discards.toSet() }.map { it.id }
        return PokerAction.Draw(table.seat, ids)
    }

    /** For each possible discard, the average strength of the resulting hand. */
    private fun bestDiscards(): IntArray {
        val unseen = deck.filter { code -> hand.none { it == code } && view.discarded.none { encode(it) == code } }
        val pool = unseen.toIntArray()
        var best = standardDiscards(hand, lowest)
        var bestValue = -1.0
        val per = (samples / 8).coerceAtLeast(60)
        for (mask in 0 until 32) {
            val count = Integer.bitCount(mask)
            if (count > 4 || count > pool.size) continue
            val kept = IntArray(5 - count)
            var at = 0
            for (i in 0 until 5) if (mask and (1 shl i) == 0) kept[at++] = hand[i]
            var total = 0.0
            val trial = IntArray(5)
            kept.copyInto(trial)
            repeat(if (count == 0) 1 else per) {
                for (i in 0 until count) {
                    val j = i + random.nextInt(pool.size - i)
                    val t = pool[i]
                    pool[i] = pool[j]
                    pool[j] = t
                    trial[kept.size + i] = pool[i]
                }
                // Winning hands count most: the percentile cubed.
                total += table5.percentile(evaluator.evaluate(trial)).pow(3)
            }
            val value = total / (if (count == 0) 1 else per)
            if (value > bestValue) {
                bestValue = value
                best = IntArray(count).also { out ->
                    var o = 0
                    for (i in 0 until 5) if (mask and (1 shl i) != 0) out[o++] = hand[i]
                }
            }
        }
        return best
    }

    // --- betting --------------------------------------------------------------

    private fun first(): PokerAction {
        val position = table.position
        val opponents = table.opponents.size.coerceAtLeast(1)
        val category = evaluator.evaluate(hand).category
        val canOpen = table.range != null && view.currentBet == 0
        if (level == 1) {
            return when {
                table.toCall == 0 -> if (canOpen && chance(0.5)) table.raise(0.5) else table.call()
                chance(0.2) -> table.fold()
                else -> table.call()
            }
        }
        val draws = standardDiscards(hand, lowest).size == 1 && category < HandCategory.STRAIGHT
        if (view.currentBet == 0) {
            if (!canOpen) return table.call()
            return when {
                category >= HandCategory.TRIPS -> table.raise(if (level >= 5 && chance(0.2)) 0.5 else 1.0)
                level >= 4 && strength > 0.78 - 0.2 * position -> table.raise(0.7)
                level == 3 && strength > 0.7 -> table.raise(0.6)
                level <= 2 && category >= HandCategory.PAIR -> table.raise(0.5)
                else -> table.call()
            }
        }
        // Facing an opening or a raise.
        val opener = view.lastAggressor
        val looseness = opener?.let { profile(it).raising - 0.2 } ?: 0.0
        val pressure = table.toCall.toDouble() / (table.pot - table.toCall).coerceAtLeast(table.blind)
        val bar = when (level) {
            2 -> 0.55
            3 -> style.open + 0.1 * (pressure - 0.7)
            else -> style.open + 0.12 * (pressure - 0.7) + 0.04 * (opponents - 1) - looseness
        }
        return when {
            category >= HandCategory.TWO_PAIR && level >= 3 && strength > 0.9 -> table.raise(1.0)
            strength > bar -> table.call()
            draws && table.potOdds < 0.28 -> table.call()
            else -> table.fold()
        }
    }

    /** An opposing hand compatible with how many cards were changed (and, from level 5, with the betting). */
    private fun opponentHand(opponent: Int, pool: IntArray, used: Int): IntArray? {
        val drawn = view.drawn[opponent]
        val bets = view.history.filter { it.seat == opponent && it.kind in AGGRESSIVE }
        val profile = profile(opponent)
        repeat(24) {
            // Five random cards among the unseen ones.
            val available = pool.size - used
            if (available < 5) return null
            for (i in used until used + 5) {
                val j = i + random.nextInt(pool.size - i)
                val t = pool[i]
                pool[i] = pool[j]
                pool[j] = t
            }
            val before = pool.copyOfRange(used, used + 5)
            if (level >= 6 && !plausibleOpening(opponent, before)) return@repeat
            if (level >= 5 && drawn != null) {
                val discards = standardDiscards(before, lowest)
                // Whoever draws differently from this rarely has that hand.
                if (discards.size != drawn && random.nextInt(10) > 0) return@repeat
                for (i in 0 until discards.size.coerceAtMost(drawn)) {
                    val index = before.indexOf(discards[i])
                    val from = used + 5 + random.nextInt((pool.size - used - 5).coerceAtLeast(1))
                    if (index >= 0 && from < pool.size) before[index] = pool[from]
                }
            }
            if (level >= 5 && bets.isNotEmpty()) {
                val p = table5.percentile(evaluator.evaluate(before))
                // Whoever bets usually has the hand; whoever bets big, even more.
                val bluffing = if (level >= 6) 0.05 + 0.15 * (profile.aggression - 1.0).coerceIn(0.0, 1.0) else 0.12
                val likely = if (p > 0.8) 1.0 else if (p > 0.6) 0.5 else bluffing
                if (random.nextDouble() > likely) return@repeat
            }
            return before
        }
        return pool.copyOfRange(used, (used + 5).coerceAtMost(pool.size)).takeIf { it.size == 5 }
    }

    /**
     * The first round speaks clearly: the opener had the requirement, a raiser rarely had little, a caller usually
     * had something.
     */
    private fun plausibleOpening(opponent: Int, before: IntArray): Boolean {
        val first = view.history.filter { it.seat == opponent && it.street == Street.FIRST }
        if (opponent == view.opener && !couldOpen(before, view.passedOut)) return false
        val raised = first.any { it.kind == MoveKind.RAISE }
        val called = first.any { it.kind == MoveKind.CALL }
        if (!raised && !called) return true
        val strength = table5.percentile(evaluator.evaluate(before))
        val needed = if (raised) 0.8 else 0.5
        return strength >= needed || random.nextInt(8) == 0
    }

    private fun couldOpen(codes: IntArray, passedOut: Int): Boolean {
        val requirement = 11 + passedOut % 3
        val counts = IntArray(15)
        codes.forEach { counts[valueOf(it)]++ }
        if ((requirement..14).any { counts[it] >= 2 }) return true
        if (evaluator.evaluate(codes).category >= HandCategory.TWO_PAIR) return true
        return codes.groupBy(::suitOf).values.any { suited ->
            suited.map(::valueOf).filter { it != 14 }.sorted().windowed(4).any { it.last() - it.first() == 3 }
        }
    }

    /** The chance of winning at showdown, against hands compatible with what the others did. */
    fun equity(): Double {
        val pool = deck.filter { code -> hand.none { it == code } && view.discarded.none { encode(it) == code } }.toIntArray()
        val mine = evaluator.evaluate(hand)
        var won = 0.0
        var counted = 0
        repeat(samples / 2) {
            val hands = HashMap<Int, ItalianHand>()
            hands[table.seat] = mine
            var used = 0
            for (opponent in table.opponents) {
                val theirs = opponentHand(opponent, pool, used) ?: continue
                used += 5
                hands[opponent] = evaluator.evaluate(theirs)
            }
            val winners = evaluator.winners(hands)
            counted++
            if (table.seat in winners) won += 1.0 / winners.size
        }
        return if (counted == 0) 0.5 else won / counted
    }

    private fun second(): PokerAction {
        val category = evaluator.evaluate(hand).category
        if (level <= 2) {
            return when {
                table.toCall == 0 -> if (category >= HandCategory.TWO_PAIR && level == 2) table.raise(0.5) else {
                    if (level == 1 && chance(0.15)) table.raise(0.5) else table.call()
                }
                level == 1 -> if (chance(0.25)) table.fold() else table.call()
                category >= HandCategory.PAIR && table.toCall <= table.pot / 2 -> table.call()
                else -> table.fold()
            }
        }
        val equity = if (level >= 4) equity() else strength.pow(table.opponents.size.toDouble())
        val folding = table.opponents.map { profile(it).folding }.average().takeUnless { it.isNaN() } ?: 0.4
        val aggression = table.opponents.map { profile(it).aggression }.average().takeUnless { it.isNaN() } ?: 1.0
        // Standing pat tells of a strong hand: a credible bluff.
        val standingPat = view.drawn[table.seat] == 0
        val base = if (standingPat) style.patBluff else style.bluff
        val bluffRate = if (level >= 6) (base + (folding - 0.35) * 0.6).coerceIn(0.02, 0.6) else base
        val valueBar = if (level >= 6) style.value + (folding - 0.4) * 0.2 else style.value
        if (table.toCall == 0) {
            return when {
                equity > valueBar -> table.raise(if (equity > 0.85) 1.0 else 0.6)
                equity < 0.3 && chance(bluffRate) -> table.raise(if (standingPat) 1.0 else 0.7)
                else -> table.call()
            }
        }
        val margin = if (level >= 6) (style.margin - (aggression - 1.0) * 0.06).coerceIn(-0.1, 0.2) else style.margin
        return when {
            equity > 0.87 -> table.raise(1.0)
            equity > table.potOdds + margin -> table.call()
            level >= 5 && equity < 0.2 && standingPat && chance(bluffRate * 0.25) -> table.raise(1.0)
            else -> table.fold()
        }
    }

    private companion object {
        val AGGRESSIVE = setOf(MoveKind.BET, MoveKind.RAISE)
    }
}
