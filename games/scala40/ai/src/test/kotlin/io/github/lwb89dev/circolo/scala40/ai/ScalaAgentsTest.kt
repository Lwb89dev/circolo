package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScalaAgentsTest {

    @Test
    fun `tutti i livelli giocano solo mosse legali e le mani finiscono`() {
        Difficulty.entries.forEach { difficulty ->
            val agent = ScalaAgents.of(difficulty)
            val match = Match(ScalaRules, ScalaRules.newGame(ScalaConfig(players = 3, targetScore = 60)))
            val authority = SeededDeckAuthority(difficulty.level.toLong())
            val random = SplitMix64(9)
            var steps = 0
            while (match.actor != Actor.Nobody) {
                check(steps++ < 6_000) { "partita senza fine: $difficulty" }
                if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)
                    continue
                }
                val seat = (match.actor as Actor.Player).seat
                val action = agent.decide(ScalaRules.observe(match.state, seat), ThinkingBudget(effort = 0.2), random)
                assertTrue("$difficulty $action", match.submit(action) is Outcome.Accepted)
            }
        }
    }

    @Test
    fun `la decisione non dipende dalle carte nascoste`() {
        val match = Match(ScalaRules, ScalaRules.newGame(ScalaConfig(players = 2)))
        match.dealWith(SeededDeckAuthority(2))
        val state: ScalaState = match.state
        val seat = state.turn
        val other = 1 - seat
        val hidden = (state.hands[other] + state.stock).reversed()
        val altered = state.copy(
            hands = state.hands.mapIndexed { i, hand -> if (i == other) hidden.take(hand.size) else hand },
            stock = hidden.drop(state.hands[other].size),
        )
        val a = ScalaRules.observe(state, seat)
        val b = ScalaRules.observe(altered, seat)
        assertEquals(a, b)
        for (difficulty in Difficulty.entries) {
            val budget = ThinkingBudget(effort = 0.3, maxTimeMillis = 60_000)
            assertEquals(
                ScalaAgents.of(difficulty).decide(a, budget, SplitMix64(3)),
                ScalaAgents.of(difficulty).decide(b, budget, SplitMix64(3)),
            )
        }
    }
}
