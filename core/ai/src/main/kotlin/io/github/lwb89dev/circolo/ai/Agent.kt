package io.github.lwb89dev.circolo.ai

import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

enum class Difficulty(val level: Int) {
    BEGINNER(1),
    CASUAL(2),
    EXPERT(3),
    MASTER(4),
    CHAMPION(5),
    ;

    companion object {
        fun ofLevel(level: Int): Difficulty = entries.first { it.level == level }
    }
}

/**
 * Limiti di calcolo di una decisione. Le simulazioni si contano (così test e
 * benchmark sono riproducibili); il tempo massimo è solo una rete di sicurezza
 * per i dispositivi lenti.
 */
class ThinkingBudget(
    /** Moltiplica le simulazioni previste dal livello. */
    val effort: Double = 1.0,
    val maxTimeMillis: Long = 4_000,
    private val cancelled: () -> Boolean = { false },
) {
    fun clock(): BudgetClock = BudgetClock(System.nanoTime() + maxTimeMillis * 1_000_000, cancelled)

    fun iterations(base: Int): Int = (base * effort).toInt().coerceAtLeast(1)
}

/** È una [CancellationException]: nelle coroutine vale come un annullamento ordinario. */
class SearchCancelled : CancellationException("Ricerca annullata")

class BudgetClock internal constructor(private val deadline: Long, private val cancelled: () -> Boolean) {
    /** `true` quando il tempo è scaduto; lancia [SearchCancelled] se la ricerca è stata annullata. */
    fun expired(): Boolean {
        if (cancelled()) throw SearchCancelled()
        return System.nanoTime() >= deadline
    }
}

/**
 * Un giocatore artificiale. Riceve **solo** l'osservazione del proprio posto:
 * il tipo stesso impedisce di leggere le carte altrui o l'ordine del mazzo.
 */
fun interface Agent<O : Any, A : Any> {
    fun decide(observation: O, budget: ThinkingBudget, random: Random): A
}
