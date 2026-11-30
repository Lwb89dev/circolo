package io.github.lwb89dev.circolo.tressette.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteValues
import io.github.lwb89dev.circolo.tressette.TrickPlay
import kotlin.random.Random

/** Ciò che serve per scegliere una carta: la propria mano e le informazioni pubbliche. */
internal class Situation(
    val seat: Int,
    val players: Int,
    /** Le carte che si possono giocare adesso. */
    val playable: List<Card>,
    val hand: List<Card>,
    val current: List<TrickPlay>,
    /** Carte non ancora giocate da nessuno, escluse le proprie. */
    val outstanding: List<Card>,
    /** Semi che ciascun posto sicuramente non ha. */
    val voids: List<Set<Suit>>,
    /** Il seme che il compagno ha chiesto bussando, se non è stato ancora ripreso. */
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

    /** Nessuna carta ancora in giro dello stesso seme è più alta. */
    fun isBoss(card: Card): Boolean =
        outstanding.none { it.suit == card.suit && TressetteValues.strength(it) > TressetteValues.strength(card) }

    private val opponentsAfter: List<Int>
        get() = (1 until players - current.size).map { (seat + it) % players }.filter { it % 2 != seat % 2 }

    /**
     * Probabilità che un avversario ancora da giocare abbia una carta del seme
     * superiore a [card] e che quindi la presa se ne vada.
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

/** Livello 1: una carta giocabile a caso. */
internal fun beginnerChoice(s: Situation, random: Random): Card = s.playable[random.nextInt(s.playable.size)]

private fun cheapest(cards: List<Card>): Card =
    cards.minWith(compareBy<Card>({ TressetteValues.thirds(it) }, { TressetteValues.strength(it) }))

/** Livello 2: guarda solo la presa in tavola. */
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

/** Quanto conviene separarsi da [card] adesso: i comandi si tengono. */
private fun keeping(s: Situation, card: Card): Double = when {
    TressetteValues.strength(card) == 10 -> 3.0
    TressetteValues.strength(card) == 9 -> 2.0
    s.isBoss(card) -> 1.0
    else -> TressetteValues.strength(card) * 0.05
}

/** Tra [cards], quella che porta più punti spendendo meno comando. */
private fun richest(s: Situation, cards: List<Card>): Card =
    cards.maxBy { TressetteValues.thirds(it) - keeping(s, it) * 0.5 }

/** Uscita: conta ciò che si sa dei semi altrui; nel dubbio, carta povera dal seme lungo. */
private fun lead(s: Situation): Card {
    // In due, se l'avversario non ha un seme, ogni carta di quel seme è una presa certa.
    if (s.players == 2) {
        val opponent = (s.seat + 1) % s.players
        s.playable.filter { it.suit in s.voids[opponent] }.takeIf { it.isNotEmpty() }?.let { return richest(s, it) }
    }
    // Il compagno ha bussato: si torna nel suo seme.
    s.partnerSuit?.let { suit -> s.playable.filter { it.suit == suit }.takeIf { it.isNotEmpty() } }
        ?.let { cards -> return cards.firstOrNull(s::isBoss) ?: cheapest(cards) }
    return casualChoice(s)
}

/**
 * Livello 3: come l'Occasionale, ma conta le carte. Dà punti al compagno quando
 * la presa è sua, incassa gli assi sicuri, non spreca tre e due per niente,
 * risponde al «busso». Le varianti provate sono in `docs/AI_BENCHMARKS.md`.
 */
internal fun expertChoice(s: Situation, random: Random? = null): Card {
    // In simulazione un poco di varietà.
    if (random != null && random.nextDouble() < 0.08) return s.playable[random.nextInt(s.playable.size)]
    if (s.leading) return lead(s)
    // Se il compagno ha bussato in questa presa, si gioca la carta più alta del seme.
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

/** Preferenza dell'Esperto, usata come lieve vantaggio nella ricerca. */
internal fun expertScore(s: Situation, card: Card): Double =
    if (card == expertChoice(s)) 1.0 else -TressetteValues.thirds(card) * 0.1

/** Il segno che accompagna un'uscita, per i livelli che ne fanno uso. */
internal fun signalFor(card: Card, seat: Int, legal: List<TressetteAction.Play>): Signal? {
    val allowed = legal.filter { it.card == card.id && it.seat == seat }.mapNotNull { it.signal }
    return when {
        Signal.VOLO in allowed -> Signal.VOLO
        Signal.BUSSO in allowed && TressetteValues.strength(card) <= 7 -> Signal.BUSSO
        else -> null
    }
}
