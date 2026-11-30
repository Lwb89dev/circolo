package io.github.lwb89dev.circolo.tressette.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun midHand(players: Int, moves: Int, seed: Long = 8): TressetteState {
    val match = Match(TressetteRules, TressetteRules.newGame(TressetteConfig(players = players)))
    match.dealWith(SeededDeckAuthority(seed))
    repeat(moves) {
        val actions = TressetteRules.legalActions(match.state)
        match.submit(actions[(seed + it).toInt().mod(actions.size)])
    }
    return match.state
}

class TressetteAgentsTest {

    @Test
    fun `tutti i livelli giocano solo mosse legali`() {
        Difficulty.entries.forEach { difficulty ->
            val agent = TressetteAgents.of(difficulty)
            val budget = ThinkingBudget(effort = 0.1, maxTimeMillis = 60_000)
            for (players in listOf(2, 4)) {
                val match = Match(TressetteRules, TressetteRules.newGame(TressetteConfig(players = players, targetScore = 11)))
                val authority = SeededDeckAuthority(13)
                val random = SplitMix64(2)
                var guard = 0
                while (match.actor != Actor.Nobody) {
                    if (match.actor == Actor.Dealer) {
                        match.dealWith(authority)
                        continue
                    }
                    val actor = match.actor as Actor.Player
                    val action = agent.decide(TressetteRules.observe(match.state, actor.seat), budget, random)
                    assertTrue("$difficulty", match.submit(action) is Outcome.Accepted)
                    check(guard++ < 2_000)
                }
            }
        }
    }

    @Test
    fun `i mondi ipotizzati rispettano carte note e semi mancanti`() {
        for (players in listOf(2, 4)) {
            for (moves in listOf(5, 13, 22)) {
                val state = midHand(players, moves)
                val observation = TressetteRules.observe(state, state.turn)
                val determinizer = Determinizer(observation)
                val random = SplitMix64(1)
                val voids = observation.voids()
                repeat(50) {
                    val world = determinizer.sample(random)
                    assertEquals(state.hands.map { it.size }, world.hands.map { it.size })
                    assertEquals(state.stock.size, world.stock.size)
                    val all = world.hands.flatten() + world.stock + world.current.map { it.card } +
                        world.tricks.flatMap { trick -> trick.plays.map { it.card } }
                    assertEquals(40, all.toSet().size)
                    observation.knownCards().forEach { (seat, cards) -> assertTrue(world.hands[seat].containsAll(cards)) }
                    voids.forEachIndexed { seat, suits ->
                        if (seat != observation.seat) assertTrue(world.hands[seat].none { it.suit in suits })
                    }
                }
            }
        }
    }

    @Test
    fun `la decisione dipende solo dall'osservazione`() {
        for (difficulty in Difficulty.entries) {
            val state = midHand(players = 4, moves = 6)
            val seat = state.turn
            val observation = TressetteRules.observe(state, seat)
            // Scambia carte nascoste tra gli altri posti senza toccare ciò che si sa.
            val voids = observation.voids()
            val known = observation.knownCards().values.flatten().toSet()
            val others = (0 until 4).filter { it != seat }
            val a = state.hands[others[0]].first { it !in known && it.suit !in voids[others[1]] }
            val b = state.hands[others[1]].first { it !in known && it.suit !in voids[others[0]] }
            val altered = state.copy(
                hands = state.hands.mapIndexed { index, hand ->
                    when (index) {
                        others[0] -> hand - a + b
                        others[1] -> hand - b + a
                        else -> hand
                    }
                },
            )
            val other = TressetteRules.observe(altered, seat)
            assertEquals(observation, other)
            val budget = ThinkingBudget(effort = 0.2, maxTimeMillis = 60_000)
            val agent = TressetteAgents.of(difficulty)
            assertEquals(
                agent.decide(observation, budget, SplitMix64(5)),
                agent.decide(other, budget, SplitMix64(5)),
            )
        }
    }
}
