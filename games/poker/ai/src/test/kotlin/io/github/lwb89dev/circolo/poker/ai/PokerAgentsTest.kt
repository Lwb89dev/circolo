package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PokerAgentsTest {

    private fun play(rules: PokerRules, levels: List<Int>, seed: Long, hands: Int): List<Int> {
        val config = PokerConfig(rules.variant, players = levels.size, handLimit = hands, rising = true)
        val match = Match(rules, rules.newGame(config))
        val authority = SeededDeckAuthority(seed)
        val agents = levels.map(PokerAgents::of)
        val randoms = levels.indices.map { SplitMix64(seed * 10 + it) }
        var steps = 0
        while (match.actor != Actor.Nobody) {
            check(steps++ < 20_000) { "partita senza fine" }
            val actor = match.actor
            if (actor is Actor.Player) {
                val observation = rules.observe(match.state, actor.seat)
                val action = agents[actor.seat].decide(observation, ThinkingBudget(effort = 0.2), randoms[actor.seat])
                assertTrue("mossa illegale al livello ${levels[actor.seat]}: $action", match.submit(action) is Outcome.Accepted)
            } else {
                match.dealWith(authority)
            }
        }
        return match.state.stacks
    }

    @Test
    fun `tutti i livelli giocano senza mosse illegali, in ogni gioco e numero di giocatori`() {
        for (rules in listOf(TexasRules, ItalianPokerRules)) {
            for (players in 2..6) {
                play(rules, List(players) { 1 + (players + it) % 7 }, seed = players.toLong(), hands = 12)
            }
        }
    }

    @Test
    fun `a parità di semi la partita si ripete`() {
        val levels = listOf(6, 4, 2)
        assertEquals(play(TexasRules, levels, 5, 10), play(TexasRules, levels, 5, 10))
        assertEquals(play(ItalianPokerRules, levels, 5, 10), play(ItalianPokerRules, levels, 5, 10))
    }

    @Test
    fun `lo scarto standard tiene le coppie e i progetti`() {
        // Coppia di nove: si cambiano le altre tre.
        val pair = intArrayOf(9 * 4, 9 * 4 + 1, 7 * 4, 11 * 4, 14 * 4)
        assertEquals(setOf(7 * 4, 11 * 4, 14 * 4), standardDiscards(pair, 7).toSet())
        // Quattro cuori: una sola carta.
        val flushDraw = intArrayOf(8 * 4 + 3, 10 * 4 + 3, 12 * 4 + 3, 14 * 4 + 3, 7 * 4)
        assertEquals(listOf(7 * 4), standardDiscards(flushDraw, 7).toList())
        assertTrue(Preflop.percentile.max() > 0.99f)
    }

    @Test
    fun `l'equità degli assi contro una mano a caso è alta`() {
        val equity = Equity.texas(intArrayOf(14 * 4, 14 * 4 + 1), IntArray(0), listOf(null), 4_000, Random(1))
        assertTrue("equità $equity", equity in 0.82..0.88)
    }
}
