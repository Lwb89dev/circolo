package io.github.lwb89dev.circolo.briscola.ai

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import kotlin.random.Random

/** What is needed to choose a card: your own hand and the table. */
internal class Situation(
    val seat: Int,
    val players: Int,
    val hand: List<Card>,
    val current: List<PlayedCard>,
    val trumpSuit: Suit,
    /** Cards whose position [seat] does not know. */
    val unseen: List<Card>,
    /** Cards per hand (the same for everyone, except for those who have already played). */
    val handSizes: List<Int>,
    val stockSize: Int,
) {
    val leading: Boolean get() = current.isEmpty()
    val best: PlayedCard? get() = if (leading) null else BriscolaValues.winning(current, trumpSuit)
    val trickPoints: Int get() = current.sumOf { BriscolaValues.points(it.card) }
    val partnerWinning: Boolean get() = best.let { it != null && it.seat % 2 == seat % 2 }

    fun isTrump(card: Card): Boolean = card.suit == trumpSuit

    /** [card] would be winning the trick if played now. */
    fun takesLead(card: Card): Boolean = best?.let { BriscolaValues.beats(card, it.card, trumpSuit) } ?: true

    /** Opponents still to play after me. */
    val opponentsAfter: List<Int>
        get() {
            val remaining = players - current.size - 1
            return (1..remaining).map { (seat + it) % players }.filter { it % 2 != seat % 2 }
        }

    /** Probability that an opponent still to play can beat [card], assuming it is winning right now. */
    fun beatRisk(card: Card): Double {
        val opponents = opponentsAfter
        if (opponents.isEmpty()) return 0.0
        val beaters = unseen.count { BriscolaValues.beats(it, card, trumpSuit) }
        if (beaters == 0) return 0.0
        val held = opponents.sumOf { handSizes[it] }
        // Unknown cards are split between the opposing hands and the rest.
        val total = unseen.size
        var none = 1.0
        for (i in 0 until minOf(held, total)) {
            none *= maxOf(0, total - beaters - i).toDouble() / (total - i)
        }
        return 1.0 - none
    }
}

/** Level 1: counts nothing, only takes the most obvious morsels. */
internal fun beginnerChoice(s: Situation, random: Random): Card {
    if (!s.leading && !s.partnerWinning && s.trickPoints >= 10) {
        s.hand.filter { !s.isTrump(it) && s.takesLead(it) }.minByOrNull { BriscolaValues.points(it) }
            ?.let { return it }
    }
    val quiet = s.hand.filterNot(BriscolaValues::isCarico).ifEmpty { s.hand }
    return quiet[random.nextInt(quiet.size)]
}

/** How much it costs to part with [card]: the points and strength lost by playing it. */
private fun cost(s: Situation, card: Card): Double =
    BriscolaValues.points(card) + BriscolaValues.strength(card) * 0.1 +
        if (s.isTrump(card)) 4.0 + BriscolaValues.strength(card) * 0.4 else 0.0

/** Level 2: looks only at the current trick. */
internal fun casualChoice(s: Situation): Card {
    val cheapest = s.hand.minBy { cost(s, it) }
    if (s.leading || s.partnerWinning) return cheapest
    val winner = s.hand.filter(s::takesLead).minByOrNull { cost(s, it) } ?: return cheapest
    val prize = s.trickPoints + BriscolaValues.points(winner)
    return when {
        prize >= 10 -> winner
        prize > 0 && !s.isTrump(winner) -> winner
        else -> cheapest
    }
}

/**
 * Evaluation of the Expert level: the points the team expects to win or give away with this card, minus the value of
 * keeping it for later.
 */
internal fun expertScore(s: Situation, card: Card): Double {
    val points = BriscolaValues.points(card)
    val strength = BriscolaValues.strength(card)
    // Trumps are worth more while there is a deck to draw from, and more with four players: weights chosen by
    // comparing variants with the benchmark.
    val trumpWorth = if (s.players == 4) 6.0 + strength * 1.8 else 3.0 + strength * 0.9
    val keep = when {
        s.isTrump(card) -> trumpWorth * if (s.stockSize > 0) 1.0 else 0.4
        BriscolaValues.isCarico(card) -> 0.0
        else -> strength * 0.08
    }
    // Probability that the trick stays with the team: with my card on top, or left to the partner who is winning it.
    val ours = when {
        s.takesLead(card) -> 1.0 - s.beatRisk(card)
        s.partnerWinning -> 1.0 - s.beatRisk(s.best!!.card)
        else -> 0.0
    }
    return (2 * ours - 1) * (s.trickPoints + points) - keep
}

internal fun expertChoice(s: Situation, random: Random? = null): Card =
    s.hand.maxBy { expertScore(s, it) + (random?.nextDouble()?.times(0.5) ?: 0.0) }
