package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Expert never discards when a few lay-downs and lay-offs would let it go out (a reported error). */
class ExpertGoesOutTest {

    /** Exhaustive within five moves: can the player reach a single card in hand with a legal way out? */
    private fun canGoOut(start: ScalaState, depth: Int = 5): Boolean {
        if (start.hands[start.turn].size == 1) return start.obligations.isEmpty() && ScalaRules.canClose(start)
        if (depth == 0) return false
        return ScalaRules.legalActions(start).filter { it !is ScalaAction.Discard }.any { action ->
            val next = (ScalaRules.apply(start, action) as? Outcome.Accepted)?.state ?: return@any false
            next.hands[next.turn].size < start.hands[start.turn].size && canGoOut(next, depth - 1)
        }
    }

    @Test
    fun `expert goes out whenever it can`() {
        val missed = mutableListOf<String>()
        for (players in 2..3) {
            repeat(100) { game ->
                val agent = ScalaAgents.of(Difficulty.EXPERT)
                val match = Match(ScalaRules, ScalaRules.newGame(ScalaConfig(players = players)))
                val authority = SeededDeckAuthority(1000L + game)
                val random = SplitMix64(game.toLong())
                var steps = 0
                while (match.actor != Actor.Nobody && steps++ < 8_000) {
                    if (match.actor == Actor.Dealer) {
                        match.dealWith(authority)
                        continue
                    }
                    val seat = (match.actor as Actor.Player).seat
                    val state = match.state
                    val action = agent.decide(ScalaRules.observe(state, seat), ThinkingBudget(effort = 0.2), random)
                    val hand = state.hands[seat]
                    if (action is ScalaAction.Discard && state.phase == ScalaPhase.PLAY && hand.size in 2..10 && canGoOut(state)) {
                        missed += "players=$players game=$game hand=${hand.map { it.face.key }} discards ${action.card}"
                    }
                    check(match.submit(action) is Outcome.Accepted) { "illegal $action" }
                }
            }
        }
        assertEquals(emptyList<String>(), missed)
    }
}
