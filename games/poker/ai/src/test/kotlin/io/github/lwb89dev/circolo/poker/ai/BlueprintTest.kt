package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.blueprint.BlueprintPlayer
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueprintTest {

    /** Quante decisioni uno contro uno vengono dalla strategia addestrata. */
    private fun coverage(rules: PokerRules): Pair<Int, Int> {
        val player = BlueprintPlayer()
        val opponents = listOf(2, 4, 6).map(PokerAgents::of)
        var covered = 0
        var total = 0
        repeat(60) { game ->
            val config = PokerConfig(rules.variant, players = 2, handLimit = 20, refill = game % 2 == 0, rising = game % 3 == 0)
            val match = Match(rules, rules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 3L)
            var steps = 0
            while (match.actor != Actor.Nobody && steps++ < 3_000) {
                val actor = match.actor
                if (actor !is Actor.Player) {
                    match.dealWith(authority)
                    continue
                }
                val observation = rules.observe(match.state, actor.seat)
                val action = if (actor.seat == 0) {
                    total++
                    player.decide(observation, random)?.also { covered++ }
                } else {
                    null
                } ?: opponents[game % 3].decide(observation, io.github.lwb89dev.circolo.ai.ThinkingBudget(effort = 0.1), random)
                assertTrue("mossa illegale: $action", match.submit(action) is Outcome.Accepted)
            }
        }
        return covered to total
    }

    @Test
    fun `la strategia addestrata copre quasi tutte le decisioni uno contro uno`() {
        for (rules in listOf(TexasRules, ItalianPokerRules)) {
            val (covered, total) = coverage(rules)
            println("${rules.variant}: $covered su $total")
            assertTrue("${rules.variant}: solo $covered su $total", covered > total * 0.9)
        }
    }
}
