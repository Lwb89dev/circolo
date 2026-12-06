package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.ai.MonteCarlo
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataRules
import io.github.lwb89dev.circolo.chiamata.ChiamataState
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import kotlin.random.Random

/** The suit that would make the best trumps for this hand, and how good the hand is as a whole. */
internal class HandView(private val hand: List<Card>) {
    private fun suitValue(suit: Suit): Int {
        val own = hand.filter { it.suit == suit }
        // Length counts a lot: trumps are what wins tricks; the high ones count most.
        return own.size * 4 + own.sumOf { BriscolaValues.strength(it) } + if (own.count { BriscolaValues.isCarico(it) } == 2) 6 else 0
    }

    val trump: Suit = Suit.entries.maxBy(::suitValue)

    /** Points in hand plus a bonus for a good suit: around 24 is average, 40 and more is a hand to bid on. */
    val worth: Int = hand.sumOf(BriscolaValues::points) + hand.count { it.suit == trump } * 3
}

/**
 * Cards worth calling in a given suit: the best one the player does not hold. If the player holds all the top cards
 * the next one will do.
 */
internal fun bestMissing(hand: List<Card>, suit: Suit, deck: List<Card>): Card? = deck
    .filter { it.suit == suit && hand.none { own -> own.id == it.id } }
    .maxByOrNull(BriscolaValues::strength)

/** Plays the hand out to the end and returns the points of the caller's side. */
internal fun pointsOf(world: ChiamataState, model: ChiamataWorld, random: Random): Int {
    var state = world
    while (model.player(state) >= 0) state = model.next(state, model.policy(state, random))
    return requireNotNull(state.lastHand).points
}

/**
 * Sizes up the calls by simulation: for each, the points the caller's side takes in worlds dealt at random.
 */
internal class CallEvaluator(
    private val observation: ChiamataObservation,
    private val budget: ThinkingBudget,
    private val random: Random,
    private val baseWorlds: Int,
) {
    private val deck = ChiamataRules.deck(observation.config)
    private val model = ChiamataWorld(noise = 0.05)

    /** Calls to try: the best card missing from each suit; with [alone], also the player's own strongest cards. */
    fun candidates(alone: Boolean): List<Card> {
        val others = Suit.entries.mapNotNull { bestMissing(observation.hand, it, deck) }
        if (!alone) return others
        val own = observation.hand.sortedByDescending(BriscolaValues::strength).take(OWN_CALLS)
        return others + own
    }

    /** The points taken by the caller's side in each simulated world, for every candidate. */
    fun points(candidates: List<Card>, bid: Int): Map<Card, List<Int>> {
        val determinizer = Determinizer(observation)
        val clock = budget.clock()
        val results = candidates.associateWith { ArrayList<Int>() }
        val worlds = budget.iterations(baseWorlds)
        var done = 0
        while (done < worlds && !(done > 0 && clock.expired())) {
            val states = determinizer.forCalls(random, observation.seat, candidates, bid)
            candidates.forEachIndexed { index, card -> results.getValue(card).add(pointsOf(states[index], model, random)) }
            done++
        }
        return results
    }

    private companion object {
        const val OWN_CALLS = 2
    }
}

/** How many points the side can count on: a bit below the median, since the simulated partner plays too well. */
internal fun sustainable(points: List<Int>): Int {
    if (points.isEmpty()) return 0
    val sorted = points.sorted()
    return (sorted[(sorted.size * QUANTILE).toInt().coerceAtMost(sorted.size - 1)] - RISK).coerceIn(0, ChiamataConfig.MAX_BID)
}

private const val QUANTILE = 0.4
private const val RISK = 4

/** Chooses the bid (or to pass) from the hand alone, without simulating. */
internal fun heuristicBid(observation: ChiamataObservation, random: Random, eager: Boolean): ChiamataAction {
    val seat = observation.seat
    val lowest = ChiamataRules.lowestBid(asState(observation))
    val forced = observation.highBid == null && observation.passed.count { !it } == 1
    val view = HandView(observation.hand)
    // The value of the hand sets the highest bid worth making.
    val limit = ChiamataConfig.MIN_BID + (view.worth - THRESHOLD) * 2
    val want = if (eager) limit >= lowest else limit >= lowest && random.nextInt(100) < 70
    return when {
        want || forced -> ChiamataAction.Bid(seat, lowest + if (want && limit > lowest) random.nextInt(minOf(3, limit - lowest + 1)) else 0)
        else -> ChiamataAction.Pass(seat)
    }
}

