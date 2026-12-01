package io.github.lwb89dev.circolo.burraco.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoPhase
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.burraco.BurracoState
import io.github.lwb89dev.circolo.burraco.Meld
import io.github.lwb89dev.circolo.burraco.MeldFinder
import io.github.lwb89dev.circolo.burraco.Melds
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.math.abs
import kotlin.random.Random

/**
 * The weights of Expert and Master. They differ between two players and pairs: always picking up the pile pays off
 * one against one, but not with four (see AI_DESIGN).
 */
internal data class Weights(
    /** Cost of spending a wild card that does not complete a burraco. */
    val wild: Double = 60.0,
    /** Cost of dirtying a clean meld that could have become a burraco. */
    val dirty: Double = 60.0,
    /** How much it matters to discard a card that fits an opposing meld. */
    val danger: Double = 40.0,
    /** A pile of at least [always] cards is picked up anyway. */
    val always: Double = 100.0,
    /** Otherwise: useful cards, minus [junk] for each useless one, above [take]. */
    val take: Double = 0.0,
    val junk: Double = 1.0,
    /** With the other pair close to going out, the largest pile that is still picked up. */
    val urgentPile: Double = 100.0,
    /** How strongly nearby cards in hand hold back a discard. */
    val keep: Double = 12.0,
    /** Weight of points in the discard when there is no hurry. */
    val points: Double = 0.2,
    /** Bonus (or, if negative, penalty) for related cards already in the pile. */
    val pile: Double = 1.5,
    /** How much reaching the pozzetto is worth. */
    val pozzetto: Double = 80.0,
    /** Bonus for each card added to a meld that is approaching 7. */
    val growth: Double = 6.0,
) {
    companion object {
        fun of(level: Difficulty, players: Int): Weights {
            val master = level >= Difficulty.MASTER
            return when {
                players == 2 && master -> Weights(always = 2.0, wild = 120.0, keep = -6.0, pile = -25.0)
                players == 2 -> Weights(always = 2.0)
                master -> Weights(wild = 20.0, dirty = 0.0, growth = 20.0, junk = 0.2, pile = -10.0, points = -0.2)
                else -> Weights()
            }
        }
    }
}

