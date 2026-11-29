package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.SearchCancelled
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaPhase
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ScopaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val budget = ThinkingBudget(effort = 0.25, maxTimeMillis = 60_000)

/** Porta una partita a [plies] giocate scelte a caso. */
private fun position(seed: Long, players: Int, plies: Int): Match<ScopaState, *, *, *> {
    val match = Match(ScopaRules, ScopaRules.newGame(ScopaConfig(players = players)))
    val authority = SeededDeckAuthority(seed)
    val random = SplitMix64(seed)
    var done = 0
    while (done < plies && match.actor != Actor.Nobody) {
        if (match.actor == Actor.Dealer) {
            match.dealWith(authority)
        } else {
            val legal = ScopaRules.legalActions(match.state)
            match.submit(legal[random.below(legal.size)])
            done++
        }
    }
    while (match.actor == Actor.Dealer) match.dealWith(authority)
    return match
}

class ScopaAgentsTest {

    @Test
    fun `ogni livello gioca partite intere senza mosse illegali`() {
        for (difficulty in Difficulty.entries) {
            for (players in listOf(2, 4)) {
                val agent = ScopaAgents.of(difficulty)
                val random = SplitMix64(difficulty.level.toLong())
                val match = Match(ScopaRules, ScopaRules.newGame(ScopaConfig(players = players, targetScore = 3)))
                val authority = SeededDeckAuthority(99)
                while (match.actor != Actor.Nobody) {
                    val actor = match.actor
                    if (actor is Actor.Player) {
                        val observation = ScopaRules.observe(match.state, actor.seat)
                        val action = agent.decide(observation, budget, random)
                        assertTrue("$difficulty ha proposto $action", match.submit(action) is Outcome.Accepted)
                    } else {
                        match.dealWith(authority)
                    }
                }
                assertTrue(match.state.winner != null)
            }
        }
    }

    @Test
    fun `cambiare le carte nascoste non cambia la decisione`() {
        for (seed in 1L..12L) {
            val players = if (seed % 2 == 0L) 4 else 2
            val match = position(seed, players, plies = (seed * 3).toInt())
            val state = match.state
            if (state.phase != ScopaPhase.PLAYING) continue
            val seat = state.turn
            val random = SplitMix64(seed + 500)
            val hidden = random.shuffled(state.stock + state.hands.filterIndexed { i, _ -> i != seat }.flatten())
            var index = 0
            val hands = state.hands.mapIndexed { i, hand -> if (i == seat) hand else List(hand.size) { hidden[index++] } }
            val altered = state.copy(hands = hands, stock = hidden.drop(index))

            for (difficulty in Difficulty.entries) {
                val original = ScopaAgents.of(difficulty)
                    .decide(ScopaRules.observe(state, seat), budget, SplitMix64(1))
                val other = ScopaAgents.of(difficulty)
                    .decide(ScopaRules.observe(altered, seat), budget, SplitMix64(1))
                assertEquals("$difficulty, seme $seed", original, other)
            }
        }
    }

    @Test
    fun `stesso seme stessa decisione`() {
        val match = position(5, 2, plies = 7)
        val observation = ScopaRules.observe(match.state, match.state.turn)
        for (difficulty in Difficulty.entries) {
            val first = ScopaAgents.of(difficulty).decide(observation, budget, SplitMix64(3))
            assertEquals(first, ScopaAgents.of(difficulty).decide(observation, budget, SplitMix64(3)))
        }
    }

    @Test(expected = SearchCancelled::class)
    fun `la ricerca si puo annullare`() {
        val match = position(21, 2, plies = 1)
        val observation = ScopaRules.observe(match.state, match.state.turn)
        assertTrue(observation.legalPlays().size > 1)
        ScopaAgents.of(Difficulty.CHAMPION)
            .decide(observation, ThinkingBudget(cancelled = { true }), SplitMix64(1))
    }

    @Test
    fun `il tempo massimo viene rispettato`() {
        val match = position(21, 4, plies = 2)
        val observation = ScopaRules.observe(match.state, match.state.turn)
        val start = System.nanoTime()
        ScopaAgents.of(Difficulty.CHAMPION)
            .decide(observation, ThinkingBudget(effort = 1_000.0, maxTimeMillis = 300), SplitMix64(1))
        val elapsed = (System.nanoTime() - start) / 1_000_000
        assertTrue("ha impiegato $elapsed ms", elapsed < 2_000)
    }
}
