package io.github.lwb89dev.circolo.briscola.ui

import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.cards.Card

enum class AdviceReason {
    TAKES_POINTS,
    TAKES_CHEAPLY,
    TRUMP_FOR_POINTS,
    FEEDS_PARTNER,
    DISCARDS_LOW,
    LEADS_LOW,
    LEADS_SAFE_HIGH,
    KEEPS_TRUMPS,
}

/** Perché la carta consigliata è sensata, con ciò che il giocatore può vedere. */
fun explain(view: BriscolaObservation, card: Card): AdviceReason {
    val trumpSuit = view.trump!!.suit!!
    val points = BriscolaValues.points(card)
    if (view.current.isEmpty()) {
        val unseenHigher = view.unseen().any { BriscolaValues.beats(it, card, trumpSuit) }
        return if (points >= 4 && !unseenHigher) AdviceReason.LEADS_SAFE_HIGH else AdviceReason.LEADS_LOW
    }
    val best = BriscolaValues.winning(view.current, trumpSuit)
    val onTable = view.current.sumOf { BriscolaValues.points(it.card) }
    return when {
        BriscolaValues.beats(card, best.card, trumpSuit) -> when {
            card.suit == trumpSuit && onTable >= 4 -> AdviceReason.TRUMP_FOR_POINTS
            onTable + points >= 4 -> AdviceReason.TAKES_POINTS
            else -> AdviceReason.TAKES_CHEAPLY
        }
        view.config.teamOf(best.seat) == view.team && points > 0 -> AdviceReason.FEEDS_PARTNER
        view.hand.any { it.suit == trumpSuit } && card.suit != trumpSuit && onTable < 4 && points == 0 ->
            AdviceReason.KEEPS_TRUMPS
        else -> AdviceReason.DISCARDS_LOW
    }
}
