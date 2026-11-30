package io.github.lwb89dev.circolo.burraco.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.burraco.BurracoState
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BurracoAgentsTest {

    private fun play(
        levels: List<Difficulty>,
        seed: Long,
        target: Int = 1,
    ): Match<BurracoState, BurracoAction, BurracoEvent, BurracoObservation> {
        val config = BurracoConfig(players = levels.size, targetScore = target)
        val match = Match(BurracoRules, BurracoRules.newGame(config))
        val authority = SeededDeckAuthority(seed)
        val agents = levels.map(BurracoAgents::of)
        val randoms = levels.indices.map { SplitMix64(seed * 10 + it) }
        var steps = 0
        while (match.actor != Actor.Nobody) {
            check(steps++ < 5_000) { "partita senza fine, seme $seed" }
            val actor = match.actor
            if (actor is Actor.Player) {
                val observation = BurracoRules.observe(match.state, actor.seat)
                val action = agents[actor.seat].decide(observation, ThinkingBudget(), randoms[actor.seat])
                assertTrue("mossa illegale $action", match.submit(action) is Outcome.Accepted)
            } else {
                match.dealWith(authority)
            }
        }
        return match
    }

    @Test
    fun `tutti i livelli giocano partite intere senza mosse illegali`() {
        repeat(12) { game ->
            val players = if (game % 2 == 0) 2 else 4
            val levels = List(players) { Difficulty.entries[(game + it) % 5] }
            play(levels, game.toLong())
        }
    }

    @Test
    fun `a parità di semi le partite si ripetono identiche`() {
        val levels = listOf(Difficulty.EXPERT, Difficulty.CASUAL)
        assertEquals(play(levels, 3).log, play(levels, 3).log)
    }

    @Test
    fun `l'esperto batte il principiante`() {
        var wins = 0
        repeat(20) { game ->
            val expertSeat = game % 2
            val levels = List(2) { if (it == expertSeat) Difficulty.EXPERT else Difficulty.BEGINNER }
            if (play(levels, game.toLong(), target = 1005).state.winner == expertSeat) wins++
        }
        assertTrue("vittorie: $wins su 20", wins >= 15)
    }
}
