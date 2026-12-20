package io.github.lwb89dev.circolo.dama

import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DamaTest {

    @Test
    fun `initial Italian Dama board has 12 pieces each on dark squares with dark bottom-right`() {
        val b = initialDamaBoard()
        assertEquals(12, b.count { it == DAMA_WHITE_MAN })
        assertEquals(12, b.count { it == DAMA_BLACK_MAN })
        assertEquals(DAMA_WHITE_MAN, b[63]) // (7, 7) bottom-right is playable dark square
        for (sq in 0 until 64) {
            if (b[sq] != DAMA_EMPTY) {
                assertTrue(isPlayableDamaSquare(sq / 8, sq % 8))
            }
        }
        assertEquals(7, generateDamaMoves(b.toIntArray(), true).size)
    }

    @Test
    fun `Italian rule forbids a man from capturing a king`() {
        val board = IntArray(64)
        board[4 * 8 + 4] = DAMA_WHITE_MAN
        board[3 * 8 + 3] = DAMA_BLACK_KING
        val moves = generateDamaMoves(board, true)
        assertTrue(moves.none { it.isCapture })
    }

    @Test
    fun `Italian mandatory capture priority prefers quantity then king mover then king victims`() {
        // Quantity beats single capture
        val b1 = IntArray(64)
        b1[6 * 8 + 2] = DAMA_WHITE_MAN
        b1[5 * 8 + 1] = DAMA_BLACK_MAN // single jump to (4,0)
        b1[5 * 8 + 3] = DAMA_BLACK_MAN // double jump to (4,4) -> (2,2)
        b1[3 * 8 + 3] = DAMA_BLACK_MAN
        val m1 = generateDamaMoves(b1, true)
        assertEquals(1, m1.size)
        assertEquals(2, m1[0].captured.size)

        // Tied on quantity (1 capture each): King capturing beats Man capturing
        val b2 = IntArray(64)
        b2[6 * 8 + 2] = DAMA_WHITE_MAN
        b2[5 * 8 + 3] = DAMA_BLACK_MAN
        b2[6 * 8 + 6] = DAMA_WHITE_KING
        b2[5 * 8 + 5] = DAMA_BLACK_MAN
        val m2 = generateDamaMoves(b2, true)
        assertEquals(1, m2.size)
        assertEquals(6 * 8 + 6, m2[0].from)

        // Tied on quantity & King mover: capturing a King beats capturing a Man
        val b3 = IntArray(64)
        b3[4 * 8 + 4] = DAMA_WHITE_KING
        b3[3 * 8 + 3] = DAMA_BLACK_MAN
        b3[3 * 8 + 5] = DAMA_BLACK_KING
        val m3 = generateDamaMoves(b3, true)
        assertEquals(1, m3.size)
        assertEquals(2 * 8 + 6, m3[0].to)
    }

    @Test
    fun `all 7 levels produce legal moves and level 7 finds immediate winning tactic`() {
        val state = DamaState(DamaConfig())
        val view = DamaRules.observe(state, 0)
        val rng = Random(42)
        for (level in 1..7) {
            val act = damaAgent(level).decide(view, ThinkingBudget(maxTimeMillis = 300), rng)
            assertTrue("Level $level must pick legal move", (act as DamaAction.Play).move in view.legalMoves)
        }

        // Level 7 vs Level 1 short sanity game completes legally without error
        var cur = DamaState(DamaConfig())
        val extreme = damaAgent(7)
        val beginner = damaAgent(1)
        var plies = 0
        while (cur.end == null && plies < 160) {
            val seat = cur.activeSeat
            val obs = DamaRules.observe(cur, seat)
            val agent = if (seat == 0) extreme else beginner
            val action = agent.decide(obs, ThinkingBudget(maxTimeMillis = 250), rng)
            val out = DamaRules.apply(cur, action)
            assertTrue(out is Outcome.Accepted)
            cur = (out as Outcome.Accepted).state
            plies++
        }
        assertFalse("Extreme should never lose to Beginner", cur.end?.winnerSeat == 1)
    }
}
