package io.github.lwb89dev.circolo.backgammon

import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgammonTest {

    @Test
    fun `initial position has 15 checkers per side and exact pip count 167`() {
        val pts = initialBackgammonPoints()
        assertEquals(15, pts.filter { it > 0 }.sum())
        assertEquals(-15, pts.filter { it < 0 }.sum())
        assertEquals(167, pipCount(pts, 0, 0, true))
        assertEquals(167, pipCount(pts, 0, 0, false))
    }

    @Test
    fun `mandatory bar re-entry prevents moving other checkers`() {
        val pts = initialBackgammonPoints().toIntArray()
        pts[24] = 1
        val b = BgBoard(pts, barWhite = 1, barBlack = 0, offWhite = 0, offBlack = 0)
        val steps = generateLegalSteps(b, white = true, remainingDice = listOf(3, 5))
        assertTrue(steps.isNotEmpty())
        assertTrue(steps.all { it.from == BG_WHITE_BAR })
    }

    @Test
    fun `higher die rule applies when only one of two distinct dice can be played`() {
        // White has 1 checker on point 10; Black blocks points 4, 6, 3 (so 10->4 blocked, 10->6 blocked? Wait: let's test 10->5 open, 10->7 open,
        // but 5->2 blocked and 7->2 blocked so only ONE die can be used -> must use the higher die 5 -> 10->5!)
        val pts = IntArray(26)
        pts[10] = 1
        pts[2] = -2 // blocks landing on 2 from either 5 (die 3) or 7 (die 5)
        pts[20] = -13
        val b = BgBoard(pts, barWhite = 0, barBlack = 0, offWhite = 14, offBlack = 0)
        val steps = generateLegalSteps(b, white = true, remainingDice = listOf(3, 5))
        // 10-5=5 then 5-3=2 blocked; 10-3=7 then 7-5=2 blocked -> max 1 die usable -> MUST play higher die (5)!
        assertEquals(1, steps.size)
        assertEquals(5, steps[0].die)
        assertEquals(5, steps[0].to)
    }

    @Test
    fun `bearing off allows overshooting only from highest occupied home point`() {
        val pts = IntArray(26)
        pts[4] = 1
        pts[2] = 1
        pts[24] = -15
        val b = BgBoard(pts, barWhite = 0, barBlack = 0, offWhite = 13, offBlack = 0)
        val steps = generateLegalSteps(b, white = true, remainingDice = listOf(6))
        assertEquals(1, steps.size)
        assertEquals(4, steps[0].from)
        assertEquals(BG_WHITE_OFF, steps[0].to)
    }

    @Test
    fun `all 7 levels produce legal actions and complete a full game`() {
        val start = initialBackgammonState(BackgammonConfig(seed = 12345L))
        val view = BackgammonRules.observe(start, start.activeSeat)
        val rng = Random(99)
        for (level in 1..7) {
            val action = backgammonAgent(level).decide(view, ThinkingBudget(maxTimeMillis = 300), rng)
            assertTrue("Level $level action legal", action in BackgammonRules.legalActions(start))
        }

        // Play a full game of Level 5 vs Level 1 to verify clean termination and scoring
        var cur = initialBackgammonState(BackgammonConfig(seed = 777L, targetPoints = 1))
        val strong = backgammonAgent(5)
        val weak = backgammonAgent(1)
        var guard = 0
        while (!cur.matchOver && guard < 1200) {
            val seat = cur.activeSeat
            val obs = BackgammonRules.observe(cur, seat)
            val act = (if (seat == 0) strong else weak).decide(obs, ThinkingBudget(maxTimeMillis = 200), rng)
            val out = BackgammonRules.apply(cur, act)
            assertTrue(out is Outcome.Accepted)
            cur = (out as Outcome.Accepted).state
            guard++
        }
        assertTrue("Game must conclude cleanly", cur.matchOver)
        assertTrue(cur.scores[0] >= 1 || cur.scores[1] >= 1)
    }
}
