package io.github.lwb89dev.circolo.app

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.GameId
import io.github.lwb89dev.circolo.table.LessonStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The guided games of every game on the shared table, with each kind of pack it can be played with. */
class LessonsTest {

    private fun compositions(game: GameId) = when (game) {
        GameId.SCALA_QUARANTA, GameId.BURRACO -> listOf("french-108")
        GameId.TEXAS, GameId.POKER_ITALIANO -> listOf("french-52")
        else -> listOf("latin-40", "french-40")
    }

    private fun lessons(check: (String, List<LessonStep>) -> Unit) {
        for (entry in GAME_CATALOG) {
            for (composition in compositions(entry.game)) check("${entry.id} $composition", entry.lesson(composition))
        }
    }

    /** Every way of picking [size] cards. */
    private fun picks(cards: List<Card>, size: Int): List<List<Card>> = when {
        size == 0 -> listOf(emptyList())
        cards.size < size -> emptyList()
        else -> picks(cards.drop(1), size - 1).map { listOf(cards.first()) + it } + picks(cards.drop(1), size)
    }

    @Test
    fun `every lesson explains, asks to try and ends with the way to a real game`() = lessons { name, steps ->
        assertTrue(name, steps.size >= 4)
        assertTrue(name, steps.any { it.task != null })
        assertNull(name, steps.last().task)
    }

    @Test
    fun `no card is laid out twice in a step`() = lessons { name, steps ->
        steps.forEachIndexed { index, step ->
            val ids = step.zones.flatMap { it.cards }.map { it.id }
            assertEquals("$name step $index", ids.distinct(), ids)
        }
    }

    @Test
    fun `every exercise has a right answer`() = lessons { name, steps ->
        steps.forEachIndexed { index, step ->
            val task = step.task ?: return@forEachIndexed
            val where = "$name step $index"
            val offered = step.zones.filter { it.selectable }.flatMap { it.cards }
            val solved = task.buttons.indices.any { button ->
                task.buttons[button].picks.any { size -> picks(offered, size).any { task.judge(it, button).solved } }
            }
            assertTrue(where, solved)
            // A swipe answers with the first button, which therefore takes exactly one card.
            if (task.swipe) assertEquals(where, 1..1, task.buttons.first().picks)
            task.goesTo?.let { assertTrue(where, it in step.zones.indices) }
        }
    }

    @Test
    fun `the trick games teach how to throw a card`() {
        listOf("briscola", "chiamata").forEach { id ->
            val entry = GAME_CATALOG.single { it.id.contains(id) }
            assertTrue(id, entry.lesson("latin-40").any { it.title == io.github.lwb89dev.circolo.table.R.string.table_tutorial_throw_title })
        }
    }
}