private const val THRESHOLD = 38

/** The auction only needs who has passed and the last bid: enough to ask the rules what is legal. */
internal fun asState(observation: ChiamataObservation): ChiamataState = ChiamataState(
    config = observation.config,
    passed = observation.passed,
    highBid = observation.highBid,
    highBidder = observation.highBidder,
)

/** The bid and the call of a simulating player. */
internal fun simulatedBid(
    observation: ChiamataObservation,
    budget: ThinkingBudget,
    random: Random,
    worlds: Int,
): ChiamataAction {
    val seat = observation.seat
    val lowest = ChiamataRules.lowestBid(asState(observation))
    val forced = observation.highBid == null && observation.passed.count { !it } == 1
    val evaluator = CallEvaluator(observation, budget, random, worlds)
    val results = evaluator.points(evaluator.candidates(alone = false), bid = lowest)
    val limit = results.values.maxOf { sustainable(it) }
    return when {
        limit >= lowest && lowest <= ChiamataConfig.MAX_BID ->
            ChiamataAction.Bid(seat, minOf(limit, lowest + random.nextInt(STEP)))
        forced -> ChiamataAction.Bid(seat, lowest)
        else -> ChiamataAction.Pass(seat)
    }
}

private const val STEP = 4

/** The card to call once the auction is won. */
internal fun simulatedCall(
    observation: ChiamataObservation,
    budget: ThinkingBudget,
    random: Random,
    worlds: Int,
    alone: Boolean,
): ChiamataAction {
    val bid = requireNotNull(observation.highBid)
    val evaluator = CallEvaluator(observation, budget, random, worlds)
    val candidates = evaluator.candidates(alone)
    val results = evaluator.points(candidates, bid)
    fun made(card: Card): Double = results.getValue(card).let { list -> list.count { it >= bid } / list.size.toDouble() }
    val own = candidates.filter { c -> observation.hand.any { it.id == c.id } }
    // Alone only when it is clearly better than the best call that brings in a partner.
    val partnered = candidates.filterNot { it in own }
    val best = partnered.maxBy { made(it) + results.getValue(it).average() / SCALE }
    val solo = own.maxByOrNull { made(it) }
    val card = if (solo != null && made(solo) > made(best) + ALONE_MARGIN) solo else best
    return ChiamataAction.Call(observation.seat, card.id)
}

/** The same without simulating: the best card the caller lacks in the best trump suit. */
internal fun heuristicCall(observation: ChiamataObservation): ChiamataAction {
    val deck = ChiamataRules.deck(observation.config)
    val view = HandView(observation.hand)
    val card = bestMissing(observation.hand, view.trump, deck)
        ?: Suit.entries.firstNotNullOf { bestMissing(observation.hand, it, deck) }
    return ChiamataAction.Call(observation.seat, card.id)
}

/** Picks the move with [MonteCarlo] over compatible worlds. */
internal fun searchedPlay(
    observation: ChiamataObservation,
    budget: ThinkingBudget,
    random: Random,
    worlds: Int,
): ChiamataAction {
    val candidates: List<ChiamataAction> = observation.legalPlays()
    if (candidates.size == 1) return candidates[0]
    val determinizer = Determinizer(observation)
    val trump = requireNotNull(observation.trumpSuit)
    val allies = knownAllies(observation)
    val unseen = observation.unseen()
    val byId = observation.hand.associateBy { it.id }
    return MonteCarlo.choose(
        model = ChiamataWorld(noise = 0.0),
        seat = observation.seat,
        candidates = candidates,
        worlds = budget.iterations(worlds),
        sample = determinizer::sample,
        clock = budget.clock(),
        random = random,
        prior = { action ->
            val card = byId.getValue((action as ChiamataAction.Play).card)
            playPrior(card, observation.current, trump, allies, observation.config.players, unseen)
        },
    )
}

private const val SCALE = 1000.0
private const val ALONE_MARGIN = 0.15