/** Decides one move at a time, looking only at the observation of its own seat. */
internal class Player(
    private val observation: BurracoObservation,
    private val level: Difficulty,
    private val random: Random,
    private val weights: Weights = Weights.of(level, observation.config.players),
) {
    private val state: BurracoState = observation.asState()
    private val seat = observation.seat
    private val side = observation.side
    private val hand = observation.hand
    private val own = observation.melds.filter { it.side == side }
    private val theirs = observation.melds.filter { it.side != side }
    private val taken = observation.taken[side]

    /** The other pair can go out soon: better to unload everything. */
    private val urgent: Boolean = observation.taken[1 - side] &&
        theirs.any { it.burraco != null } &&
        observation.handSizes.indices.any { observation.config.side(it) != side && observation.handSizes[it] <= 4 }

    private fun legal(action: BurracoAction): Boolean = BurracoRules.apply(state, action) is Outcome.Accepted

    fun decide(): BurracoAction = if (observation.phase == BurracoPhase.DRAW) draw() else play()

    // --- Draw or pick up ------------------------------------------------------

    private fun draw(): BurracoAction {
        val stock = BurracoAction.DrawStock(seat)
        val take = BurracoAction.TakeDiscard(seat)
        if (!legal(stock)) return take
        if (!legal(take)) return stock
        val worth = when (level) {
            Difficulty.BEGINNER -> random.nextInt(10) < 4 && observation.topDiscard()?.let(::usableNow) == true
            Difficulty.CASUAL -> observation.topDiscard()?.let(::usableNow) == true
            else -> wantsPile()
        }
        return if (worth) take else stock
    }

    /** The card fits at once, or opens a meld with those in hand. */
    private fun usableNow(card: Card): Boolean = own.any { Melds.attach(it, card) != null } ||
        MeldFinder.candidates(hand + card).any { meld -> meld.cards.any { it.id == card.id } }

    /**
     * The pile is almost always picked up: more cards mean more melds (in the benchmark it is the choice that weighs
     * most). A single card is taken only if needed: swapping it for nothing leads nowhere.
     */
    private fun wantsPile(): Boolean {
        val pile = observation.discard
        val single = pile.singleOrNull()
        return when {
            single != null -> Melds.isWild(single) || usableNow(single)
            urgent && pile.size > weights.urgentPile -> false
            pile.size >= weights.always -> true
            else -> usefulness() > weights.take
        }
    }

    /** How many cards of the pile would be needed, minus those that would remain in hand. */
    private fun usefulness(): Double {
        val pile = observation.discard
        val melds = MeldFinder.candidates(hand + pile)
        return pile.sumOf { card ->
            val usable = Melds.isWild(card) || own.any { Melds.attach(it, card) != null } ||
                melds.any { meld -> meld.cards.any { it.id == card.id } }
            if (usable) 1.0 else -weights.junk
        }
    }

    // --- Play -----------------------------------------------------------------

    private fun play(): BurracoAction {
        val action = when (level) {
            Difficulty.BEGINNER -> if (random.nextInt(10) < 8) options().randomOrNull(random) else null
            Difficulty.CASUAL -> options().maxByOrNull { used(it).size * 100 + used(it).sumOf(Melds::cardPoints) }
            else -> best()
        }
        return action ?: discard()
    }

    /** Legal openings and lay-offs. */
    private fun options(): List<BurracoAction> {
        val actions = ArrayList<BurracoAction>()
        MeldFinder.candidates(hand).forEach { meld -> actions.add(BurracoAction.Lay(seat, meld.cards.map { it.id })) }
        for (meld in own) {
            hand.distinctBy { it.face }.forEach { actions.add(BurracoAction.Attach(seat, meld.id, listOf(it.id))) }
        }
        return actions.filter(::legal)
    }

    private fun used(action: BurracoAction): List<Card> = when (action) {
        is BurracoAction.Lay -> hand.filter { it.id in action.cards }
        is BurracoAction.Attach -> hand.filter { it.id in action.cards }
        else -> emptyList()
    }

    private fun best(): BurracoAction? = options()
        .map { it to value(it) }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first

    private fun value(action: BurracoAction): Double {
        val outcome = BurracoRules.apply(state, action) as Outcome.Accepted
        val result: Meld = outcome.events.firstNotNullOf { event ->
            when (event) {
                is BurracoEvent.Laid -> event.meld
                is BurracoEvent.Attached -> event.meld
                else -> null
            }
        }
        val before = (action as? BurracoAction.Attach)?.let { attach -> own.first { it.id == attach.meld } }
        val cards = used(action)
        var value = cards.sumOf(Melds::cardPoints).toDouble()
        val gain = (result.burraco?.points ?: 0) - (before?.burraco?.points ?: 0)
        value += gain
        // A long meld is a burraco on the way.
        if (result.cards.size in 4..6) value += (result.cards.size - (before?.cards?.size ?: 2)) * weights.growth

        val left = hand.size - cards.size
        val toPozzetto = !taken && left <= 1
        val spendsWild = result.wild?.let { index -> cards.any { it.id == result.cards[index].id } } == true
        if (spendsWild && !urgent && !toPozzetto && gain <= 0) {
            var cost = weights.wild
            if (result.cards.size >= 6) cost /= 2
            if (before != null && before.wild == null && before.cards.size >= 4) cost += weights.dirty
            value -= cost
        }
        // A dirtied burraco is worth less than the clean one that could have been made.
        if (gain < 0) value += gain
        if (toPozzetto) value += weights.pozzetto
        if (urgent) value += cards.sumOf(Melds::cardPoints)
        return value
    }

    // --- Discard --------------------------------------------------------------

    private fun discard(): BurracoAction {
        val legalCards = hand.filter { legal(BurracoAction.Discard(seat, it.id)) }
        check(legalCards.isNotEmpty()) { "no legal discard" }
        val card = when (level) {
            // Sometimes it thinks about the discard, sometimes it throws a random card.
            Difficulty.BEGINNER -> if (random.nextBoolean()) {
                legalCards.maxBy { casualScore(it) }
            } else {
                legalCards.filterNot(Melds::isWild).ifEmpty { legalCards }.random(random)
            }
            Difficulty.CASUAL -> legalCards.maxBy { casualScore(it) }
            else -> legalCards.maxBy { expertScore(it) }
        }
        return BurracoAction.Discard(seat, card.id)
    }

    private fun partners(card: Card): Int = hand.count { it.id != card.id && related(it, card) }

    private fun casualScore(card: Card): Double =
        if (Melds.isWild(card)) -1_000.0 else Melds.cardPoints(card) * 0.3 - partners(card) * 10.0

    private fun expertScore(card: Card): Double {
        if (Melds.isWild(card)) return -1_000.0 - Melds.cardPoints(card)
        var score = -partners(card) * weights.keep
        // Close to one of its own melds: it could fit in soon.
        if (own.any { near(it, card) }) score -= 10.0
        if (theirs.any { Melds.attach(it, card) != null }) score -= weights.danger
        val next = (seat + 1) % observation.config.players
        if (observation.config.side(next) != side) {
            score -= observation.known[next].count { related(it, card) } * 8.0
        }
        // Whoever picks up takes the whole pile: related cards already there count.
        score += observation.discard.count { related(it, card) } * weights.pile
        score += Melds.cardPoints(card) * if (urgent) 2.0 else weights.points
        return score
    }

    private fun near(meld: Meld, card: Card): Boolean {
        if (Melds.attach(meld, card) != null) return true
        val position = card.rank?.let(Melds::position) ?: return false
        return meld.suit == card.suit && (position == meld.low - 2 || position == meld.high + 2)
    }

    private fun related(a: Card, b: Card): Boolean {
        if (Melds.isWild(a) || Melds.isWild(b)) return false
        if (a.rank == b.rank) return true
        if (a.suit != b.suit) return false
        val first = Melds.position(a.rank!!)
        val second = Melds.position(b.rank!!)
        if (abs(first - second) in 1..2) return true
        // The ace also pairs with queen and king.
        return (a.rank == Rank.ACE && second >= Melds.ACE_HIGH - 2) || (b.rank == Rank.ACE && first >= Melds.ACE_HIGH - 2)
    }
}
