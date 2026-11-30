package io.github.lwb89dev.circolo.tressette.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteValues

enum class AdviceReason {
    FOLLOW_WIN,
    GIVE_PARTNER,
    DISCARD_LOW,
    LEAD_BOSS,
    LEAD_LOW,
}

/** Perché la carta consigliata è sensata, con ciò che il giocatore può vedere. */
fun explain(view: TressetteObservation, card: Card): AdviceReason {
    if (view.current.isEmpty()) {
        val gone = (view.tricks.flatMap { it.plays }.map { it.card } + view.hand).toHashSet()
        val higher = view.unseen().plus(view.knownCards().values.flatten())
            .filterNot { it in gone }
            .any { it.suit == card.suit && TressetteValues.strength(it) > TressetteValues.strength(card) }
        return if (higher) AdviceReason.LEAD_LOW else AdviceReason.LEAD_BOSS
    }
    val best = TressetteValues.winning(view.current)
    val led = view.current.first().card.suit
    return when {
        card.suit == led && TressetteValues.strength(card) > TressetteValues.strength(best.card) -> AdviceReason.FOLLOW_WIN
        view.config.players == 4 && view.config.teamOf(best.seat) == view.team && TressetteValues.thirds(card) > 0 ->
            AdviceReason.GIVE_PARTNER
        else -> AdviceReason.DISCARD_LOW
    }
}
