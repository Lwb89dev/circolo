package io.github.lwb89dev.circolo.scopa.ui

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaValues
import io.github.lwb89dev.circolo.scopa.ai.ScopaAgents

/** Motivi spiegabili di una mossa consigliata, ricavati dalle regole (non da un modello linguistico). */
enum class AdviceReason {
    SWEEP,
    SETTEBELLO,
    COINS,
    SEVEN,
    MANY_CARDS,
    /** Il tavolo rimasto supera dieci: la scopa non si può fare. */
    SAFE_TABLE,
    /** Il tavolo rimasto si può spazzare: attenzione. */
    SWEEPABLE_TABLE,
    LAY_LOW,
}

data class Advice(val card: CardId, val take: Set<CardId>, val reasons: List<AdviceReason>)

object ScopaAdvisor {

    /** Consiglio basato solo su ciò che il giocatore vede. */
    fun advise(observation: ScopaObservation, cancelled: () -> Boolean = { false }): Advice {
        val play = ScopaAgents.of(Difficulty.MASTER)
            .decide(observation, ThinkingBudget(maxTimeMillis = 2_000, cancelled = cancelled), SplitMix64(40))
        return Advice(play.card, play.take.toSet(), explain(observation, play.card, play.take.toSet()))
    }

    fun explain(observation: ScopaObservation, card: CardId, take: Set<CardId>): List<AdviceReason> {
        val played = observation.hand.first { it.id == card }
        val taken = observation.table.filter { it.id in take }
        val lastPlay = observation.stockSize == 0 && observation.handSizes.sum() == 1
        val rest = if (taken.isEmpty()) observation.table + played else observation.table.filterNot { it.id in take }
        return buildList {
            if (taken.isNotEmpty()) {
                val collected = taken + played
                if (rest.isEmpty() && !lastPlay) add(AdviceReason.SWEEP)
                if (collected.any(ScopaValues::isSettebello)) {
                    add(AdviceReason.SETTEBELLO)
                } else {
                    if (collected.any(ScopaValues::isCoin)) add(AdviceReason.COINS)
                    if (collected.any { ScopaValues.capture(it) == 7 }) add(AdviceReason.SEVEN)
                }
                if (collected.size >= 3) add(AdviceReason.MANY_CARDS)
            } else if (ScopaValues.primiera(played) <= 13 && !ScopaValues.isCoin(played)) {
                add(AdviceReason.LAY_LOW)
            }
            if (rest.isNotEmpty()) {
                add(
                    if (rest.sumOf { ScopaValues.capture(it) } > 10) AdviceReason.SAFE_TABLE
                    else AdviceReason.SWEEPABLE_TABLE,
                )
            }
        }
    }
}
