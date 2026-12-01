package io.github.lwb89dev.circolo.scopa.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** All possible plays of a step, legal or not. */
private fun TutorialStep.allTries(): List<Pair<Card, List<Card>>> = hand.flatMap { card ->
    val subsets = (0 until (1 shl table.size)).map { mask -> table.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
    subsets.map { card to it }
}

class TutorialTest {

    @Test
    fun `no scenario repeats a card`() {
        ScopaTutorial.steps.forEachIndexed { index, step ->
            val all = step.hand + step.table + step.opponent
            assertEquals("passo ${index + 1}", all.size, all.map { it.id }.toSet().size)
        }
    }

    @Test
    fun `every interactive step has at least one legal solution`() {
        ScopaTutorial.steps.filter { it.judge != null }.forEach { step ->
            val solutions = step.allTries().filter { (card, take) ->
                val result = step.attempt(card.id, take.map { it.id }.toSet())
                result is Attempt.Judged && result.verdict.solved
            }
            assertTrue("step without a solution: ${step.title}", solutions.isNotEmpty())
        }
    }

    @Test
    fun `the judgement agrees with the engine rules`() {
        ScopaTutorial.steps.filter { it.judge != null }.forEach { step ->
            step.allTries().forEach { (card, take) ->
                val result = step.attempt(card.id, take.map { it.id }.toSet())
                val violation = Captures.violation(step.table, card, take)
                assertEquals(violation != null, result is Attempt.Illegal)
            }
        }
    }

    @Test
    fun `the examples teach what they say`() {
        val steps = ScopaTutorial.steps
        // Sum: the seven has only one capture, three plus four.
        val sum = steps[1]
        assertEquals(listOf(7), Captures.options(sum.table, 7).map { o -> o.sumOf { ScopaValues.capture(it) } })
        // Precedence: with a seven on the table the sum does not count.
        val single = steps[2]
        assertEquals(1, Captures.options(single.table, 7).single().size)
        // Two ways of making nine.
        assertEquals(2, Captures.options(steps[3].table, 9).size)
        // Defence: playing the three lets the opponent's five sweep the table.
        val defence = steps[7]
        val withThree = defence.table + defence.hand.first { ScopaValues.capture(it) == 3 }
        assertTrue(Captures.options(withThree, 5).any { it.size == withThree.size })
        val withKing = defence.table + defence.hand.first { ScopaValues.capture(it) == 10 }
        assertTrue(Captures.options(withKing, 5).isEmpty())
        // Primiera of the example: 21 + 18 + 16 + 10.
        assertEquals(65, steps[8].hand.sumOf { ScopaValues.primiera(it) })
    }
}
