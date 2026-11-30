package io.github.lwb89dev.circolo.briscola.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.SearchCancelled
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.briscola.BriscolaState
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun midGame(seed: Long, players: Int, moves: Int): BriscolaState {
    val match = Match(BriscolaRules, BriscolaRules.newGame(BriscolaConfig(players = players)))
    match.dealWith(SeededDeckAuthority(seed))
    repeat(moves) {
        val actions = BriscolaRules.legalActions(match.state)
        match.submit(actions[(seed + it).toInt().mod(actions.size)])
    }
    return match.state
}

class BriscolaAgentsTest {

    @Test
    fun tutti_i_livelli_giocano_solo_mosse_legali() {
        Difficulty.entries.forEach { difficulty ->
            val agent = BriscolaAgents.of(difficulty)
            val budget = ThinkingBudget(effort = 0.05)
            for (players in listOf(2, 4)) {
                val match = Match(BriscolaRules, BriscolaRules.newGame(BriscolaConfig(players = players)))
                match.dealWith(SeededDeckAuthority(11))
                val random = SplitMix64(3)
                while (match.actor != Actor.Nobody) {
                    val actor = match.actor as Actor.Player
                    val action = agent.decide(BriscolaRules.observe(match.state, actor.seat), budget, random)
                    assertTrue("$difficulty", match.submit(action) is Outcome.Accepted)
                }
            }
        }
    }

    @Test
    fun la_decisione_non_cambia_se_si_rimescolano_le_carte_nascoste() {
        for (difficulty in Difficulty.entries) {
            for (moves in listOf(3, 10, 24)) {
                val state = midGame(seed = 21, players = 2, moves = moves)
                val seat = state.turn
                val observation = BriscolaRules.observe(state, seat)
                // Scambia le carte nascoste: mano avversaria e mazzo, briscola scoperta esclusa.
                val hidden = (state.hands[1 - seat] + state.stock.dropLast(1)).reversed()
                val other = hidden.take(state.hands[1 - seat].size)
                val altered = state.copy(
                    hands = state.hands.mapIndexed { index, hand -> if (index == seat) hand else other },
                    stock = if (state.stock.isEmpty()) emptyList() else hidden.drop(other.size) + state.stock.last(),
                )
                val alteredObservation = BriscolaRules.observe(altered, seat)
                assertEquals(observation, alteredObservation)
                val budget = ThinkingBudget(effort = 0.1, maxTimeMillis = 60_000)
                val agent = BriscolaAgents.of(difficulty)
                assertEquals(
                    agent.decide(observation, budget, SplitMix64(9)),
                    agent.decide(alteredObservation, budget, SplitMix64(9)),
                )
            }
        }
    }

    @Test
    fun il_campione_si_ferma_se_la_ricerca_viene_annullata() {
        val state = midGame(seed = 4, players = 4, moves = 5)
        val budget = ThinkingBudget(cancelled = { true })
        assertThrows(SearchCancelled::class.java) {
            BriscolaAgents.of(Difficulty.CHAMPION).decide(BriscolaRules.observe(state, state.turn), budget, SplitMix64(1))
        }
    }
}
