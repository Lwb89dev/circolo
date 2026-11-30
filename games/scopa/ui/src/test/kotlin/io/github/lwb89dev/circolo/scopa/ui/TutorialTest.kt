package io.github.lwb89dev.circolo.scopa.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tutte le giocate possibili di un passo, legali o no. */
private fun TutorialStep.allTries(): List<Pair<Card, List<Card>>> = hand.flatMap { card ->
    val subsets = (0 until (1 shl table.size)).map { mask -> table.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
    subsets.map { card to it }
}

class TutorialTest {

    @Test
    fun `nessuno scenario ripete una carta`() {
        ScopaTutorial.steps.forEachIndexed { index, step ->
            val all = step.hand + step.table + step.opponent
            assertEquals("passo ${index + 1}", all.size, all.map { it.id }.toSet().size)
        }
    }

    @Test
    fun `ogni passo interattivo ha almeno una soluzione legale`() {
        ScopaTutorial.steps.filter { it.judge != null }.forEach { step ->
            val solutions = step.allTries().filter { (card, take) ->
                val result = step.attempt(card.id, take.map { it.id }.toSet())
                result is Attempt.Judged && result.verdict.solved
            }
            assertTrue("passo senza soluzione: ${step.title}", solutions.isNotEmpty())
        }
    }

    @Test
    fun `il giudizio concorda con le regole del motore`() {
        ScopaTutorial.steps.filter { it.judge != null }.forEach { step ->
            step.allTries().forEach { (card, take) ->
                val result = step.attempt(card.id, take.map { it.id }.toSet())
                val violation = Captures.violation(step.table, card, take)
                assertEquals(violation != null, result is Attempt.Illegal)
            }
        }
    }

    @Test
    fun `gli esempi insegnano quello che dicono`() {
        val steps = ScopaTutorial.steps
        // Somma: il sette ha una sola presa, tre più quattro.
        val sum = steps[1]
        assertEquals(listOf(7), Captures.options(sum.table, 7).map { o -> o.sumOf { ScopaValues.capture(it) } })
        // Precedenza: con un sette in tavola la somma non vale.
        val single = steps[2]
        assertEquals(1, Captures.options(single.table, 7).single().size)
        // Due modi di fare nove.
        assertEquals(2, Captures.options(steps[3].table, 9).size)
        // Difesa: calando il tre il tavolo si spazza con il cinque dell'avversario.
        val defence = steps[7]
        val withThree = defence.table + defence.hand.first { ScopaValues.capture(it) == 3 }
        assertTrue(Captures.options(withThree, 5).any { it.size == withThree.size })
        val withKing = defence.table + defence.hand.first { ScopaValues.capture(it) == 10 }
        assertTrue(Captures.options(withKing, 5).isEmpty())
        // Primiera dell'esempio: 21 + 18 + 16 + 10.
        assertEquals(65, steps[8].hand.sumOf { ScopaValues.primiera(it) })
    }
}
