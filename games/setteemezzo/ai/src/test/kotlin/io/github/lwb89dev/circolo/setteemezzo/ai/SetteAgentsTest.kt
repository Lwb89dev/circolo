package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetteAgentsTest {

    @Test
    fun `tutti i livelli giocano solo mosse legali`() {
        Difficulty.entries.forEach { difficulty ->
            val agent = SetteAgents.of(difficulty)
            val match = Match(SetteRules, SetteRules.newGame(SetteConfig(players = 6, hands = 12, firstBanker = 0)))
            val authority = SeededDeckAuthority(5)
            val random = SplitMix64(1)
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)
                    continue
                }
                val seat = (match.actor as Actor.Player).seat
                val action = agent.decide(SetteRules.observe(match.state, seat), ThinkingBudget(), random)
                assertTrue("$difficulty", match.submit(action) is Outcome.Accepted)
            }
        }
    }

    @Test
    fun `con sette e mezzo impossibile da migliorare ci si ferma e con poco si pesca`() {
        for (difficulty in listOf(Difficulty.EXPERT, Difficulty.MASTER, Difficulty.CHAMPION)) {
            var checkedLow = false
            var checkedHigh = false
            var seed = 0L
            while (!(checkedLow && checkedHigh)) {
                val match = Match(SetteRules, SetteRules.newGame(SetteConfig(firstBanker = 0)))
                match.dealWith(SeededDeckAuthority(seed++))
                val observation = SetteRules.observe(match.state, 1)
                val action = SetteAgents.of(difficulty).decide(observation, ThinkingBudget(), SplitMix64(seed))
                // Con sette in mano il rischio di sballare è altissimo.
                if (observation.total() == 14) {
                    assertEquals("$difficulty", SetteAction.Stand(1), action)
                    checkedHigh = true
                }
                // Con una figura (mezzo punto) si pesca sempre.
                if (observation.total() == 1) {
                    assertEquals("$difficulty", SetteAction.Hit(1), action)
                    checkedLow = true
                }
                check(seed < 500)
            }
        }
    }

    @Test
    fun `la decisione non dipende dalle carte coperte altrui`() {
        for (difficulty in Difficulty.entries) {
            val match = Match(SetteRules, SetteRules.newGame(SetteConfig(players = 3, firstBanker = 0)))
            match.dealWith(SeededDeckAuthority(11))
            val state = match.state
            val seat = state.turn
            val others = (0 until 3).filter { it != seat }
            val altered = state.copy(
                seats = state.seats.mapIndexed { index, hand ->
                    when (index) {
                        others[0] -> hand.copy(hidden = state.seats[others[1]].hidden)
                        others[1] -> hand.copy(hidden = state.stock.last())
                        else -> hand
                    }
                },
                stock = state.stock.dropLast(1).reversed() + state.seats[others[0]].hidden!!,
            )
            val a = SetteRules.observe(state, seat)
            val b = SetteRules.observe(altered, seat)
            assertEquals(a, b)
            assertEquals(
                SetteAgents.of(difficulty).decide(a, ThinkingBudget(), SplitMix64(2)),
                SetteAgents.of(difficulty).decide(b, ThinkingBudget(), SplitMix64(2)),
            )
        }
    }
}
