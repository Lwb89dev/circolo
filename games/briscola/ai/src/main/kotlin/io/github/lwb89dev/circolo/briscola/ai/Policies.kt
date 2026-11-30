package io.github.lwb89dev.circolo.briscola.ai

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import kotlin.random.Random

/** Ciò che serve per scegliere una carta: la propria mano e il tavolo. */
internal class Situation(
    val seat: Int,
    val players: Int,
    val hand: List<Card>,
    val current: List<PlayedCard>,
    val trumpSuit: Suit,
    /** Carte di cui [seat] non conosce la posizione. */
    val unseen: List<Card>,
    /** Carte per mano (uguali per tutti, a meno di chi ha già giocato). */
    val handSizes: List<Int>,
    val stockSize: Int,
) {
    val leading: Boolean get() = current.isEmpty()
    val best: PlayedCard? get() = if (leading) null else BriscolaValues.winning(current, trumpSuit)
    val trickPoints: Int get() = current.sumOf { BriscolaValues.points(it.card) }
    val partnerWinning: Boolean get() = best.let { it != null && it.seat % 2 == seat % 2 }

    fun isTrump(card: Card): Boolean = card.suit == trumpSuit

    /** [card] sarebbe in testa alla presa se giocata ora. */
    fun takesLead(card: Card): Boolean = best?.let { BriscolaValues.beats(card, it.card, trumpSuit) } ?: true

    /** Avversari che devono ancora giocare dopo di me. */
    val opponentsAfter: List<Int>
        get() {
            val remaining = players - current.size - 1
            return (1..remaining).map { (seat + it) % players }.filter { it % 2 != seat % 2 }
        }

    /**
     * Probabilità che un avversario ancora da giocare possa superare [card],
     * considerandola vincente in questo momento.
     */
    fun beatRisk(card: Card): Double {
        val opponents = opponentsAfter
        if (opponents.isEmpty()) return 0.0
        val beaters = unseen.count { BriscolaValues.beats(it, card, trumpSuit) }
        if (beaters == 0) return 0.0
        val held = opponents.sumOf { handSizes[it] }
        // Le carte ignote si dividono tra le mani avversarie e il resto.
        val total = unseen.size
        var none = 1.0
        for (i in 0 until minOf(held, total)) {
            none *= maxOf(0, total - beaters - i).toDouble() / (total - i)
        }
        return 1.0 - none
    }
}

/** Livello 1: non conta nulla, prende solo i bocconi più evidenti. */
internal fun beginnerChoice(s: Situation, random: Random): Card {
    if (!s.leading && !s.partnerWinning && s.trickPoints >= 10) {
        s.hand.filter { !s.isTrump(it) && s.takesLead(it) }.minByOrNull { BriscolaValues.points(it) }
            ?.let { return it }
    }
    val quiet = s.hand.filterNot(BriscolaValues::isCarico).ifEmpty { s.hand }
    return quiet[random.nextInt(quiet.size)]
}

/** Quanto costa separarsi da [card]: i punti e la forza che perde chi la gioca. */
private fun cost(s: Situation, card: Card): Double =
    BriscolaValues.points(card) + BriscolaValues.strength(card) * 0.1 +
        if (s.isTrump(card)) 4.0 + BriscolaValues.strength(card) * 0.4 else 0.0

/** Livello 2: guarda solo la presa in corso. */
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
 * Valutazione del livello Esperto: i punti che la squadra si aspetta di
 * guadagnare o cedere con questa carta, meno il valore di tenerla per dopo.
 */
internal fun expertScore(s: Situation, card: Card): Double {
    val points = BriscolaValues.points(card)
    val strength = BriscolaValues.strength(card)
    // Le briscole valgono di più finché c'è mazzo da pescare, e di più in quattro:
    // pesi scelti confrontando le varianti con il benchmark.
    val trumpWorth = if (s.players == 4) 6.0 + strength * 1.8 else 3.0 + strength * 0.9
    val keep = when {
        s.isTrump(card) -> trumpWorth * if (s.stockSize > 0) 1.0 else 0.4
        BriscolaValues.isCarico(card) -> 0.0
        else -> strength * 0.08
    }
    // Probabilità che la presa resti alla squadra: con la mia carta in testa,
    // oppure lasciata al compagno che la sta vincendo.
    val ours = when {
        s.takesLead(card) -> 1.0 - s.beatRisk(card)
        s.partnerWinning -> 1.0 - s.beatRisk(s.best!!.card)
        else -> 0.0
    }
    return (2 * ours - 1) * (s.trickPoints + points) - keep
}

internal fun expertChoice(s: Situation, random: Random? = null): Card =
    s.hand.maxBy { expertScore(s, it) + (random?.nextDouble()?.times(0.5) ?: 0.0) }
