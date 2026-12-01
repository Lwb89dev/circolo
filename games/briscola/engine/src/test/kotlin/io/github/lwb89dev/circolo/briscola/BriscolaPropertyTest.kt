package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Invariants
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriscolaPropertyTest {

    @Test
    fun partite_casuali_conservano_le_carte_e_si_rigiocano_identiche() {
        var hands = 0
        repeat(1_500) { game ->
            val players = if (game % 3 == 0) 4 else 2
            val config = BriscolaConfig(players = players, handsToWin = 1 + game % 3, firstDealer = game % players)
            val match = Match(BriscolaRules, BriscolaRules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 31L)
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    assertTrue(match.dealWith(authority) is Outcome.Accepted)
                    hands++
                } else {
                    val actions = BriscolaRules.legalActions(match.state)
                    assertTrue(match.submit(actions[random.below(actions.size)]) is Outcome.Accepted)
                }
                val problems = Invariants.cardConservation(
                    BriscolaRules.deck(match.state),
                    BriscolaRules.zones(match.state),
                )
                assertEquals("game $game", emptyList<String>(), problems)
                // The turn always belongs to someone who still has cards.
                val actor = match.actor
                if (actor is Actor.Player) assertTrue(match.state.hands[actor.seat].isNotEmpty())
            }
            match.state.lastHand!!.let { assertEquals(120, it.points.sum()) }

            // The serialised log rebuilds the same state.
            val serializer = ListSerializer(BriscolaAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(BriscolaRules, BriscolaRules.newGame(config), log).state)
        }
        assertTrue("too few hands: $hands", hands > 1_500)
    }

    @Test
    fun l_osservazione_non_contiene_carte_altrui_né_il_mazzo() {
        val config = BriscolaConfig()
        val match = Match(BriscolaRules, BriscolaRules.newGame(config))
        match.dealWith(SeededDeckAuthority(5))
        repeat(11) { match.submit(BriscolaRules.legalActions(match.state).first()) }
        val state = match.state
        val observation = BriscolaRules.observe(state, 0)
        val text = Json.encodeToString(BriscolaObservation.serializer(), observation)
        val hidden = state.hands[1] + state.stock.dropLast(1)
        hidden.forEach { card ->
            assertTrue("trapelata $card", Regex("\"id\":${card.id.value},").findAll(text).none())
        }
        assertEquals(hidden.toSet(), observation.unseen().toSet())
    }
}
