package io.github.lwb89dev.circolo.tressette.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteValues
import io.github.lwb89dev.circolo.tressette.TrickPlay
import kotlin.random.Random

/** What is needed to choose a card: your own hand and the public information. */
internal class Situation(
    val seat: Int,
    val players: Int,
    /** The cards that can be played now. */
    val playable: List<Card>,
    val hand: List<Card>,
    val current: List<TrickPlay>,
    /** Cards not yet played by anyone, excluding one's own. */
    val outstanding: List<Card>,
    /** Suits each seat is certain not to have. */
    val voids: List<Set<Suit>>,
    /** The suit the partner asked for by knocking, if it has not been led back yet. */
    val partnerSuit: Suit?,
    val handSizes: List<Int>,
) {
    val leading: Boolean get() = current.isEmpty()
    val best: TrickPlay? get() = if (leading) null else TressetteValues.winning(current)
    val trickThirds: Int get() = current.sumOf { TressetteValues.thirds(it.card) }
    val lastToPlay: Boolean get() = current.size == players - 1
    val partner: Int get() = (seat + 2) % players
    val partnerWinning: Boolean get() = players == 4 && best?.seat == partner

    fun takesLead(card: Card): Boolean {
        val top = best ?: return true
        return card.suit == current.first().card.suit && TressetteValues.strength(card) > TressetteValues.strength(top.card)
    }

    /** No card of the same suit still around is higher. */
    fun isBoss(card: Card): Boolean =
        outstanding.none { it.suit == card.suit && TressetteValues.strength(it) > TressetteValues.strength(card) }

    private val opponentsAfter: List<Int>
        get() = (1 until players - current.size).map { (seat + it) % players }.filter { it % 2 != seat % 2 }

    /**
     * Probability that an opponent still to play holds a card of the suit higher than [card] and so the trick gets
     * away.
     */
    fun beatRisk(card: Card): Double {
        val suit = if (leading) card.suit!! else current.first().card.suit!!
        val higher = outstanding.count { it.suit == suit && TressetteValues.strength(it) > TressetteValues.strength(card) }
        if (higher == 0) return 0.0
        val total = outstanding.size
        var none = 1.0
        for (opponent in opponentsAfter) {
            if (suit in voids[opponent]) continue
            val held = minOf(handSizes[opponent], total)
            for (i in 0 until held) none *= maxOf(0, total - higher - i).toDouble() / (total - i)
        }
        return 1.0 - none
    }
}

/** Level 1: a random playable card. */
internal fun beginnerChoice(s: Situation, random: Random): Card = s.playable[random.nextInt(s.playable.size)]

private fun cheapest(cards: List<Card>): Card =
    cards.minWith(compareBy<Card>({ TressetteValues.thirds(it) }, { TressetteValues.strength(it) }))

/** Level 2: looks only at the trick on the table. */
internal fun casualChoice(s: Situation): Card {
    if (s.leading) {
        val longest = s.playable.groupBy { it.suit }.values.maxBy { it.size }
        return cheapest(longest)
    }
    if (s.partnerWinning) return cheapest(s.playable)
    val winners = s.playable.filter(s::takesLead)
    val winner = winners.minByOrNull(TressetteValues::strength) ?: return cheapest(s.playable)
    return if (s.trickThirds > 0 || s.lastToPlay) winner else cheapest(s.playable)
}

/** How much it pays to part with [card] now: commanding cards are kept. */
private fun keeping(s: Situation, card: Card): Double = when {
    TressetteValues.strength(card) == 10 -> 3.0
    TressetteValues.strength(card) == 9 -> 2.0
    s.isBoss(card) -> 1.0
    else -> TressetteValues.strength(card) * 0.05
}

/** Among [cards], the one bringing most points while spending least command. */
private fun richest(s: Situation, cards: List<Card>): Card =
    cards.maxBy { TressetteValues.thirds(it) - keeping(s, it) * 0.5 }

/** Leading: what is known of others' suits counts; when in doubt, a poor card from the long suit. */
private fun lead(s: Situation): Card {
    // With two players, if the opponent lacks a suit, every card of that suit is a sure trick.
    if (s.players == 2) {
        val opponent = (s.seat + 1) % s.players
        s.playable.filter { it.suit in s.voids[opponent] }.takeIf { it.isNotEmpty() }?.let { return richest(s, it) }
    }
    // The partner knocked: lead their suit back.
    s.partnerSuit?.let { suit -> s.playable.filter { it.suit == suit }.takeIf { it.isNotEmpty() } }
        ?.let { cards -> return cards.firstOrNull(s::isBoss) ?: cheapest(cards) }
    return casualChoice(s)
}

/**
 * Level 3: like Casual, but counts cards. Gives points to the partner when the trick is theirs, cashes sure aces,
 * does not waste threes and twos for nothing, answers a "busso". The variants tried are in `docs/AI_BENCHMARKS.md`.
 */
internal fun expertChoice(s: Situation, random: Random? = null): Card {
    // A little variety in simulation.
    if (random != null && random.nextDouble() < 0.08) return s.playable[random.nextInt(s.playable.size)]
    if (s.leading) return lead(s)
    // If the partner knocked in this trick, play the highest card of the suit.
    val first = s.current.first()
    if (first.signal == Signal.BUSSO && first.seat == s.partner && s.players == 4) {
        s.playable.filter { it.suit == first.card.suit }.maxByOrNull(TressetteValues::strength)?.let { return it }
    }
    if (s.partnerWinning && (s.lastToPlay || s.beatRisk(s.best!!.card) < 0.25)) {
        val gifts = s.playable.filter { TressetteValues.strength(it) < 9 }
        return if (gifts.isEmpty()) cheapest(s.playable) else richest(s, gifts)
    }
    if (!s.partnerWinning) {
        val ace = s.playable.filter(s::takesLead)
            .firstOrNull { TressetteValues.strength(it) == 8 && s.beatRisk(it) < 0.1 }
        if (ace != null) return ace
    }
    val chosen = casualChoice(s)
    return if (s.takesLead(chosen) && TressetteValues.strength(chosen) >= 9 && s.trickThirds < 2) {
        s.playable.minWith(compareBy<Card>({ TressetteValues.thirds(it) }, { keeping(s, it) }))
    } else {
        chosen
    }
}

/** The Expert's preference, used as a slight bonus in the search. */
internal fun expertScore(s: Situation, card: Card): Double =
    if (card == expertChoice(s)) 1.0 else -TressetteValues.thirds(card) * 0.1

/** The signal that goes with a lead, for the levels that use it. */
internal fun signalFor(card: Card, seat: Int, legal: List<TressetteAction.Play>): Signal? {
    val allowed = legal.filter { it.card == card.id && it.seat == seat }.mapNotNull { it.signal }
    return when {
        Signal.VOLO in allowed -> Signal.VOLO
        Signal.BUSSO in allowed && TressetteValues.strength(card) <= 7 -> Signal.BUSSO
        else -> null
    }
}
