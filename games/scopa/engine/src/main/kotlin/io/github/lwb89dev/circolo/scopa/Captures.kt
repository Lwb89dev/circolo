package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card

/**
 * Le prese possibili. Se sul tavolo c'è almeno una carta di pari valore, le
 * uniche prese ammesse sono quelle singole; altrimenti valgono tutte le
 * combinazioni di due o più carte la cui somma è il valore giocato.
 */
object Captures {

    fun options(table: List<Card>, value: Int): List<List<Card>> {
        val singles = table.filter { ScopaValues.capture(it) == value }
        if (singles.isNotEmpty()) return singles.map { listOf(it) }
        val found = ArrayList<List<Card>>()
        val values = IntArray(table.size) { ScopaValues.capture(table[it]) }
        val chosen = ArrayList<Card>()
        fun search(from: Int, remaining: Int) {
            for (i in from until table.size) {
                val rest = remaining - values[i]
                if (rest < 0) continue
                chosen.add(table[i])
                if (rest == 0) found.add(chosen.toList()) else search(i + 1, rest)
                chosen.removeAt(chosen.lastIndex)
            }
        }
        search(0, value)
        return found
    }

    /** Spiega perché la scelta [take] non è ammessa; `null` se è legale. */
    fun violation(table: List<Card>, played: Card, take: List<Card>): String? {
        val value = ScopaValues.capture(played)
        val options = options(table, value)
        if (take.isEmpty()) {
            return if (options.isEmpty()) null else ScopaViolations.MUST_CAPTURE
        }
        val takeIds = take.map { it.id }.toSet()
        if (options.any { option -> option.size == takeIds.size && option.all { it.id in takeIds } }) return null
        val hasSingle = table.any { ScopaValues.capture(it) == value }
        return when {
            hasSingle && take.all { ScopaValues.capture(it) == value } -> ScopaViolations.TAKE_ONLY_ONE
            hasSingle -> ScopaViolations.MUST_TAKE_SINGLE
            else -> ScopaViolations.SUM_MISMATCH
        }
    }
}
