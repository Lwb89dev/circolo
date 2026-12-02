package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.scala40.MeldFinder
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaState
import kotlin.random.Random

/** Decides one move at a time, looking only at the observation of its own seat. */
internal class Player(
    private val observation: ScalaObservation,
    private val level: Difficulty,
    private val random: Random,
) {
    private val state: ScalaState = observation.asState()
    private val seat = observation.seat
    private val hand = observation.hand
    private val opened = observation.opened[seat]

    private fun legal(action: ScalaAction): Boolean = ScalaRules.apply(state, action) is Outcome.Accepted

    fun decide(): ScalaAction = if (observation.phase == ScalaPhase.DRAW) draw() else play()

    // --- Draw ----------------------------------------------------------------

    private fun draw(): ScalaAction {
        val stock = ScalaAction.DrawStock(seat)
        val take = ScalaAction.DrawDiscard(seat)
        val top = observation.topDiscard()
        if (top == null || !legal(take)) return stock
        val worth = when (level) {
            Difficulty.BEGINNER -> false
            // Takes from the discard pile only if it makes a new meld at once.
            Difficulty.CASUAL -> MeldFinder.candidates(hand + top).any { m -> m.cards.any { it.id == top.id } }
            else -> {
                // Worth it if, once the worst card is removed, the hand improves noticeably.
                val now = HandValue.distance(hand, observation.melds, opened)
                val after = hand.minOf { drop -> HandValue.distance(hand - drop + top, observation.melds, opened) }
                after < now - 5
            }
        }
        return if (worth || !legal(stock)) take else stock
    }

    // --- Play ----------------------------------------------------------------

    private fun play(): ScalaAction {
        // Going out ends the hand: when a way exists, it beats every other consideration (holding back a joker or a
        // card useful later included).
        if (level >= Difficulty.EXPERT) goingOut()?.let { return it }
        if (observation.obligations.isNotEmpty()) return useObligation()
        if (level != Difficulty.BEGINNER || random.nextInt(10) < 6) {
            opening()?.let { return it }
            if (opened) {
                if (level >= Difficulty.EXPERT) swap()?.let { return it }
                meld()?.let { return it }
                attach()?.let { return it }
            }
        }
        return discard()
    }

    /**
     * The first move of a sequence of lay-downs and lay-offs that leaves a single card to discard, which is going out.
     * It looks only a few moves ahead and stops at [GO_OUT_NODES] positions: the cost stays a fraction of a millisecond.
     */
    private fun goingOut(): ScalaAction? {
        if (hand.size < 2 || hand.size > GO_OUT_HAND) return null
        var budget = GO_OUT_NODES
        fun reaches(position: ScalaState, depth: Int): Boolean {
            if (position.hands[seat].size == 1) return position.obligations.isEmpty() && ScalaRules.canClose(position)
            if (depth == 0) return false
            val size = position.hands[seat].size
            return ScalaRules.legalActions(position).any { action ->
                if (action is ScalaAction.Discard || budget-- <= 0) return@any false
                val next = (ScalaRules.apply(position, action) as? Outcome.Accepted)?.state ?: return@any false
                next.hands[seat].size < size && reaches(next, depth - 1)
            }
        }
        return ScalaRules.legalActions(state).firstOrNull { action ->
            if (action is ScalaAction.Discard) return@firstOrNull false
            val next = (ScalaRules.apply(state, action) as? Outcome.Accepted)?.state ?: return@firstOrNull false
            next.hands[seat].size < hand.size && reaches(next, GO_OUT_DEPTH - 1)
        }
    }

    /** The card taken from the pile or the recovered joker must be put on the table. */
    private fun useObligation(): ScalaAction {
        val options = ScalaRules.legalActions(state).filter { action ->
            action !is ScalaAction.Discard && uses(action, observation.obligations)
        }
        // A new meld is better than a lay-off.
        return options.maxByOrNull { if (it is ScalaAction.Lay) 2 else if (it is ScalaAction.Attach) 1 else 0 }
            ?: ScalaRules.legalActions(state).first()
    }

    private fun uses(action: ScalaAction, ids: List<io.github.lwb89dev.circolo.cards.CardId>): Boolean = when (action) {
        is ScalaAction.Lay -> action.melds.any { spec -> spec.cards.any { it in ids } }
        is ScalaAction.Attach -> action.card in ids
        is ScalaAction.Swap -> action.card in ids
        else -> false
    }

    private fun opening(): ScalaAction? {
        if (opened) return null
        val best = MeldFinder.best(hand, ScalaRules.keepAtLeast(state))
        if (best.sumOf { it.points } < ScalaConfig.OPENING) return null
        return ScalaAction.Lay(seat, best.map(MeldFinder::spec)).takeIf(::legal)
    }

    private fun meld(): ScalaAction? {
        // The joker is spent willingly only when it helps towards going out.
        val spendJoker = hand.size <= 6 || level <= Difficulty.CASUAL
        return MeldFinder.candidates(hand)
            .filter { spendJoker || !it.hasJoker || it.cards.size >= 4 }
            .sortedByDescending { it.cards.sumOf(Melds::handPoints) }
            .map { ScalaAction.Lay(seat, listOf(MeldFinder.spec(it))) }
            .firstOrNull(::legal)
    }

    private fun attach(): ScalaAction? {
        val keepJoker = hand.size > 3 && level >= Difficulty.EXPERT
        for (card in hand.sortedByDescending(Melds::handPoints)) {
            if (card.isJoker && keepJoker) continue
            // A card useful to a meld in hand can be kept one more round.
            if (level >= Difficulty.EXPERT && hand.size > 4 && potential(card) >= 3.0) continue
            for (meld in observation.melds) {
                val action = ScalaAction.Attach(seat, meld.id, card.id)
                if (legal(action)) return action
            }
        }
        return null
    }

    private fun swap(): ScalaAction? {
        for (meld in observation.melds.filter { it.hasJoker }) {
            for (card in hand) {
                val action = ScalaAction.Swap(seat, meld.id, card.id)
                if (legal(action)) return action
            }
        }
        return null
    }

    // --- Discard -------------------------------------------------------------

    private fun discard(): ScalaAction {
        val legalCards = hand.filter { legal(ScalaAction.Discard(seat, it.id)) }
        check(legalCards.isNotEmpty()) { "no legal discard" }
        val card = when (level) {
            Difficulty.BEGINNER -> {
                val plain = legalCards.filterNot { it.isJoker }.ifEmpty { legalCards }
                // Once open, throw the heavy cards; before that, a random one (high cards help reach 40).
                if (opened) plain.sortedByDescending(Melds::handPoints).take(4).random(random) else plain.random(random)
            }
            Difficulty.CASUAL -> legalCards.maxBy { casualScore(it) }
            // Master and Champion are not yet distinct from Expert: see AI_BENCHMARKS.
            else -> legalCards.maxBy { expertScore(it) }
        }
        return ScalaAction.Discard(seat, card.id)
    }

    /** Higher = more to be discarded: high cards that pair with nothing. */
    private fun casualScore(card: Card): Double {
        if (card.isJoker) return -1_000.0
        val partner = hand.any { it.id != card.id && related(card, it) }
        // Before opening, high cards are needed to reach 40: discard the low ones.
        val points = if (opened) Melds.handPoints(card) else 12 - Melds.handPoints(card)
        return points - if (partner) 12.0 else 0.0
    }

    /** How many unseen cards would complete a meld with [card] and a companion. */
    private fun potential(card: Card): Double {
        if (card.isJoker) return 100.0
        val unseen = observation.unseen()
        var best = 0
        for (other in hand) {
            if (other.id == card.id || !related(card, other)) continue
            val outs = unseen.count { third -> Melds.of(listOf(card, other, third).sortedBy { it.rank?.let(Melds::position) ?: 0 }) != null }
            best = maxOf(best, outs)
        }
        // A ready meld counts much more.
        val ready = MeldFinder.candidates(hand).any { m -> m.cards.any { it.id == card.id } }
        return best * 1.0 + if (ready) 12.0 else 0.0
    }

    private fun expertScore(card: Card): Double {
        if (card.isJoker) return -1_000.0
        // When someone is about to go out it becomes urgent to get rid of heavy cards.
        val urgent = observation.handSizes.filterIndexed { i, _ -> i != seat && observation.active[i] }.any { it <= 4 }
        val weight = when {
            urgent -> Melds.handPoints(card) * 1.5
            opened -> Melds.handPoints(card) * 0.6
            // Opening needs high cards.
            else -> -Melds.handPoints(card) * 0.3
        }
        // Do not give the next player cards close to those they took from the pile.
        val next = (1 until observation.config.players).map { (seat + it) % observation.config.players }
            .first { observation.active[it] }
        val gift = if (observation.known[next].any { related(it, card) }) 8.0 else 0.0
        return weight - potential(card) * 1.4 - gift
    }

    private companion object {
        /** Beyond this many cards in hand going out is not within reach in a few moves. */
        const val GO_OUT_HAND = 10
        const val GO_OUT_DEPTH = 5
        const val GO_OUT_NODES = 400
    }
}
