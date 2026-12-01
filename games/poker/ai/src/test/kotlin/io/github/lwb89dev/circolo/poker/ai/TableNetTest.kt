package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.table.Net
import io.github.lwb89dev.circolo.poker.ai.table.Situation
import io.github.lwb89dev.circolo.poker.ai.table.TablePlayer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TableNetTest {

    /** Weights at random: it plays badly, but it reaches every kind of move. */
    private fun anyNet(variant: PokerVariant, seed: Int): Net {
        val random = Random(seed)
        val sizes = intArrayOf(Situation.inputs(variant), 8, Situation.actions(variant))
        return Net(
            sizes,
            Array(sizes.size - 1) { layer -> FloatArray(sizes[layer] * sizes[layer + 1]) { random.nextFloat() - 0.5f } },
            Array(sizes.size - 1) { layer -> FloatArray(sizes[layer + 1]) },
        )
    }

    @Test
    fun `whatever the network answers is a legal move, at every table`() {
        for (rules in listOf<PokerRules>(TexasRules, ItalianPokerRules)) {
            for (players in 2..PokerConfig.MAX_PLAYERS) {
                val net = anyNet(rules.variant, players)
                val player = TablePlayer { net }
                val config = PokerConfig(rules.variant, players = players, handLimit = 20, rising = true, handsPerLevel = 3)
                val match = Match(rules, rules.newGame(config))
                val authority = SeededDeckAuthority(players.toLong())
                val random = SplitMix64(players * 7L)
                val draws = PokerAgents.of(3)
                var steps = 0
                var bets = 0
                while (match.actor != Actor.Nobody) {
                    check(steps++ < 5_000) { "endless game" }
                    val actor = match.actor
                    if (actor !is Actor.Player) {
                        match.dealWith(authority)
                        continue
                    }
                    val view = rules.observe(match.state, actor.seat)
                    val action = if (view.phase == PokerPhase.DRAWING) {
                        draws.decide(view, io.github.lwb89dev.circolo.ai.ThinkingBudget(effort = 0.1), random)
                    } else {
                        bets++
                        requireNotNull(player.decide(view, random, samples = 40))
                    }
                    assertTrue("${rules.variant} with $players: $action", match.submit(action) is Outcome.Accepted)
                }
                assertTrue(bets > 0)
            }
        }
    }

    @Test
    fun `the networks that ship are there and play whole tables at level seven`() {
        for (rules in listOf<PokerRules>(TexasRules, ItalianPokerRules)) {
            assertTrue("${rules.variant}: no network bundled", TablePlayer.bundled(rules.variant) != null)
            for (players in 3..PokerConfig.MAX_PLAYERS) {
                val config = PokerConfig(rules.variant, players = players, handLimit = 8, rising = true, handsPerLevel = 2)
                val match = Match(rules, rules.newGame(config))
                val authority = SeededDeckAuthority(players * 3L)
                val random = SplitMix64(players.toLong())
                val level = PokerAgents.of(PokerAgents.LEVELS)
                var steps = 0
                while (match.actor != Actor.Nobody) {
                    check(steps++ < 5_000) { "endless game" }
                    val actor = match.actor
                    if (actor !is Actor.Player) {
                        match.dealWith(authority)
                        continue
                    }
                    val view = rules.observe(match.state, actor.seat)
                    val action = level.decide(view, io.github.lwb89dev.circolo.ai.ThinkingBudget(effort = 0.2), random)
                    assertTrue("${rules.variant} with $players: $action", match.submit(action) is Outcome.Accepted)
                }
            }
        }
    }

    @Test
    fun `with equal seeds level seven plays the same move`() {
        val config = PokerConfig(PokerVariant.TEXAS, players = 6)
        val match = Match(TexasRules, TexasRules.newGame(config))
        match.dealWith(SeededDeckAuthority(5))
        val view = TexasRules.observe(match.state, (match.actor as Actor.Player).seat)
        val level = PokerAgents.of(PokerAgents.LEVELS)
        val budget = io.github.lwb89dev.circolo.ai.ThinkingBudget()

        val first = (1..20).map { level.decide(view, budget, SplitMix64(it.toLong())) }

        assertEquals(first, (1..20).map { level.decide(view, budget, SplitMix64(it.toLong())) })
    }

    @Test
    fun `a network is read back as it was written`() {
        val net = anyNet(PokerVariant.TEXAS, 1)
        val bytes = ByteArrayOutputStream().also(net::write).toByteArray()
        val read = Net.read(ByteArrayInputStream(bytes))
        val input = FloatArray(net.inputs) { it / 100f }
        assertArrayEquals(net.forward(input), read.forward(input), 0f)
        val probabilities = Net.softmax(floatArrayOf(5f, 1f, 1f), booleanArrayOf(false, true, true))
        assertEquals(0f, probabilities[0])
        assertEquals(0.5f, probabilities[1], 1e-6f)
    }
}
